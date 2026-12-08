package app.posato.feature.sync.macos

import app.posato.feature.sync.bootstrap.ACCOUNT_BINDING_BYTES
import app.posato.feature.sync.bootstrap.AccountBinding
import app.posato.feature.sync.mailbox.BundleSaveResult
import app.posato.feature.sync.mailbox.BundleSweepResult
import app.posato.feature.sync.mailbox.ChangeFetchResult
import app.posato.feature.sync.mailbox.ChangePage
import app.posato.feature.sync.mailbox.ChunkDeleteResult
import app.posato.feature.sync.mailbox.MAILBOX_PAGE_BUNDLES
import app.posato.feature.sync.mailbox.MailboxBundle
import app.posato.feature.sync.mailbox.MailboxCursor
import app.posato.feature.sync.mailbox.MemoryRemovalResumeStore
import app.posato.feature.sync.mailbox.RecordDeleteResult
import app.posato.feature.sync.mailbox.RecordLookupResult
import app.posato.feature.sync.mailbox.RemovalBudget
import app.posato.feature.sync.mailbox.RemovalResumeStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TestTimeSource

class MacOsMailboxAdapterTest {
    @Test
    fun `given an expired token when fetching then recovery has a distinct outcome`() = runTest {
        val adapter = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.TokenExpired)))
        assertEquals(ChangeFetchResult.TokenExpired, adapter.fetchChanges(binding(), cursor()))
    }

    @Test
    fun `given created bundle when saving then saved is returned`() = runTest {
        val adapter = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.Created)))

        assertEquals(BundleSaveResult.Saved, adapter.saveBundle(binding(), identifier(), byteArrayOf(1, 2)))
    }

    @Test
    fun `given identical bundle when saving then identical is returned`() = runTest {
        val adapter = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.Identical)))

        assertEquals(BundleSaveResult.Identical, adapter.saveBundle(binding(), identifier(), byteArrayOf(1)))
    }

    @Test
    fun `given conflict bundle when saving then conflict is returned`() = runTest {
        val adapter = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.Conflict)))

        assertEquals(BundleSaveResult.Conflict, adapter.saveBundle(binding(), identifier(), byteArrayOf(1)))
    }

    @Test
    fun `given integrity failure when saving then integrity failure is returned`() = runTest {
        val adapter = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.IntegrityFailure)))

        assertEquals(BundleSaveResult.IntegrityFailure, adapter.saveBundle(binding(), identifier(), byteArrayOf(1)))
    }

    @Test
    fun `given page when fetching then the bundle and cursor are returned`() = runTest {
        val page = pageBytes(more = false, cursor = byteArrayOf(4, 5), identifier = identifier(), bundle = byteArrayOf(6))
        val transport = FakeTransport(message(SyncCompanionOutcome.Found, page))
        val adapter = newAdapter(transport)

        val result = adapter.fetchChanges(binding(), cursor())

        assertIs<ChangeFetchResult.Page>(result)
        assertEquals(false, result.page.moreChanges)
        assertEquals(MailboxCursor.fromBytes(byteArrayOf(4, 5)), result.page.nextCursor)
        assertEquals(MailboxBundle.fromParts(identifier(), byteArrayOf(6)), result.page.bundles.single())
    }

    @Test
    fun `given empty page when fetching then no bundle with more changes is returned`() = runTest {
        val page = pageBytes(more = true, cursor = byteArrayOf(7), identifier = null, bundle = null)
        val transport = FakeTransport(message(SyncCompanionOutcome.Found, page))
        val adapter = newAdapter(transport)

        val result = adapter.fetchChanges(binding(), cursor())

        assertIs<ChangeFetchResult.Page>(result)
        assertTrue(result.page.bundles.isEmpty())
        assertEquals(true, result.page.moreChanges)
    }

    @Test
    fun `given a page of several bundles when fetching then they are returned in page order`() = runTest {
        val entries = (1..3).map { index -> ByteArray(16) { index.toByte() } to ByteArray(index) { 5 } }
        val transport = FakeTransport(message(SyncCompanionOutcome.Found, countedPageBytes(entries, entries.size)))
        val adapter = newAdapter(transport)

        val result = adapter.fetchChanges(binding(), cursor())

        assertIs<ChangeFetchResult.Page>(result)
        assertEquals(entries.map { (id, bytes) -> MailboxBundle.fromParts(id, bytes) }, result.page.bundles)
    }

    @Test
    fun `given a page claiming more bundles than the limit when fetching then integrity failure is returned`() = runTest {
        val entries = List(MAILBOX_PAGE_BUNDLES + 1) { identifier() to byteArrayOf(1) }
        val transport = FakeTransport(message(SyncCompanionOutcome.Found, countedPageBytes(entries, entries.size)))
        val adapter = newAdapter(transport)

        assertEquals(ChangeFetchResult.IntegrityFailure, adapter.fetchChanges(binding(), cursor()))
    }

    @Test
    fun `given missing zone when fetching then zone missing is returned`() = runTest {
        val adapter = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.Missing)))

        assertEquals(ChangeFetchResult.ZoneMissing, adapter.fetchChanges(binding(), cursor()))
    }

    @Test
    fun `given malformed page when fetching then integrity failure is returned`() = runTest {
        val transport = FakeTransport(message(SyncCompanionOutcome.Found, byteArrayOf(1, 2, 3)))
        val adapter = newAdapter(transport)

        assertEquals(ChangeFetchResult.IntegrityFailure, adapter.fetchChanges(binding(), cursor()))
    }

    @Test
    fun `given trailing bytes when fetching then integrity failure is returned`() = runTest {
        val page = pageBytes(more = false, cursor = ByteArray(0), identifier = null, bundle = null) + byteArrayOf(9)
        val transport = FakeTransport(message(SyncCompanionOutcome.Found, page))
        val adapter = newAdapter(transport)

        assertEquals(ChangeFetchResult.IntegrityFailure, adapter.fetchChanges(binding(), cursor()))
    }

    @Test
    fun `given deleted records when deleting then deleted and absent is returned`() = runTest {
        val adapter = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.DeletedAndAbsent)))

        assertEquals(RecordDeleteResult.DeletedAndAbsent, adapter.deleteWorkspaceRecords(binding(), removalBudget()))
    }

    @Test
    fun `given unknown exchange when deleting then retryable is returned`() = runTest {
        val transport = FakeTransport(CompanionExchange.Unknown)
        val adapter = newAdapter(transport)

        assertEquals(RecordDeleteResult.Retryable, adapter.deleteWorkspaceRecords(binding(), removalBudget()))
        assertEquals(RemovalBudget.NO_PROGRESS_LIMIT, transport.exchangeCount)
    }

    @Test
    fun `given incomplete then deleted when deleting then the resume token is sent`() = runTest {
        val token = byteArrayOf(4, 5, 6)
        val transport = FakeTransport(
            message(SyncCompanionOutcome.Incomplete, token),
            outcome(SyncCompanionOutcome.DeletedAndAbsent),
        )
        val adapter = newAdapter(transport)

        assertEquals(RecordDeleteResult.DeletedAndAbsent, adapter.deleteWorkspaceRecords(binding(), removalBudget()))

        val expected = MacOsSyncCompanionProtocol.deleteResumePayload(ByteArray(ACCOUNT_BINDING_BYTES) { 7 }, token)
        assertTrue(checkNotNull(transport.lastSentPayload).contentEquals(expected))
    }

    @Test
    fun `given malformed resume token when deleting then unknown outcome is returned`() = runTest {
        val transport = FakeTransport(
            message(SyncCompanionOutcome.Incomplete, ByteArray(MacOsSyncCompanionProtocol.DELETE_RESUME_TOKEN_BYTES + 1)),
        )
        val adapter = newAdapter(transport)

        assertEquals(RecordDeleteResult.UnknownOutcome, adapter.deleteWorkspaceRecords(binding(), removalBudget()))
        assertEquals(1, transport.exchangeCount)
    }

    @Test
    fun `given malformed resume token when sweeping then unknown outcome is returned`() = runTest {
        val transport = FakeTransport(
            message(SyncCompanionOutcome.Incomplete, ByteArray(MacOsSyncCompanionProtocol.CURSOR_BYTES + 1)),
        )
        val adapter = newAdapter(transport)

        assertEquals(BundleSweepResult.UnknownOutcome, adapter.sweepBundlesIfAnchorMissing(binding(), removalBudget()))
        assertEquals(1, transport.exchangeCount)
    }

    @Test
    fun `given advancing cursors past ten passes when removing then one call finishes`() = runTest {
        // A long zone history needs more than ten bounded passes. Under the
        // removal budget one call keeps resuming while every cursor is new.
        val tokens = (0..200).map { byteArrayOf(it.toByte()) }
        val script = tokens.dropLast(1).map { message(SyncCompanionOutcome.Incomplete, it) } +
            outcome(SyncCompanionOutcome.DeletedAndAbsent)
        val transport = FakeTransport(*script.toTypedArray())
        val adapter = newAdapter(transport)

        assertEquals(RecordDeleteResult.DeletedAndAbsent, adapter.deleteWorkspaceRecords(binding(), removalBudget()))
        assertEquals(201, transport.exchangeCount)
        val resumedPayload = MacOsSyncCompanionProtocol.deleteResumePayload(
            ByteArray(ACCOUNT_BINDING_BYTES) { 7 },
            tokens[9],
        )
        assertTrue(checkNotNull(transport.sentPayloads[10]).contentEquals(resumedPayload))
    }

    @Test
    fun `given advancing cursors past ten passes when removal sweeps then one call finishes`() = runTest {
        val tokens = (0..25).map { byteArrayOf(it.toByte()) }
        val script = tokens.dropLast(1).map { message(SyncCompanionOutcome.Incomplete, it) } +
            outcome(SyncCompanionOutcome.Swept)
        val transport = FakeTransport(*script.toTypedArray())
        val adapter = newAdapter(transport)

        assertEquals(BundleSweepResult.Swept, adapter.sweepBundlesIfAnchorMissing(binding(), removalBudget()))
        assertEquals(26, transport.exchangeCount)
    }

    @Test
    fun `given a cursor that stops advancing when removing then three passes without progress end it`() = runTest {
        val stalled = byteArrayOf(4, 5)
        val transport = FakeTransport(
            message(SyncCompanionOutcome.Incomplete, byteArrayOf(1)),
            message(SyncCompanionOutcome.Incomplete, stalled),
            message(SyncCompanionOutcome.Incomplete, stalled),
            message(SyncCompanionOutcome.Incomplete, stalled),
            message(SyncCompanionOutcome.Incomplete, stalled),
            outcome(SyncCompanionOutcome.DeletedAndAbsent),
        )
        val adapter = newAdapter(transport)

        assertEquals(RecordDeleteResult.Retryable, adapter.deleteWorkspaceRecords(binding(), removalBudget()))
        assertEquals(5, transport.exchangeCount)
    }

    @Test
    fun `given a cursor seen earlier in the press when removing then it counts as no progress`() = runTest {
        val first = byteArrayOf(1)
        val second = byteArrayOf(2)
        val transport = FakeTransport(
            message(SyncCompanionOutcome.Incomplete, first),
            message(SyncCompanionOutcome.Incomplete, second),
            message(SyncCompanionOutcome.Incomplete, first),
            message(SyncCompanionOutcome.Incomplete, second),
            message(SyncCompanionOutcome.Incomplete, first),
            outcome(SyncCompanionOutcome.DeletedAndAbsent),
        )
        val adapter = newAdapter(transport)

        assertEquals(RecordDeleteResult.Retryable, adapter.deleteWorkspaceRecords(binding(), removalBudget()))
        assertEquals(5, transport.exchangeCount)
    }

    @Test
    fun `given repeated unknown exchanges when removing then three in a row end it and keep the cursor`() = runTest {
        val token = byteArrayOf(4, 5)
        val transport = FakeTransport(
            message(SyncCompanionOutcome.Incomplete, token),
            CompanionExchange.Unknown,
            CompanionExchange.Unknown,
            CompanionExchange.Unknown,
            outcome(SyncCompanionOutcome.DeletedAndAbsent),
        )
        val adapter = newAdapter(transport)
        val data = binding()

        assertEquals(RecordDeleteResult.Retryable, adapter.deleteWorkspaceRecords(data, removalBudget()))
        assertEquals(4, transport.exchangeCount)
        assertEquals(RecordDeleteResult.DeletedAndAbsent, adapter.deleteWorkspaceRecords(data, removalBudget()))
        val resumedPayload = MacOsSyncCompanionProtocol.deleteResumePayload(
            ByteArray(ACCOUNT_BINDING_BYTES) { 7 },
            token,
        )
        assertTrue(checkNotNull(transport.sentPayloads[4]).contentEquals(resumedPayload))
    }

    @Test
    fun `given a resumed cursor that does not advance when removing again then three passes end it`() = runTest {
        val token = byteArrayOf(4, 5)
        val transport = FakeTransport(
            message(SyncCompanionOutcome.Incomplete, token),
            CompanionExchange.Unknown,
            CompanionExchange.Unknown,
            CompanionExchange.Unknown,
            message(SyncCompanionOutcome.Incomplete, token),
            message(SyncCompanionOutcome.Incomplete, token),
            message(SyncCompanionOutcome.Incomplete, token),
            outcome(SyncCompanionOutcome.DeletedAndAbsent),
        )
        val adapter = newAdapter(transport)
        val data = binding()

        assertEquals(RecordDeleteResult.Retryable, adapter.deleteWorkspaceRecords(data, removalBudget()))
        assertEquals(RecordDeleteResult.Retryable, adapter.deleteWorkspaceRecords(data, removalBudget()))
        assertEquals(7, transport.exchangeCount)
    }

    @Test
    fun `given advancing cursors past the ceiling when removing then the call ends and the next resumes`() = runTest {
        val time = TestTimeSource()
        val tokens = (0..29).map { byteArrayOf(it.toByte()) }
        val script = tokens.dropLast(1).map { message(SyncCompanionOutcome.Incomplete, it) } +
            outcome(SyncCompanionOutcome.DeletedAndAbsent)
        val transport = FakeTransport(*script.toTypedArray(), onTransact = { time += 1.minutes })
        val adapter = newAdapter(transport)
        val data = binding()
        val budget = RemovalBudget.WhileProgressing(ceiling = 20.minutes, timeSource = time)

        assertEquals(RecordDeleteResult.Retryable, adapter.deleteWorkspaceRecords(data, budget))
        assertEquals(20, transport.exchangeCount)
        assertEquals(RecordDeleteResult.DeletedAndAbsent, adapter.deleteWorkspaceRecords(data, budget))
        assertEquals(30, transport.exchangeCount)
    }

    @Test
    fun `given cancellation during a removal when removing again then it resumes from the banked cursor`() = runTest {
        // Regression guard written before the loop change: a quit or a
        // cancelled caller keeps the last banked cursor in memory.
        val token = byteArrayOf(4, 5)
        val transport = FakeTransport(
            message(SyncCompanionOutcome.Incomplete, token),
            outcome(SyncCompanionOutcome.DeletedAndAbsent),
            onTransact = { if (it == 2) throw CancellationException("quit") },
        )
        val adapter = newAdapter(transport)
        val data = binding()

        assertFailsWith<CancellationException> { adapter.deleteWorkspaceRecords(data, removalBudget()) }
        assertEquals(RecordDeleteResult.DeletedAndAbsent, adapter.deleteWorkspaceRecords(data, removalBudget()))
        val resumedPayload = MacOsSyncCompanionProtocol.deleteResumePayload(
            ByteArray(ACCOUNT_BINDING_BYTES) { 7 },
            token,
        )
        assertTrue(checkNotNull(transport.sentPayloads[2]).contentEquals(resumedPayload))
    }

    @Test
    fun `given unknown outcome after a checkpoint when deleting again then it starts from the beginning`() = runTest {
        val transport = FakeTransport(
            message(SyncCompanionOutcome.Incomplete, byteArrayOf(4, 5)),
            outcome(SyncCompanionOutcome.UnknownOutcome),
            outcome(SyncCompanionOutcome.DeletedAndAbsent),
        )
        val resume = MemoryRemovalResumeStore()

        assertEquals(RecordDeleteResult.UnknownOutcome, newAdapter(transport, resume).deleteWorkspaceRecords(binding(), removalBudget()))
        assertEquals(RecordDeleteResult.DeletedAndAbsent, newAdapter(transport, resume).deleteWorkspaceRecords(binding(), removalBudget()))
        val plainPayload = MacOsSyncCompanionProtocol.cloudPayload(ByteArray(ACCOUNT_BINDING_BYTES) { 7 })
        assertTrue(checkNotNull(transport.sentPayloads[2]).contentEquals(plainPayload))
    }

    @Test
    fun `given a retryable end after a checkpoint when a new adapter sweeps then it resumes from the saved token`() = runTest {
        val token = byteArrayOf(4, 5)
        val transport = FakeTransport(
            message(SyncCompanionOutcome.Incomplete, token),
            outcome(SyncCompanionOutcome.Retryable),
            outcome(SyncCompanionOutcome.Swept),
        )
        val resume = MemoryRemovalResumeStore()

        assertEquals(BundleSweepResult.Retryable, newAdapter(transport, resume).sweepBundlesIfAnchorMissing(binding(), removalBudget()))
        assertEquals(BundleSweepResult.Swept, newAdapter(transport, resume).sweepBundlesIfAnchorMissing(binding(), removalBudget()))
        val resumedPayload = MacOsSyncCompanionProtocol.cursorPayload(ByteArray(ACCOUNT_BINDING_BYTES) { 7 }, token)
        assertTrue(checkNotNull(transport.sentPayloads[2]).contentEquals(resumedPayload))
    }

    @Test
    fun `given terminal outcome when deleting then the stored cursor is cleared`() = runTest {
        val transport = FakeTransport(
            message(SyncCompanionOutcome.Incomplete, byteArrayOf(4, 5)),
            outcome(SyncCompanionOutcome.Retryable),
            outcome(SyncCompanionOutcome.DeletedAndAbsent),
            outcome(SyncCompanionOutcome.DeletedAndAbsent),
        )
        val adapter = newAdapter(transport)
        val data = binding()

        assertEquals(RecordDeleteResult.Retryable, adapter.deleteWorkspaceRecords(data, removalBudget()))
        assertEquals(RecordDeleteResult.DeletedAndAbsent, adapter.deleteWorkspaceRecords(data, removalBudget()))
        assertEquals(RecordDeleteResult.DeletedAndAbsent, adapter.deleteWorkspaceRecords(data, removalBudget()))
        val plainPayload = MacOsSyncCompanionProtocol.cloudPayload(ByteArray(ACCOUNT_BINDING_BYTES) { 7 })
        assertTrue(checkNotNull(transport.lastSentPayload).contentEquals(plainPayload))
    }

    @Test
    fun `given changed binding when deleting then the stored cursor is dropped`() = runTest {
        val transport = FakeTransport(
            message(SyncCompanionOutcome.Incomplete, byteArrayOf(4, 5)),
            outcome(SyncCompanionOutcome.Retryable),
            outcome(SyncCompanionOutcome.DeletedAndAbsent),
        )
        val adapter = newAdapter(transport)

        assertEquals(RecordDeleteResult.Retryable, adapter.deleteWorkspaceRecords(binding(), removalBudget()))
        assertEquals(RecordDeleteResult.DeletedAndAbsent, adapter.deleteWorkspaceRecords(otherBinding(), removalBudget()))
        val plainPayload = MacOsSyncCompanionProtocol.cloudPayload(ByteArray(ACCOUNT_BINDING_BYTES) { 8 })
        assertTrue(checkNotNull(transport.lastSentPayload).contentEquals(plainPayload))
    }

    @Test
    fun `given swept outcome when sweeping then swept is returned`() = runTest {
        val adapter = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.Swept)))

        assertEquals(BundleSweepResult.Swept, adapter.sweepBundlesIfAnchorMissing(binding(), removalBudget()))
    }

    @Test
    fun `given anchor present outcome when sweeping then anchor present is returned`() = runTest {
        val adapter = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.AnchorPresent)))

        assertEquals(BundleSweepResult.AnchorPresent, adapter.sweepBundlesIfAnchorMissing(binding(), removalBudget()))
    }

    @Test
    fun `given unknown exchange when sweeping then retryable is returned`() = runTest {
        val transport = FakeTransport(CompanionExchange.Unknown)
        val adapter = newAdapter(transport)

        assertEquals(BundleSweepResult.Retryable, adapter.sweepBundlesIfAnchorMissing(binding(), removalBudget()))
        assertEquals(RemovalBudget.NO_PROGRESS_LIMIT, transport.exchangeCount)
    }

    @Test
    fun `given incomplete then swept when sweeping then the resume token is sent`() = runTest {
        val token = byteArrayOf(8, 9)
        val transport = FakeTransport(
            message(SyncCompanionOutcome.Incomplete, token),
            outcome(SyncCompanionOutcome.Swept),
        )
        val adapter = newAdapter(transport)

        assertEquals(BundleSweepResult.Swept, adapter.sweepBundlesIfAnchorMissing(binding(), removalBudget()))

        val expected = MacOsSyncCompanionProtocol.cursorPayload(ByteArray(ACCOUNT_BINDING_BYTES) { 7 }, token)
        assertTrue(checkNotNull(transport.lastSentPayload).contentEquals(expected))
    }

    @Test
    fun `given save bundle when exchanged then the save operation is sent`() = runTest {
        val transport = FakeTransport(outcome(SyncCompanionOutcome.Created))
        val adapter = newAdapter(transport)

        adapter.saveBundle(binding(), identifier(), byteArrayOf(1))

        assertEquals(SyncCompanionOperation.SaveBundle, transport.lastOperation)
        assertEquals(MacOsSyncCompanionProtocol.CLOUDKIT_CAPABILITY, transport.lastCapabilities)
    }

    @Test
    fun `given save bundle when finished then payload copies are cleared`() = runTest {
        val transport = FakeTransport(outcome(SyncCompanionOutcome.Created))
        val adapter = newAdapter(transport)

        adapter.saveBundle(binding(), identifier(), byteArrayOf(1, 2, 3))

        val sent = checkNotNull(transport.lastPayload)
        assertTrue(sent.all { byte -> byte == 0.toByte() })
    }

    @Test
    fun `given carriers when stringified then secrets stay redacted`() {
        assertEquals("MailboxBundle(redacted)", MailboxBundle.fromParts(identifier(), byteArrayOf(1)).toString())
        assertEquals("MailboxCursor(redacted)", MailboxCursor.fromBytes(byteArrayOf(1)).toString())
        assertEquals(
            "ChangePage(redacted)",
            ChangePage(
                bundle = MailboxBundle.fromParts(identifier(), byteArrayOf(1)),
                moreChanges = false,
                nextCursor = checkNotNull(MailboxCursor.fromBytes(byteArrayOf(1))),
            ).toString(),
        )
    }

    @Test
    fun `given oversized cursor when created then no cursor is returned`() {
        assertNull(MailboxCursor.fromBytes(ByteArray(MacOsSyncCompanionProtocol.CURSOR_BYTES + 1)))
    }

    @Test
    fun `given empty bundle when created then no bundle is returned`() {
        assertNull(MailboxBundle.fromParts(identifier(), ByteArray(0)))
    }

    @Test
    fun `given a lookup when the companion finds a listed record then its name and payload are returned`() = runTest {
        val transport = FakeTransport(message(SyncCompanionOutcome.Found, identifier() + byteArrayOf(6, 7)))
        val names = listOf(ByteArray(MacOsSyncCompanionProtocol.BUNDLE_IDENTIFIER_BYTES) { 3 }, identifier())

        val result = assertIs<RecordLookupResult.Found>(newAdapter(transport).fetchFirstRecord(binding(), names))

        assertEquals(SyncCompanionOperation.FetchFirstRecord, transport.lastOperation)
        assertTrue(transport.lastSentPayload.contentEquals(binding().copyBytes() + names[0] + names[1]))
        assertTrue(result.copyIdentifier().contentEquals(identifier()))
        assertTrue(result.copyPayload().contentEquals(byteArrayOf(6, 7)))
    }

    @Test
    fun `given a lookup answer naming a record not asked for or no payload then it is not trusted`() = runTest {
        val names = listOf(ByteArray(MacOsSyncCompanionProtocol.BUNDLE_IDENTIFIER_BYTES) { 3 })
        for (payload in listOf(identifier() + byteArrayOf(6), names[0])) {
            val adapter = newAdapter(FakeTransport(message(SyncCompanionOutcome.Found, payload)))
            assertEquals(RecordLookupResult.UnknownOutcome, adapter.fetchFirstRecord(binding(), names))
        }
    }

    @Test
    fun `given a lookup when nothing is found or the companion fails then the outcome maps`() = runTest {
        val names = listOf(identifier())
        assertEquals(RecordLookupResult.NotFound, newAdapter(FakeTransport(outcome(SyncCompanionOutcome.Missing))).fetchFirstRecord(binding(), names))
        val retryable = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.Retryable))).fetchFirstRecord(binding(), names)
        assertEquals(RecordLookupResult.Retryable, retryable)
        val accountChanged = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.AccountChanged))).fetchFirstRecord(binding(), names)
        assertEquals(RecordLookupResult.AccountChanged, accountChanged)
        val integrityFailure = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.IntegrityFailure))).fetchFirstRecord(binding(), names)
        assertEquals(RecordLookupResult.UnknownOutcome, integrityFailure)
    }

    @Test
    fun `given lost checkpoint chunks when deleted then the companion gets the checkpoint and names and its outcome maps`() = runTest {
        val checkpoint = ByteArray(MacOsSyncCompanionProtocol.BUNDLE_IDENTIFIER_BYTES) { 5 }
        val names = listOf(identifier(), ByteArray(MacOsSyncCompanionProtocol.BUNDLE_IDENTIFIER_BYTES) { 3 })
        val transport = FakeTransport(outcome(SyncCompanionOutcome.DeletedAndAbsent))

        val deleted = newAdapter(transport).deleteCheckpointChunks(binding(), checkpoint, names)

        assertEquals(ChunkDeleteResult.DELETED, deleted)
        assertEquals(SyncCompanionOperation.DeleteCheckpointChunks, transport.lastOperation)
        assertTrue(transport.lastSentPayload.contentEquals(binding().copyBytes() + checkpoint + names[0] + names[1]))
        val refused = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.IntegrityFailure))).deleteCheckpointChunks(binding(), checkpoint, names)
        assertEquals(ChunkDeleteResult.REFUSED, refused)
        val failed = newAdapter(FakeTransport(outcome(SyncCompanionOutcome.Retryable))).deleteCheckpointChunks(binding(), checkpoint, names)
        assertEquals(ChunkDeleteResult.FAILED, failed)
        val tooMany = List(10) { identifier() }
        assertEquals(ChunkDeleteResult.REFUSED, newAdapter(FakeTransport()).deleteCheckpointChunks(binding(), checkpoint, tooMany))
    }

    private fun outcome(outcome: SyncCompanionOutcome): CompanionExchange {
        return message(outcome, ByteArray(0))
    }

    private fun message(
        outcome: SyncCompanionOutcome,
        payload: ByteArray,
    ): CompanionExchange {
        return CompanionExchange.Message(
            SyncCompanionMessage(
                operation = SyncCompanionOperation.FetchChanges,
                requestIdentifier = ByteArray(MacOsSyncCompanionProtocol.IDENTIFIER_BYTES) { 9 },
                deadlineMilliseconds = 5_000,
                capabilities = MacOsSyncCompanionProtocol.CLOUDKIT_CAPABILITY,
                outcome = outcome,
                payload = payload,
            ),
        )
    }

    private fun binding(): AccountBinding {
        return checkNotNull(AccountBinding.fromBytes(ByteArray(ACCOUNT_BINDING_BYTES) { 7 }))
    }

    private fun otherBinding(): AccountBinding {
        return checkNotNull(AccountBinding.fromBytes(ByteArray(ACCOUNT_BINDING_BYTES) { 8 }))
    }

    private fun identifier(): ByteArray {
        return ByteArray(MacOsSyncCompanionProtocol.BUNDLE_IDENTIFIER_BYTES) { 9 }
    }

    private fun cursor(): MailboxCursor {
        return checkNotNull(MailboxCursor.fromBytes(ByteArray(0)))
    }

    private fun countedPageBytes(
        entries: List<Pair<ByteArray, ByteArray>>,
        count: Int,
    ): ByteArray {
        val buffer = ByteBuffer.allocate(16_384).order(ByteOrder.BIG_ENDIAN)
        buffer.put(0)
        buffer.putInt(1)
        buffer.put(7)
        buffer.put(count.toByte())
        entries.forEach { (identifier, bundle) ->
            buffer.put(identifier)
            buffer.putInt(bundle.size)
            buffer.put(bundle)
        }
        return buffer.array().copyOf(buffer.position())
    }

    private fun pageBytes(
        more: Boolean,
        cursor: ByteArray,
        identifier: ByteArray?,
        bundle: ByteArray?,
    ): ByteArray {
        val buffer = ByteBuffer.allocate(1024).order(ByteOrder.BIG_ENDIAN)
        buffer.put(if (more) 1 else 0)
        buffer.putInt(cursor.size)
        buffer.put(cursor)
        if (identifier == null || bundle == null) {
            buffer.put(0)
        } else {
            buffer.put(1)
            buffer.put(identifier)
            buffer.putInt(bundle.size)
            buffer.put(bundle)
        }
        return buffer.array().copyOf(buffer.position())
    }

    private class FakeTransport(
        private vararg val exchanges: CompanionExchange,
        private val onTransact: (Int) -> Unit = {},
    ) : SyncCompanionTransport {
        var lastPayload: ByteArray? = null
        var lastSentPayload: ByteArray? = null
        val sentPayloads = mutableListOf<ByteArray>()
        var lastOperation: SyncCompanionOperation? = null
        var lastCapabilities: Long? = null
        var exchangeCount: Int = 0
            private set

        override suspend fun transact(message: SyncCompanionMessage): CompanionExchange {
            lastPayload = message.payload
            lastSentPayload = message.payload.copyOf()
            sentPayloads.add(message.payload.copyOf())
            lastOperation = message.operation
            lastCapabilities = message.capabilities
            val index = minOf(exchangeCount, exchanges.size - 1)
            exchangeCount += 1
            onTransact(exchangeCount)
            return exchanges[index]
        }

        override fun newRequestIdentifier(): ByteArray {
            return ByteArray(MacOsSyncCompanionProtocol.IDENTIFIER_BYTES) { 9 }
        }
    }

    private fun removalBudget(): RemovalBudget = RemovalBudget.WhileProgressing()

    private fun newAdapter(
        transport: SyncCompanionTransport,
        resume: RemovalResumeStore = MemoryRemovalResumeStore(),
    ): MacOsMailboxAdapter = MacOsMailboxAdapter(transport, resume)
}
