package app.posato.feature.sync.data

import app.posato.feature.sync.bootstrap.ACCOUNT_BINDING_BYTES
import app.posato.feature.sync.bootstrap.AccountBinding
import app.posato.feature.sync.bootstrap.AnchorCreateResult
import app.posato.feature.sync.bootstrap.AnchorReadResult
import app.posato.feature.sync.bootstrap.WorkspaceAnchor
import app.posato.feature.sync.bootstrap.ZoneFetchResult
import app.posato.feature.sync.bootstrap.ZoneSaveResult
import app.posato.feature.sync.domain.KeyEpochId
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.TransportEpochId
import app.posato.feature.sync.domain.WorkspaceId
import app.posato.feature.sync.mailbox.BundleSaveResult
import app.posato.feature.sync.mailbox.BundleSweepResult
import app.posato.feature.sync.mailbox.ChangeFetchResult
import app.posato.feature.sync.mailbox.ChangePage
import app.posato.feature.sync.mailbox.ChunkDeleteResult
import app.posato.feature.sync.mailbox.MAILBOX_CURSOR_BYTES
import app.posato.feature.sync.mailbox.MAILBOX_PAGE_BUNDLES
import app.posato.feature.sync.mailbox.MailboxBundle
import app.posato.feature.sync.mailbox.MailboxCursor
import app.posato.feature.sync.mailbox.MemoryRemovalResumeStore
import app.posato.feature.sync.mailbox.RecordDeleteResult
import app.posato.feature.sync.mailbox.RemovalBudget
import app.posato.feature.sync.mailbox.RemovalOperation
import app.posato.feature.sync.mailbox.RemovalResumeStore
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointed
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import platform.Foundation.NSData
import platform.Foundation.NSThread
import platform.Foundation.create
import platform.posix.memcpy
import kotlin.concurrent.Volatile
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IosCloudKitMailboxAdapterTest {
    @Test
    fun `given the first page cursor when fetched then an empty native cursor reaches the provider`() = runTest {
        val nextCursor = testCursor()
        val provider = FakeIosCloudKitMailboxProvider(
            changePage = IosCloudChangePage(
                IosCloudChangeFetchStatus.Page,
                false,
                nextCursor.copyBytes().toCloudNSData(),
                emptyList(),
            ),
        )
        val firstPage = checkNotNull(MailboxCursor.fromBytes(byteArrayOf()))

        val result = removalAdapter(provider).fetchChanges(testBinding(), firstPage)

        assertEquals(ChangeFetchResult.Page(ChangePage(null, false, nextCursor)), result)
        assertContentEquals(byteArrayOf(), provider.seenCursors.single())
        assertContentEquals(testBinding().copyBytes(), provider.seenBindings.single())
    }

    @Test
    fun `given a zone outcome when fetched then the outcome matches`() = runTest {
        val cases = listOf(
            IosCloudZoneFetchStatus.Found to ZoneFetchResult.Found,
            IosCloudZoneFetchStatus.Missing to ZoneFetchResult.Missing,
            IosCloudZoneFetchStatus.Retryable to ZoneFetchResult.Retryable,
            IosCloudZoneFetchStatus.AccountChanged to ZoneFetchResult.AccountChanged,
            IosCloudZoneFetchStatus.UnknownOutcome to ZoneFetchResult.UnknownOutcome,
        )

        cases.forEach { (status, expected) ->
            val provider = FakeIosCloudKitMailboxProvider(zoneFetch = status)

            assertEquals(expected, IosBootstrapCloudAdapter(provider).fetchZone(testBinding()))
        }
    }

    @Test
    fun `given a zone outcome when saved then the outcome matches`() = runTest {
        val cases = listOf(
            IosCloudZoneSaveStatus.Created to ZoneSaveResult.Created,
            IosCloudZoneSaveStatus.AlreadyExists to ZoneSaveResult.AlreadyExists,
            IosCloudZoneSaveStatus.Retryable to ZoneSaveResult.Retryable,
            IosCloudZoneSaveStatus.AccountChanged to ZoneSaveResult.AccountChanged,
            IosCloudZoneSaveStatus.UnknownOutcome to ZoneSaveResult.UnknownOutcome,
        )

        cases.forEach { (status, expected) ->
            val provider = FakeIosCloudKitMailboxProvider(zoneSave = status)

            assertEquals(expected, IosBootstrapCloudAdapter(provider).saveZone(testBinding()))
        }
    }

    @Test
    fun `given found exact anchor fields when read then the identical anchor is found`() = runTest {
        val fields = anchorFieldBytes()
        val provider = FakeIosCloudKitMailboxProvider(anchorRead = IosCloudAnchorRead(IosCloudAnchorReadStatus.Found, fields.toCloudNSData()))

        assertEquals(AnchorReadResult.Found(testAnchor()), IosBootstrapCloudAdapter(provider).readAnchor(testBinding()))
    }

    @Test
    fun `given found wrong length fields when read then integrity fails without copying`() = runTest {
        val provider = FakeIosCloudKitMailboxProvider(
            anchorRead = IosCloudAnchorRead(IosCloudAnchorReadStatus.Found, MailboxUnguardedLengthNSData(47)),
        )

        assertEquals(AnchorReadResult.IntegrityFailure, IosBootstrapCloudAdapter(provider).readAnchor(testBinding()))
    }

    @Test
    fun `given a non found anchor outcome when read then the outcome matches`() = runTest {
        val cases = listOf(
            IosCloudAnchorReadStatus.Missing to AnchorReadResult.Missing,
            IosCloudAnchorReadStatus.Retryable to AnchorReadResult.Retryable,
            IosCloudAnchorReadStatus.AccountChanged to AnchorReadResult.AccountChanged,
            IosCloudAnchorReadStatus.UnknownOutcome to AnchorReadResult.UnknownOutcome,
            IosCloudAnchorReadStatus.IntegrityFailure to AnchorReadResult.IntegrityFailure,
        )

        cases.forEach { (status, expected) ->
            val provider = FakeIosCloudKitMailboxProvider(anchorRead = IosCloudAnchorRead(status, null))

            assertEquals(expected, IosBootstrapCloudAdapter(provider).readAnchor(testBinding()))
        }
    }

    @Test
    fun `given an anchor outcome when created then the outcome matches`() = runTest {
        val cases = listOf(
            IosCloudAnchorCreateStatus.Created to AnchorCreateResult.Created,
            IosCloudAnchorCreateStatus.Conflict to AnchorCreateResult.Conflict,
            IosCloudAnchorCreateStatus.Retryable to AnchorCreateResult.Retryable,
            IosCloudAnchorCreateStatus.AccountChanged to AnchorCreateResult.AccountChanged,
            IosCloudAnchorCreateStatus.UnknownOutcome to AnchorCreateResult.UnknownOutcome,
            IosCloudAnchorCreateStatus.IntegrityFailure to AnchorCreateResult.IntegrityFailure,
        )

        cases.forEach { (status, expected) ->
            val provider = FakeIosCloudKitMailboxProvider(anchorCreate = status)

            assertEquals(expected, IosBootstrapCloudAdapter(provider).createAnchor(testBinding(), testAnchor()))
        }
    }

    @Test
    fun `given a create when executed then the binding and anchor bytes are forwarded`() = runTest {
        val provider = FakeIosCloudKitMailboxProvider(anchorCreate = IosCloudAnchorCreateStatus.Created)
        val binding = testBinding()
        val anchor = testAnchor()

        assertEquals(AnchorCreateResult.Created, IosBootstrapCloudAdapter(provider).createAnchor(binding, anchor))
        assertContentEquals(binding.copyBytes(), provider.seenBindings.single())
        assertContentEquals(anchorFieldBytes(), provider.seenAnchorFields.single())
    }

    @Test
    fun `given a bundle outcome when saved then the outcome matches`() = runTest {
        val cases = listOf(
            IosCloudBundleSaveStatus.Saved to BundleSaveResult.Saved,
            IosCloudBundleSaveStatus.Identical to BundleSaveResult.Identical,
            IosCloudBundleSaveStatus.Conflict to BundleSaveResult.Conflict,
            IosCloudBundleSaveStatus.Retryable to BundleSaveResult.Retryable,
            IosCloudBundleSaveStatus.AccountChanged to BundleSaveResult.AccountChanged,
            IosCloudBundleSaveStatus.UnknownOutcome to BundleSaveResult.UnknownOutcome,
            IosCloudBundleSaveStatus.IntegrityFailure to BundleSaveResult.IntegrityFailure,
        )

        cases.forEach { (status, expected) ->
            val provider = FakeIosCloudKitMailboxProvider(bundleSave = status)

            assertEquals(expected, removalAdapter(provider).saveBundle(testBinding(), testIdentifier(), testPayload()))
        }
    }

    @Test
    fun `given a save when executed then the binding identifier and payload are forwarded`() = runTest {
        val provider = FakeIosCloudKitMailboxProvider(bundleSave = IosCloudBundleSaveStatus.Saved)
        val binding = testBinding()
        val identifier = testIdentifier()
        val payload = testPayload()

        assertEquals(BundleSaveResult.Saved, removalAdapter(provider).saveBundle(binding, identifier, payload))
        assertContentEquals(binding.copyBytes(), provider.seenBindings.single())
        assertContentEquals(identifier, provider.seenIdentifiers.single())
        assertContentEquals(payload, provider.seenPayloads.single())
    }

    @Test
    fun `given a page when fetched then the identical bundle and cursor cross`() = runTest {
        val identifier = testIdentifier()
        val payload = testPayload()
        val cursor = byteArrayOf(0x0A.toByte())
        val provider = FakeIosCloudKitMailboxProvider(
            changePage = IosCloudChangePage(
                IosCloudChangeFetchStatus.Page,
                true,
                cursor.toCloudNSData(),
                listOf(IosCloudBundle(identifier.toCloudNSData(), payload.toCloudNSData())),
            ),
        )

        val expected = ChangeFetchResult.Page(
            ChangePage(
                bundle = checkNotNull(MailboxBundle.fromParts(identifier, payload)),
                moreChanges = true,
                nextCursor = checkNotNull(MailboxCursor.fromBytes(cursor)),
            ),
        )

        assertEquals(expected, removalAdapter(provider).fetchChanges(testBinding(), testCursor()))
    }

    @Test
    fun `given a page without a bundle when fetched then the cursor still crosses`() = runTest {
        val cursor = byteArrayOf(0x0B.toByte())
        val provider = FakeIosCloudKitMailboxProvider(
            changePage = IosCloudChangePage(IosCloudChangeFetchStatus.Page, false, cursor.toCloudNSData(), emptyList()),
        )

        val expected = ChangeFetchResult.Page(
            ChangePage(bundle = null, moreChanges = false, nextCursor = checkNotNull(MailboxCursor.fromBytes(cursor))),
        )

        assertEquals(expected, removalAdapter(provider).fetchChanges(testBinding(), testCursor()))
    }

    @Test
    fun `given a short identifier or more bundles than a page holds when fetched then integrity fails`() = runTest {
        val shortIdentifier = FakeIosCloudKitMailboxProvider(
            changePage = IosCloudChangePage(
                IosCloudChangeFetchStatus.Page,
                false,
                byteArrayOf(0x01).toCloudNSData(),
                listOf(IosCloudBundle(byteArrayOf(1).toCloudNSData(), testPayload().toCloudNSData())),
            ),
        )

        assertEquals(
            ChangeFetchResult.IntegrityFailure,
            removalAdapter(shortIdentifier).fetchChanges(testBinding(), testCursor()),
        )

        val overfull = FakeIosCloudKitMailboxProvider(
            changePage = IosCloudChangePage(
                IosCloudChangeFetchStatus.Page,
                false,
                byteArrayOf(0x01).toCloudNSData(),
                List(MAILBOX_PAGE_BUNDLES + 1) { IosCloudBundle(testIdentifier().toCloudNSData(), testPayload().toCloudNSData()) },
            ),
        )

        assertEquals(
            ChangeFetchResult.IntegrityFailure,
            removalAdapter(overfull).fetchChanges(testBinding(), testCursor()),
        )
    }

    @Test
    fun `given an oversized cursor when fetched then integrity fails without copying`() = runTest {
        val provider = FakeIosCloudKitMailboxProvider(
            changePage = IosCloudChangePage(
                IosCloudChangeFetchStatus.Page,
                false,
                MailboxUnguardedLengthNSData(MAILBOX_CURSOR_BYTES + 1),
                emptyList(),
            ),
        )

        assertEquals(
            ChangeFetchResult.IntegrityFailure,
            removalAdapter(provider).fetchChanges(testBinding(), testCursor()),
        )
    }

    @Test
    fun `given a non page outcome when fetched then the outcome matches`() = runTest {
        val cases = listOf(
            IosCloudChangeFetchStatus.TokenExpired to ChangeFetchResult.TokenExpired,
            IosCloudChangeFetchStatus.ZoneMissing to ChangeFetchResult.ZoneMissing,
            IosCloudChangeFetchStatus.Retryable to ChangeFetchResult.Retryable,
            IosCloudChangeFetchStatus.AccountChanged to ChangeFetchResult.AccountChanged,
            IosCloudChangeFetchStatus.UnknownOutcome to ChangeFetchResult.UnknownOutcome,
            IosCloudChangeFetchStatus.IntegrityFailure to ChangeFetchResult.IntegrityFailure,
        )

        cases.forEach { (status, expected) ->
            val provider = FakeIosCloudKitMailboxProvider(
                changePage = IosCloudChangePage(status, false, null, emptyList()),
            )

            assertEquals(expected, removalAdapter(provider).fetchChanges(testBinding(), testCursor()))
        }
    }

    @Test
    fun `given a final delete outcome when deleted then the outcome matches`() = runTest {
        val cases = listOf(
            IosCloudRecordDeleteStatus.DeletedAndAbsent to RecordDeleteResult.DeletedAndAbsent,
            IosCloudRecordDeleteStatus.Retryable to RecordDeleteResult.Retryable,
            IosCloudRecordDeleteStatus.AccountChanged to RecordDeleteResult.AccountChanged,
            IosCloudRecordDeleteStatus.UnknownOutcome to RecordDeleteResult.UnknownOutcome,
        )

        cases.forEach { (status, expected) ->
            val provider = FakeIosCloudKitMailboxProvider(recordDelete = status)

            assertEquals(expected, removalAdapter(provider).deleteWorkspaceRecords(testBinding(), budget()))
            assertEquals(1, provider.deleteCalls)
        }
    }

    @Test
    fun `given lost checkpoint chunks when deleted then the names reach the provider and its outcome maps`() = runTest {
        val cases = listOf(
            IosCloudChunkDeleteStatus.Deleted to ChunkDeleteResult.DELETED,
            IosCloudChunkDeleteStatus.Refused to ChunkDeleteResult.REFUSED,
            IosCloudChunkDeleteStatus.Retryable to ChunkDeleteResult.FAILED,
            IosCloudChunkDeleteStatus.AccountChanged to ChunkDeleteResult.FAILED,
            IosCloudChunkDeleteStatus.UnknownOutcome to ChunkDeleteResult.FAILED,
        )
        val checkpoint = ByteArray(16) { 5 }
        val names = listOf(ByteArray(16) { 1 }, ByteArray(16) { 2 })

        cases.forEach { (status, expected) ->
            val provider = FakeIosCloudKitMailboxProvider(chunkDelete = status)

            assertEquals(expected, removalAdapter(provider).deleteCheckpointChunks(testBinding(), checkpoint, names))
            assertEquals(listOf(checkpoint.toList()) + names.map { name -> name.toList() }, provider.chunkDeleteNames)
        }
        val tooMany = List(10) { ByteArray(16) }
        val untouched = FakeIosCloudKitMailboxProvider()
        assertEquals(ChunkDeleteResult.REFUSED, removalAdapter(untouched).deleteCheckpointChunks(testBinding(), checkpoint, tooMany))
        assertTrue(untouched.chunkDeleteNames.isEmpty())
    }

    @Test
    fun `given a final sweep outcome when swept then the outcome matches`() = runTest {
        val cases = listOf(
            IosCloudBundleSweepStatus.Swept to BundleSweepResult.Swept,
            IosCloudBundleSweepStatus.AnchorPresent to BundleSweepResult.AnchorPresent,
            IosCloudBundleSweepStatus.Retryable to BundleSweepResult.Retryable,
            IosCloudBundleSweepStatus.AccountChanged to BundleSweepResult.AccountChanged,
            IosCloudBundleSweepStatus.UnknownOutcome to BundleSweepResult.UnknownOutcome,
        )

        cases.forEach { (status, expected) ->
            val provider = FakeIosCloudKitMailboxProvider(bundleSweep = status)

            assertEquals(expected, removalAdapter(provider).sweepBundlesIfAnchorMissing(testBinding(), budget()))
            assertEquals(1, provider.sweepCalls)
        }
    }

    @Test
    fun `given incomplete passes when deleting then each returned token starts the next pass`() = runTest {
        val provider = FakeIosCloudKitMailboxProvider(recordDelete = IosCloudRecordDeleteStatus.DeletedAndAbsent)
        provider.recordDeleteSequence += listOf(
            IosCloudRecordDeleteStatus.Incomplete to byteArrayOf(0, 1),
            IosCloudRecordDeleteStatus.Retryable to byteArrayOf(1),
        )

        val result = removalAdapter(provider).deleteWorkspaceRecords(testBinding(), budget())

        assertEquals(RecordDeleteResult.DeletedAndAbsent, result)
        assertEquals(listOf(null, listOf<Byte>(0, 1), listOf<Byte>(1)), provider.seenDeleteTokens.map { it?.toList() })
    }

    @Test
    fun `given a sweep stopped after progress when a new adapter sweeps then the saved token reaches the provider`() = runTest {
        val resume = MemoryRemovalResumeStore()
        val first = FakeIosCloudKitMailboxProvider(bundleSweep = IosCloudBundleSweepStatus.Retryable)
        first.bundleSweepSequence += IosCloudBundleSweepStatus.Incomplete to byteArrayOf(7, 7)
        assertEquals(BundleSweepResult.Retryable, removalAdapter(first, resume).sweepBundlesIfAnchorMissing(testBinding(), budget()))

        val relaunched = FakeIosCloudKitMailboxProvider(bundleSweep = IosCloudBundleSweepStatus.Swept)
        val result = removalAdapter(relaunched, resume).sweepBundlesIfAnchorMissing(testBinding(), budget())

        assertEquals(BundleSweepResult.Swept, result)
        assertContentEquals(byteArrayOf(7, 7), relaunched.seenSweepTokens.single())
    }

    @Test
    fun `given incomplete without a usable token when deleting then the press ends unknown`() = runTest {
        for (token in listOf(null, ByteArray(0), ByteArray(RemovalOperation.DELETE_WORKSPACE_RECORDS.maximumCheckpointBytes + 1))) {
            val provider = FakeIosCloudKitMailboxProvider(recordDelete = IosCloudRecordDeleteStatus.DeletedAndAbsent)
            provider.recordDeleteSequence += IosCloudRecordDeleteStatus.Incomplete to token

            assertEquals(RecordDeleteResult.UnknownOutcome, removalAdapter(provider).deleteWorkspaceRecords(testBinding(), budget()))
            assertEquals(1, provider.deleteCalls)
        }
    }

    @Test
    fun `given the pass carriers when described then tokens stay redacted`() {
        assertEquals(
            "IosCloudRecordDeletePass(redacted)",
            IosCloudRecordDeletePass(IosCloudRecordDeleteStatus.Incomplete, null).toString(),
        )
        assertEquals(
            "IosCloudBundleSweepPass(redacted)",
            IosCloudBundleSweepPass(IosCloudBundleSweepStatus.Incomplete, null).toString(),
        )
    }

    @Test
    fun `given a cancelled fetch when executed then cancel reaches the provider`() = runTest {
        val provider = BlockingFakeMailboxProvider()
        val job = launch(Dispatchers.Default) {
            removalAdapter(provider).fetchChanges(testBinding(), testCursor())
        }

        withTimeout(10_000) {
            while (!provider.entered) {
                kotlinx.coroutines.delay(10)
            }
        }
        job.cancelAndJoin()

        assertTrue(provider.cancelRecorded)
        assertTrue(job.isCancelled)
    }

    @Test
    fun `given a call on the test dispatcher when cancelled then cancel is still delivered`() = runTest {
        val provider = BlockingFakeMailboxProvider()
        val job = launch {
            removalAdapter(provider).fetchChanges(testBinding(), testCursor())
        }

        while (!provider.entered) {
            kotlinx.coroutines.delay(10)
        }
        job.cancelAndJoin()

        assertTrue(provider.cancelRecorded)
        assertTrue(job.isCancelled)
    }

    @Test
    fun `given the new mailbox carriers when described then values stay redacted`() {
        assertEquals(
            "IosCloudAnchorRead(redacted)",
            IosCloudAnchorRead(IosCloudAnchorReadStatus.Found, null).toString(),
        )
        assertEquals(
            "IosCloudChangePage(redacted)",
            IosCloudChangePage(IosCloudChangeFetchStatus.Page, false, null, emptyList()).toString(),
        )
    }

    @Test
    fun `given a fetch when executed then the binding and cursor are forwarded`() = runTest {
        val provider = FakeIosCloudKitMailboxProvider(
            changePage = IosCloudChangePage(IosCloudChangeFetchStatus.ZoneMissing, false, null, emptyList()),
        )
        val binding = testBinding()
        val cursor = testCursor()

        assertEquals(ChangeFetchResult.ZoneMissing, removalAdapter(provider).fetchChanges(binding, cursor))
        assertContentEquals(binding.copyBytes(), provider.seenBindings.single())
        assertContentEquals(cursor.copyBytes(), provider.seenCursors.single())
    }
}

private fun testBinding(): AccountBinding {
    return checkNotNull(AccountBinding.fromBytes(ByteArray(ACCOUNT_BINDING_BYTES) { index -> index.toByte() }))
}

private fun testCursor(): MailboxCursor {
    return checkNotNull(MailboxCursor.fromBytes(byteArrayOf(0x01)))
}

private fun testIdentifier(): ByteArray {
    return byteArrayOf(
        0x12,
        0x3E,
        0x45,
        0x67,
        0xE8.toByte(),
        0x9B.toByte(),
        0x42,
        0xD3.toByte(),
        0xA4.toByte(),
        0x56,
        0x42,
        0x66,
        0x14,
        0x17,
        0x40,
        0x00,
    )
}

private fun testPayload(): ByteArray {
    return byteArrayOf(0x01, 0x02)
}

private fun testAnchor(): WorkspaceAnchor {
    val workspace = byteArrayOf(
        0x12,
        0x3E,
        0x45,
        0x67,
        0xE8.toByte(),
        0x9B.toByte(),
        0x42,
        0xD3.toByte(),
        0xA4.toByte(),
        0x56,
        0x42,
        0x66,
        0x14,
        0x17,
        0x40,
        0x00,
    )
    val transport = workspace.copyOf().also { it[15] = 0x01 }
    val keyEpoch = workspace.copyOf().also { it[15] = 0x02 }
    return WorkspaceAnchor(
        workspaceId = WorkspaceId(checkNotNull(SyncIdentifier.fromUuidV4Bytes(workspace))),
        transportEpochId = TransportEpochId(checkNotNull(SyncIdentifier.fromUuidV4Bytes(transport))),
        keyEpochId = KeyEpochId(checkNotNull(SyncIdentifier.fromUuidV4Bytes(keyEpoch))),
    )
}

private fun anchorFieldBytes(): ByteArray {
    val workspace = testAnchor().workspaceId.value.copyBytes()
    val transport = testAnchor().transportEpochId.value.copyBytes()
    val keyEpoch = testAnchor().keyEpochId.value.copyBytes()
    return workspace + transport + keyEpoch
}

private class MailboxUnguardedLengthNSData(
    private val reportedLength: Int,
) : NSData() {
    override fun length(): ULong = reportedLength.toULong()

    override fun bytes(): CPointer<out CPointed>? {
        error("Wrong-sized native data must not be copied")
    }
}

private class FakeIosCloudKitMailboxProvider(
    var zoneFetch: IosCloudZoneFetchStatus = IosCloudZoneFetchStatus.Retryable,
    var zoneSave: IosCloudZoneSaveStatus = IosCloudZoneSaveStatus.Retryable,
    var anchorRead: IosCloudAnchorRead = IosCloudAnchorRead(IosCloudAnchorReadStatus.Retryable, null),
    var anchorCreate: IosCloudAnchorCreateStatus = IosCloudAnchorCreateStatus.Retryable,
    var bundleSave: IosCloudBundleSaveStatus = IosCloudBundleSaveStatus.Retryable,
    var changePage: IosCloudChangePage = IosCloudChangePage(IosCloudChangeFetchStatus.Retryable, false, null, emptyList()),
    var recordDelete: IosCloudRecordDeleteStatus = IosCloudRecordDeleteStatus.Retryable,
    var bundleSweep: IosCloudBundleSweepStatus = IosCloudBundleSweepStatus.Retryable,
    var chunkDelete: IosCloudChunkDeleteStatus = IosCloudChunkDeleteStatus.Retryable,
) : IosCloudKitMailboxProvider {
    val chunkDeleteNames = mutableListOf<List<Byte>>()

    override fun deleteCheckpointChunks(
        binding: NSData,
        checkpointId: NSData,
        identifiers: List<NSData>,
    ): IosCloudChunkDeleteStatus {
        chunkDeleteNames.add(checkpointId.copyBytes().toList())
        identifiers.forEach { name -> chunkDeleteNames.add(name.copyBytes().toList()) }
        return chunkDelete
    }

    val seenBindings = mutableListOf<ByteArray>()
    val seenAnchorFields = mutableListOf<ByteArray>()
    val seenIdentifiers = mutableListOf<ByteArray>()
    val seenPayloads = mutableListOf<ByteArray>()
    val seenCursors = mutableListOf<ByteArray>()

    override fun fetchZone(binding: NSData): IosCloudZoneFetchStatus {
        seenBindings += binding.copyBytes()
        return zoneFetch
    }

    override fun saveZone(binding: NSData): IosCloudZoneSaveStatus {
        seenBindings += binding.copyBytes()
        return zoneSave
    }

    override fun readAnchor(binding: NSData): IosCloudAnchorRead {
        seenBindings += binding.copyBytes()
        return anchorRead
    }

    override fun createAnchor(
        binding: NSData,
        fields: NSData,
    ): IosCloudAnchorCreateStatus {
        seenBindings += binding.copyBytes()
        seenAnchorFields += fields.copyBytes()
        return anchorCreate
    }

    override fun saveBundle(
        binding: NSData,
        identifier: NSData,
        payload: NSData,
    ): IosCloudBundleSaveStatus {
        seenBindings += binding.copyBytes()
        seenIdentifiers += identifier.copyBytes()
        seenPayloads += payload.copyBytes()
        return bundleSave
    }

    override fun fetchFirstRecord(
        binding: NSData,
        identifiers: List<NSData>,
    ): IosCloudRecordLookup {
        return IosCloudRecordLookup(IosCloudRecordLookupStatus.NotFound, null, null)
    }

    override fun fetchChanges(
        binding: NSData,
        cursor: NSData,
    ): IosCloudChangePage {
        seenBindings += binding.copyBytes()
        seenCursors += cursor.copyBytes()
        return changePage
    }

    val recordDeleteSequence = ArrayDeque<Pair<IosCloudRecordDeleteStatus, ByteArray?>>()
    val bundleSweepSequence = ArrayDeque<Pair<IosCloudBundleSweepStatus, ByteArray?>>()
    val seenDeleteTokens = mutableListOf<ByteArray?>()
    val seenSweepTokens = mutableListOf<ByteArray?>()
    var deleteCalls = 0
    var sweepCalls = 0

    override fun deleteWorkspaceRecords(
        binding: NSData,
        resumeToken: NSData?,
    ): IosCloudRecordDeletePass {
        seenBindings += binding.copyBytes()
        seenDeleteTokens += resumeToken?.copyBytes()
        deleteCalls += 1
        val (status, token) = recordDeleteSequence.removeFirstOrNull() ?: (recordDelete to null)
        return IosCloudRecordDeletePass(status, token?.toCloudNSData())
    }

    override fun sweepBundlesIfAnchorMissing(
        binding: NSData,
        resumeToken: NSData?,
    ): IosCloudBundleSweepPass {
        seenBindings += binding.copyBytes()
        seenSweepTokens += resumeToken?.copyBytes()
        sweepCalls += 1
        val (status, token) = bundleSweepSequence.removeFirstOrNull() ?: (bundleSweep to null)
        return IosCloudBundleSweepPass(status, token?.toCloudNSData())
    }

    override fun cancelInflight() = Unit
}

private class BlockingFakeMailboxProvider : IosCloudKitMailboxProvider {
    @Volatile
    var entered = false

    @Volatile
    var cancelRecorded = false

    private fun unimplemented(): Nothing = error("Only fetchChanges is implemented")

    override fun fetchZone(binding: NSData): IosCloudZoneFetchStatus = unimplemented()

    override fun saveZone(binding: NSData): IosCloudZoneSaveStatus = unimplemented()

    override fun readAnchor(binding: NSData): IosCloudAnchorRead = unimplemented()

    override fun createAnchor(
        binding: NSData,
        fields: NSData,
    ): IosCloudAnchorCreateStatus = unimplemented()

    override fun saveBundle(
        binding: NSData,
        identifier: NSData,
        payload: NSData,
    ): IosCloudBundleSaveStatus = unimplemented()

    override fun deleteCheckpointChunks(
        binding: NSData,
        checkpointId: NSData,
        identifiers: List<NSData>,
    ): IosCloudChunkDeleteStatus {
        return IosCloudChunkDeleteStatus.UnknownOutcome
    }

    override fun fetchFirstRecord(
        binding: NSData,
        identifiers: List<NSData>,
    ): IosCloudRecordLookup {
        return IosCloudRecordLookup(IosCloudRecordLookupStatus.NotFound, null, null)
    }

    override fun fetchChanges(
        binding: NSData,
        cursor: NSData,
    ): IosCloudChangePage {
        entered = true
        while (!cancelRecorded) {
            NSThread.sleepForTimeInterval(0.005)
        }
        return IosCloudChangePage(IosCloudChangeFetchStatus.UnknownOutcome, false, null, emptyList())
    }

    override fun deleteWorkspaceRecords(
        binding: NSData,
        resumeToken: NSData?,
    ): IosCloudRecordDeletePass = unimplemented()

    override fun sweepBundlesIfAnchorMissing(
        binding: NSData,
        resumeToken: NSData?,
    ): IosCloudBundleSweepPass = unimplemented()

    override fun cancelInflight() {
        cancelRecorded = true
    }
}

@OptIn(BetaInteropApi::class)
private fun ByteArray.toCloudNSData(): NSData {
    if (isEmpty()) return NSData.create(bytes = null, length = 0uL)
    return usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
    }
}

@OptIn(BetaInteropApi::class)
private fun NSData.copyBytes(): ByteArray {
    val result = ByteArray(length.toInt())
    if (result.isEmpty()) return result
    result.usePinned { pinned ->
        memcpy(pinned.addressOf(0), bytes, length)
    }
    return result
}

private fun removalAdapter(
    provider: IosCloudKitMailboxProvider,
    resume: RemovalResumeStore = MemoryRemovalResumeStore(),
): IosMailboxAdapter = IosMailboxAdapter(provider, resume)

private fun budget(): RemovalBudget = RemovalBudget.WhileProgressing()
