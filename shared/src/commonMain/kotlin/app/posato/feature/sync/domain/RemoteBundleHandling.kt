package app.posato.feature.sync.domain

import app.posato.feature.sync.data.BundleHeader
import app.posato.feature.sync.data.DecodeBundleResult
import app.posato.feature.sync.data.EncryptedBundleCodec
import app.posato.feature.sync.data.InspectBundleHeaderResult
import app.posato.feature.sync.data.PreparedStoredBundle
import app.posato.feature.sync.data.RemoteBundleFailure
import app.posato.feature.sync.data.SyncReplicaSnapshot

internal sealed interface RemoteBundleClassification {
    data class Failure(
        val result: RemoteAcceptanceResult.Failure
    ) : RemoteBundleClassification

    data object Duplicate : RemoteBundleClassification

    /** An operation a merged checkpoint already covers, with that checkpoint's key: not stored. */
    data object Covered : RemoteBundleClassification

    data class Registration(
        val operation: SyncOperation
    ) : RemoteBundleClassification

    data class UnknownAuthor(
        val operation: SyncOperation
    ) : RemoteBundleClassification

    data class KnownAuthor(
        val operation: SyncOperation
    ) : RemoteBundleClassification
}

internal class RemoteBundleClassifier(
    private val codec: EncryptedBundleCodec,
    private val transportKey: TransportKey,
) {
    fun classify(
        snapshot: SyncReplicaSnapshot,
        index: RemoteAuthorIndex,
        bundle: EncryptedBundle,
        storeCovered: Boolean = false,
    ): RemoteBundleClassification {
        val inspected = codec.inspectHeader(bundle)
        val header = (inspected as? InspectBundleHeaderResult.Success)?.header
        val inspectionFailure = (inspected as? InspectBundleHeaderResult.Failure)?.reason
        val existing = header?.let { snapshot.acceptedBundles[it.bundleId]?.bundle ?: snapshot.stagedBundles[it.bundleId]?.bundle }
        val decoded = header?.takeIf { it.context == snapshot.context && existing == null }
            ?.let { codec.decode(bundle, snapshot.context, transportKey) }
        val operation = (decoded as? DecodeBundleResult.Success)?.operation
        val decodingFailure = (decoded as? DecodeBundleResult.Failure)?.reason

        return when (val classified = classifyDecoded(snapshot, index, bundle, header, inspectionFailure, existing, operation, decodingFailure)) {
            RemoteBundleClassification.Covered -> if (storeCovered) RemoteBundleClassification.KnownAuthor(checkNotNull(operation)) else classified
            else -> classified
        }
    }

    /**
     * The author sequence of a new bundle of this workspace, used to order a page; zero when it cannot be decoded or
     * is already held, so such a bundle meets its outcome first.
     */
    fun applyOrder(
        snapshot: SyncReplicaSnapshot,
        bundle: EncryptedBundle,
    ): Long {
        val header = (codec.inspectHeader(bundle) as? InspectBundleHeaderResult.Success)?.header
        val held = header == null || header.context != snapshot.context ||
            header.bundleId in snapshot.acceptedBundles || header.bundleId in snapshot.stagedBundles
        if (held) return 0L
        val decoded = codec.decode(bundle, snapshot.context, transportKey) as? DecodeBundleResult.Success
        return decoded?.operation?.authorSequence ?: 0L
    }

    private fun classifyDecoded(
        snapshot: SyncReplicaSnapshot,
        index: RemoteAuthorIndex,
        bundle: EncryptedBundle,
        header: BundleHeader?,
        inspectionFailure: RemoteBundleFailure?,
        existing: EncryptedBundle?,
        operation: SyncOperation?,
        decodingFailure: RemoteBundleFailure?,
    ): RemoteBundleClassification = when {
        inspectionFailure != null -> {
            RemoteBundleClassification.Failure(inspectionFailure.toRemoteResult())
        }

        header?.context != snapshot.context -> {
            failure(RemoteAcceptanceFailure.WRONG_CONTEXT)
        }

        existing != null && existing != bundle -> {
            failure(RemoteAcceptanceFailure.REPLAY_CONFLICT)
        }

        existing != null -> {
            RemoteBundleClassification.Duplicate
        }

        decodingFailure != null -> {
            RemoteBundleClassification.Failure(decodingFailure.toRemoteResult())
        }

        operation == null -> {
            failure(RemoteAcceptanceFailure.INVALID_OPERATION)
        }

        else -> {
            classifyOperation(index, operation)
        }
    }

    private fun classifyOperation(
        index: RemoteAuthorIndex,
        operation: SyncOperation,
    ): RemoteBundleClassification = when {
        index.hasSequence(operation) -> {
            failure(RemoteAcceptanceFailure.SEQUENCE_CONFLICT)
        }

        operation.authorSequence <= index.coveredSequence(operation.authorId) -> {
            if (index.authorKey(operation.authorId) == operation.publicSigningKey) {
                RemoteBundleClassification.Covered
            } else {
                failure(RemoteAcceptanceFailure.SEQUENCE_CONFLICT)
            }
        }

        operation.payload == SyncOperationPayload.AuthorRegister && operation.authorSequence != 1L -> {
            failure(RemoteAcceptanceFailure.INVALID_OPERATION)
        }

        operation.authorSequence == 1L -> {
            classifyRegistration(operation)
        }

        else -> {
            classifyKnownAuthor(index, operation)
        }
    }

    private fun classifyRegistration(operation: SyncOperation): RemoteBundleClassification =
        if (operation.payload == SyncOperationPayload.AuthorRegister) {
            RemoteBundleClassification.Registration(operation)
        } else {
            failure(RemoteAcceptanceFailure.INVALID_OPERATION)
        }

    private fun classifyKnownAuthor(
        index: RemoteAuthorIndex,
        operation: SyncOperation
    ): RemoteBundleClassification {
        val key = index.authorKey(operation.authorId)
        return when {
            key == null -> RemoteBundleClassification.UnknownAuthor(operation)
            key != operation.publicSigningKey -> failure(RemoteAcceptanceFailure.SEQUENCE_CONFLICT)
            operation.payload == SyncOperationPayload.AuthorRegister -> failure(RemoteAcceptanceFailure.SEQUENCE_CONFLICT)
            else -> RemoteBundleClassification.KnownAuthor(operation)
        }
    }

    private fun failure(reason: RemoteAcceptanceFailure) = RemoteBundleClassification.Failure(RemoteAcceptanceResult.Failure(reason))
}

/**
 * The authors and sequences a replica holds during one page: the writer's reduction answers for the accepted
 * history, and this page's own accepted and staged (author, sequence) pairs (at most 128 staged) lie over it, so
 * classifying a bundle walks no history. Accepted and staged pairs are unique, because a second bundle at a held
 * pair is a sequence conflict and is never stored.
 */
internal class RemoteAuthorIndex(
    snapshot: SyncReplicaSnapshot,
    private val accepted: ReplicaReduction,
) {
    private val registrations = mutableMapOf<AuthorId, SyncOperation>()
    private val sequences = mutableSetOf<Pair<AuthorId, Long>>()

    init {
        snapshot.stagedBundles.values.forEach { stored -> sequences += stored.operation.authorId to stored.operation.authorSequence }
    }

    /** The author's key: from this page's accepted registration, the accepted history, or a merged checkpoint. */
    fun authorKey(authorId: AuthorId): PublicSigningKey? {
        return registrations[authorId]?.publicSigningKey ?: accepted.authorKey(authorId)
    }

    fun coveredSequence(authorId: AuthorId): Long {
        return accepted.coveredSequence(authorId)
    }

    fun hasSequence(operation: SyncOperation): Boolean {
        return (operation.authorId to operation.authorSequence) in sequences ||
            accepted.hasSequence(operation.authorId, operation.authorSequence)
    }

    fun accept(operation: SyncOperation) {
        sequences += operation.authorId to operation.authorSequence
        if (operation.authorSequence == 1L && operation.payload == SyncOperationPayload.AuthorRegister) {
            if (authorKey(operation.authorId) == null) registrations[operation.authorId] = operation
        }
    }

    fun stage(operation: SyncOperation) {
        sequences += operation.authorId to operation.authorSequence
    }

    fun drop(operation: SyncOperation) {
        sequences -= operation.authorId to operation.authorSequence
    }
}

internal enum class RemoteStepKind {
    ACCEPTED,
    STAGED,
    DUPLICATE,
}

internal sealed interface RemoteStep {
    data class Applied(
        val kind: RemoteStepKind,
        val next: SyncReplicaSnapshot,
    ) : RemoteStep

    data class Rejected(
        val result: RemoteAcceptanceResult.Failure,
    ) : RemoteStep
}

/**
 * A page applied in memory: the state after its accepted bundles, the bundles it accepted in the order applied,
 * their kinds, and the first rejection, if any.
 */
internal data class RemotePageApplication(
    val next: SyncReplicaSnapshot,
    val accepted: List<PreparedStoredBundle>,
    val kinds: List<RemoteStepKind>,
    val rejection: RemoteAcceptanceFailure?,
)

/**
 * Applies one remote bundle to an in-memory replica snapshot under the ADR 0006 rules, without touching storage.
 * A page runs it bundle by bundle in author-sequence order (stable), so each bundle sees exactly the state the bundles
 * before it left, as it would if the transport had delivered them one by one in that order.
 */
internal class RemoteBundleApplier(
    private val classifier: RemoteBundleClassifier,
) {
    /**
     * Applies [bundles] to [base] in author-sequence order, stopping at the first rejected one. CloudKit returns the
     * records of one page in no particular order, so a registration can follow its author's later operations; each
     * author's operations in sequence order are an order the transport could have delivered one by one. The sort is
     * stable, so bundles with equal sequences keep their transport order.
     */
    fun applyPage(
        base: SyncReplicaSnapshot,
        reduction: ReplicaReduction,
        bundles: List<ByteArray>,
        storeCovered: Boolean = false,
    ): RemotePageApplication {
        val index = RemoteAuthorIndex(base, reduction)
        val accepted = mutableListOf<PreparedStoredBundle>()
        var working = base
        val kinds = ArrayList<RemoteStepKind>(bundles.size)
        // Each key is a decode, so compute it once per bundle rather than per comparison.
        val ordered = bundles
            .map { bytes -> EncryptedBundle.fromBytes(bytes) }
            .map { bundle -> bundle to (bundle?.let { classifier.applyOrder(base, it) } ?: 0L) }
            .sortedBy { (_, order) -> order }
            .map { (bundle, _) -> bundle }
        for (bundle in ordered) {
            val step = bundle?.let { step(working, index, it, storeCovered, accepted::addAll) }
                ?: RemoteStep.Rejected(RemoteBundleFailure.OVERSIZED.toRemoteResult())
            when (step) {
                is RemoteStep.Rejected -> {
                    return RemotePageApplication(working, accepted, kinds, step.result.reason)
                }

                is RemoteStep.Applied -> {
                    working = step.next
                    kinds += step.kind
                }
            }
        }
        return RemotePageApplication(working, accepted, kinds, null)
    }

    private fun step(
        working: SyncReplicaSnapshot,
        index: RemoteAuthorIndex,
        bundle: EncryptedBundle,
        storeCovered: Boolean,
        onAccepted: (List<PreparedStoredBundle>) -> Unit,
    ): RemoteStep {
        return when (val classified = classifier.classify(working, index, bundle, storeCovered)) {
            is RemoteBundleClassification.Failure -> {
                RemoteStep.Rejected(classified.result)
            }

            RemoteBundleClassification.Duplicate,
            RemoteBundleClassification.Covered -> {
                RemoteStep.Applied(RemoteStepKind.DUPLICATE, working)
            }

            is RemoteBundleClassification.Registration -> {
                register(working, index, bundle, classified.operation, onAccepted)
            }

            is RemoteBundleClassification.UnknownAuthor -> {
                stage(working, index, bundle, classified.operation)
            }

            is RemoteBundleClassification.KnownAuthor -> {
                val prepared = listOf(PreparedStoredBundle(bundle, classified.operation))
                val clock = advanceRemoteClock(working.clockState, listOf(classified.operation))
                index.accept(classified.operation)
                onAccepted(prepared)
                RemoteStep.Applied(RemoteStepKind.ACCEPTED, working.expectedAfterAccepted(prepared, emptySet(), clock, null))
            }
        }
    }

    private fun register(
        working: SyncReplicaSnapshot,
        index: RemoteAuthorIndex,
        bundle: EncryptedBundle,
        operation: SyncOperation,
        onAccepted: (List<PreparedStoredBundle>) -> Unit,
    ): RemoteStep {
        val staged = working.stagedBundles.values.filter { it.operation.authorId == operation.authorId }
        val acceptedStaged = staged.filter {
            it.operation.publicSigningKey == operation.publicSigningKey &&
                it.operation.payload != SyncOperationPayload.AuthorRegister
        }.sortedBy { it.operation.authorSequence }.map { PreparedStoredBundle(it.bundle, it.operation) }
        val prepared = listOf(PreparedStoredBundle(bundle, operation)) + acceptedStaged
        val clock = advanceRemoteClock(working.clockState, prepared.map { it.operation })
        val stagedIds = staged.mapTo(mutableSetOf()) { it.operation.operationId }
        staged.forEach { index.drop(it.operation) }
        prepared.forEach { index.accept(it.operation) }
        onAccepted(prepared)
        return RemoteStep.Applied(RemoteStepKind.ACCEPTED, working.expectedAfterAccepted(prepared, stagedIds, clock, null))
    }

    private fun stage(
        working: SyncReplicaSnapshot,
        index: RemoteAuthorIndex,
        bundle: EncryptedBundle,
        operation: SyncOperation,
    ): RemoteStep {
        val stagedCount = working.stagedBundles.values.count { it.operation.authorId == operation.authorId }
        val atCapacity = stagedCount >= SyncFormatLimits.MAX_UNKNOWN_AUTHOR_BUNDLES ||
            working.stagedBundles.size >= SyncFormatLimits.MAX_STAGED_BUNDLES
        if (atCapacity) {
            return RemoteStep.Rejected(RemoteAcceptanceResult.Failure(RemoteAcceptanceFailure.DEFERRED_CAPACITY))
        }
        index.stage(operation)
        return RemoteStep.Applied(RemoteStepKind.STAGED, working.expectedAfterStaged(PreparedStoredBundle(bundle, operation), null))
    }
}
