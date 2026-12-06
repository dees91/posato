package app.posato.feature.targets.data

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/** One installed application: [key] is stable on this device (a desktop entry id, a package), [target] is what a pause matches. */
public class CatalogEntry(
    public val key: String,
    public val name: String,
    public val target: String,
)

/** How a choice among installed applications ended: picked entries, cancelled, or a chooser that could not be shown. */
public sealed interface CatalogChoice {
    public class Picked(
        public val entries: List<CatalogEntry>,
    ) : CatalogChoice

    public data object Cancelled : CatalogChoice

    public data object Failed : CatalogChoice
}

/** The applications a host offers and how the person picks among them. */
public interface ApplicationCatalog {
    public suspend fun installed(): List<CatalogEntry>

    /** Shows the choice with [chosen] keys selected; a chooser that cannot be shown is [CatalogChoice.Failed], never a cancel. */
    public suspend fun choose(
        entries: List<CatalogEntry>,
        chosen: Set<String>,
    ): CatalogChoice
}

/**
 * App choices on Linux and Android, kept per pause set in one local file. A mapping's identifier is the SHA-256 of the
 * entry's key, so the same application keeps its identifier across launches.
 */
public class CatalogApplicationMappings(
    private val file: Path,
    private val catalog: ApplicationCatalog,
    private val ioDispatcher: CoroutineDispatcher,
) : LocalApplicationMappings {
    private val mutex = Mutex()
    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override val invalidations: Flow<Unit> = changes.asSharedFlow()

    override suspend fun load(set: ApplicationChoiceSet): LocalApplicationMappingsLoadResult {
        return locked {
            val records = readRecords(file) ?: return@locked LocalApplicationMappingsLoadResult.Failure(LocalApplicationMappingsLoadFailure.STORAGE)
            snapshot(records, set)?.let { LocalApplicationMappingsLoadResult.Success(it) }
                ?: LocalApplicationMappingsLoadResult.Failure(LocalApplicationMappingsLoadFailure.CORRUPTION)
        }
    }

    override suspend fun chooseApplications(set: ApplicationChoiceSet): LocalApplicationSelectionResult {
        return locked {
            val records = readRecords(file) ?: return@locked LocalApplicationSelectionResult.Failure(LocalApplicationSelectionFailure.STORAGE)
            val current = records.filter { it.set == set.hex }
            val entries = catalog.installed()
            // An empty list would open a chooser with nothing in it, which reads like a cancel; it is said instead.
            if (entries.isEmpty()) {
                return@locked LocalApplicationSelectionResult.Rejected(LocalApplicationSelectionRejection.NONE_FOUND)
            }
            val picked = when (val choice = catalog.choose(entries, current.map { it.key }.toSet())) {
                is CatalogChoice.Picked -> choice.entries
                CatalogChoice.Cancelled -> return@locked LocalApplicationSelectionResult.Cancelled
                CatalogChoice.Failed -> return@locked LocalApplicationSelectionResult.Failure(LocalApplicationSelectionFailure.PICKER)
            }
            val chosen = picked.map { Record(set.hex, it.key, it.name.clean(), it.target.clean()) }
            val next = records.filter { it.set != set.hex } + chosen
            if (next.map { it.key }.distinct().size > LocalApplicationMappingLimits.MAXIMUM_MAPPINGS) {
                return@locked LocalApplicationSelectionResult.Rejected(LocalApplicationSelectionRejection.CAPACITY)
            }
            if (!write(next)) return@locked LocalApplicationSelectionResult.Failure(LocalApplicationSelectionFailure.STORAGE)
            changes.tryEmit(Unit)
            snapshot(next, set)?.let { LocalApplicationSelectionResult.Success(it) }
                ?: LocalApplicationSelectionResult.Failure(LocalApplicationSelectionFailure.STORAGE)
        }
    }

    override suspend fun remove(
        mappingId: LocalApplicationMappingId,
        set: ApplicationChoiceSet,
    ): LocalApplicationRemovalResult {
        return change(set) { records -> records.filterNot { it.set == set.hex && it.id == mappingId.canonicalValue } }
    }

    override suspend fun clear(set: ApplicationChoiceSet): LocalApplicationRemovalResult {
        return change(set) { records -> records.filterNot { it.set == set.hex } }
    }

    override suspend fun copyChoices(
        from: ApplicationChoiceSet,
        to: ApplicationChoiceSet,
    ): LocalApplicationRemovalResult {
        return change(to) { records ->
            records.filterNot { it.set == to.hex } + records.filter { it.set == from.hex }.map { Record(to.hex, it.key, it.name, it.target) }
        }
    }

    override suspend fun retainOnly(sets: Set<ApplicationChoiceSet>): LocalApplicationRemovalResult {
        val kept = sets.map { it.hex }.toSet()
        return change(ApplicationChoiceSet.FIRST) { records -> records.filter { it.set in kept } }
    }

    /**
     * The targets running parts kept for apps by identifier, set once the shared graph exists; it answers for apps
     * removed from every set while a pause still holds them.
     */
    public var keptTargets: suspend (Set<String>) -> Map<String, ByteArray> = { emptyMap() }

    /** Each chosen app with its target in place of a designated requirement, so a running part keeps pausing it. */
    override suspend fun keptApplications(mappingIds: Set<String>): List<KeptApplication> {
        return locked {
            readRecords(file).orEmpty().filter { it.id in mappingIds }.distinctBy { it.id }.map { record ->
                KeptApplication(record.id.hexBytes(), record.name.encodeToByteArray(), record.target.encodeToByteArray())
            }
        }
    }

    /** The targets of the given mapping identifiers, from whichever set chose them or else from a running part. */
    public suspend fun targets(mappingIds: Collection<String>): List<String> {
        val records = locked { readRecords(file).orEmpty().filter { it.id in mappingIds } }
        val missing = mappingIds.toSet() - records.map { it.id }.toSet()
        val kept = if (missing.isEmpty()) emptyList() else keptTargets(missing).values.map { it.decodeToString() }
        return (records.map { it.target } + kept).distinct()
    }

    private suspend fun change(
        set: ApplicationChoiceSet,
        transform: (List<Record>) -> List<Record>,
    ): LocalApplicationRemovalResult {
        return locked {
            val records = readRecords(file) ?: return@locked LocalApplicationRemovalResult.Failure(LocalApplicationRemovalFailure.STORAGE)
            val next = transform(records)
            if (!write(next)) return@locked LocalApplicationRemovalResult.Failure(LocalApplicationRemovalFailure.STORAGE)
            changes.tryEmit(Unit)
            LocalApplicationRemovalResult.Success(snapshot(next, set) ?: LocalApplicationMappingsSnapshot.empty())
        }
    }

    private fun write(records: List<Record>): Boolean {
        return try {
            Files.createDirectories(file.parent)
            val temporary = file.resolveSibling(file.fileName.toString() + ".tmp")
            Files.write(temporary, records.map { "${it.set}\t${it.key}\t${it.name}\t${it.target}" })
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            true
        } catch (_: IOException) {
            false
        }
    }

    private suspend fun <T> locked(block: suspend () -> T): T {
        return withContext(ioDispatcher) { mutex.withLock { block() } }
    }
}

private class Record(
    val set: String,
    val key: String,
    val name: String,
    val target: String,
) {
    val id: String = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
}

/** The stored choices, or null when the file cannot be read. */
private fun readRecords(file: Path): List<Record>? {
    return try {
        if (!Files.exists(file)) {
            emptyList()
        } else {
            Files.readAllLines(file).mapNotNull { line ->
                line.split('\t').takeIf { it.size == FIELDS }?.let { Record(it[0], it[1], it[2], it.last()) }
            }
        }
    } catch (_: IOException) {
        null
    }
}

private fun snapshot(
    records: List<Record>,
    set: ApplicationChoiceSet,
): LocalApplicationMappingsSnapshot? {
    val mappings = records.filter { it.set == set.hex }.mapNotNull { record ->
        LocalApplicationMappingId.restore(record.id)?.let { id -> LocalApplicationMapping.restore(id, record.name) }
    }
    return LocalApplicationMappingsSnapshot.restore(mappings)
}

private fun String.hexBytes(): ByteArray {
    return chunked(2).map { it.toInt(HEX_RADIX).toByte() }.toByteArray()
}

private const val HEX_RADIX = 16
private const val FIELDS = 4

private fun String.clean(): String {
    return filterNot { it == '\t' || it == '\n' || it == '\r' }
}
