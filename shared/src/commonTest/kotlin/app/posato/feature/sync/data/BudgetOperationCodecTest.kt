package app.posato.feature.sync.data

import app.posato.feature.sync.domain.BundleId
import app.posato.feature.sync.domain.PauseSetId
import app.posato.feature.sync.domain.SyncFormatLimits
import app.posato.feature.sync.domain.SyncOperationPayload
import app.posato.feature.sync.testIdentifier
import app.posato.feature.sync.testOperation
import app.posato.feature.targets.domain.DailyLimit
import app.posato.feature.targets.domain.ExactDomain
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Golden vectors for kinds 23 `set-domain-budget`, 24 `budget-window-open`, and 25 `budget-window-close`, written by
 * hand from the ADR 0006 TARGETS-015 amendment.
 */
class BudgetOperationCodecTest {
    private val workSet = checkNotNull(PauseSetId.of(testIdentifier(80)))
    private val domain = checkNotNull(ExactDomain.restore("news.example"))
    private val domainBytes = u16(12) + "news.example".encodeToByteArray()

    private fun budgetBytes(
        set: ByteArray,
        minutes: Int,
    ): ByteArray {
        return byteArrayOf(23) + set + domainBytes + byteArrayOf(minutes.toByte())
    }

    private fun openBytes(
        start: Long = START,
        date: Int = START_DAY,
        length: Int = 5,
        applied: Int = 30,
    ): ByteArray {
        return byteArrayOf(24) + domainBytes + u64(start) + i32(date) + byteArrayOf(length.toByte(), applied.toByte())
    }

    private fun headerAt(
        id: Int,
        physical: Long = CLOCK,
    ): ByteArray {
        return "PSO1".encodeToByteArray() + u16(1) + identifier(id) + identifier(1) + identifier(2) + identifier(3) + identifier(10) +
            ByteArray(SyncFormatLimits.PUBLIC_KEY_BYTES) { 7 } + u64(2) + u64(physical) + u16(0)
    }

    @Test
    fun `given every limit and none when a budget is encoded then the plaintext is the hand-written vector and decodes back`() {
        val vectors = DailyLimit.ALL.map { limit ->
            SyncOperationPayload.SetDomainBudget(workSet, domain, limit) to budgetBytes(identifier(80), limit.minutes)
        } + listOf(
            SyncOperationPayload.SetDomainBudget(workSet, domain, null) to budgetBytes(identifier(80), 0),
            SyncOperationPayload.SetDomainBudget(PauseSetId.FIRST, domain, null) to budgetBytes(ByteArray(SyncFormatLimits.IDENTIFIER_BYTES), 0),
        )

        vectors.forEachIndexed { index, (payload, payloadBytes) ->
            val operation = testOperation(80 + index, 2, payload)
            val expected = header(80 + index, 2) + payloadBytes

            assertContentEquals(expected, SyncOperationCodec.encode(operation), "vector $index")
            assertEquals(operation, SyncOperationCodec.decode(expected), "vector $index")
            assertEquals(payload, SyncOperationCodec.decodePayload(payloadBytes), "payload $index")
        }
    }

    @Test
    fun `given minutes outside the fixed choices or a malformed budget when decoded then the operation is refused`() {
        listOf(1, 5, 14, 16, 90, 121, 255).forEach { minutes ->
            assertNull(SyncOperationCodec.decode(header(90, 2) + budgetBytes(identifier(80), minutes)), "$minutes")
        }
        val versionOne = identifier(80).also { bytes -> bytes[6] = 0x10 }
        val valid = budgetBytes(identifier(80), 15)

        assertNotNull(SyncOperationCodec.decode(header(91, 2) + valid))
        assertNull(SyncOperationCodec.decode(header(91, 2) + budgetBytes(versionOne, 15)))
        assertNull(SyncOperationCodec.decode(header(91, 2) + valid + byteArrayOf(0)))
        assertNull(SyncOperationCodec.decode(header(91, 2) + valid.copyOf(valid.size - 1)))
    }

    @Test
    fun `given each length and applied limit when a window is encoded then the plaintext is the hand-written vector and decodes back`() {
        val vectors = (1..15).map { length -> length to 15 } + DailyLimit.MINUTES.map { applied -> 15 to applied }

        vectors.forEachIndexed { index, (length, applied) ->
            val payload = SyncOperationPayload.BudgetWindowOpen(domain, START, START_DAY, length, checkNotNull(DailyLimit.of(applied)))
            val operation = testOperation(100 + index, 2, payload, physical = CLOCK)
            val payloadBytes = openBytes(length = length, applied = applied)
            val expected = headerAt(100 + index) + payloadBytes

            assertEquals(19 - 3 + 12, payloadBytes.size - 1, "19 bytes after the tag for a three-letter domain")
            assertContentEquals(expected, SyncOperationCodec.encode(operation), "vector $index")
            assertEquals(operation, SyncOperationCodec.decode(expected), "vector $index")
            assertEquals(payload, SyncOperationCodec.decodePayload(payloadBytes), "payload $index")
        }
    }

    @Test
    fun `given a start at 11 00 UTC when a window is decoded then the dates from the UTC day of 12 hours before to 14 hours after are accepted`() {
        (START_DAY - 1..START_DAY + 1).forEach { date ->
            assertNotNull(SyncOperationCodec.decode(headerAt(110) + openBytes(date = date)), "date $date")
        }
        listOf(START_DAY - 2, START_DAY + 2, 0, Int.MIN_VALUE, Int.MAX_VALUE).forEach { date ->
            assertNull(SyncOperationCodec.decode(headerAt(111) + openBytes(date = date)), "date $date")
        }
    }

    @Test
    fun `given a refused length applied limit or start when a window is decoded then the operation is refused`() {
        listOf(0, 16, 30, 255).forEach { length ->
            assertNull(SyncOperationCodec.decode(headerAt(120) + openBytes(length = length)), "length $length")
        }
        listOf(0, 5, 10, 14, 16, 90, 121, 255).forEach { applied ->
            assertNull(SyncOperationCodec.decode(headerAt(121) + openBytes(applied = applied)), "applied $applied")
        }
        assertNull(SyncOperationCodec.decode(headerAt(122) + openBytes(start = CLOCK + 1)), "a start after the operation's clock")
        assertNotNull(SyncOperationCodec.decode(headerAt(122) + openBytes(start = CLOCK)), "a start at the operation's clock")
        assertNull(SyncOperationCodec.decode(headerAt(123) + openBytes(start = -1, date = -1)), "a negative start")
        val beyond = SyncFormatLimits.MAX_PHYSICAL_MILLIS + 1
        assertNull(SyncOperationCodec.decode(headerAt(124, SyncFormatLimits.MAX_PHYSICAL_MILLIS) + openBytes(start = beyond, date = 47_482)))
        val valid = openBytes()
        assertNull(SyncOperationCodec.decode(headerAt(125) + valid + byteArrayOf(0)), "trailing bytes")
        assertNull(SyncOperationCodec.decode(headerAt(125) + valid.copyOf(valid.size - 1)), "a missing byte")
    }

    @Test
    fun `given a window whose start is after its clock when encoded then nothing is written`() {
        val payload = SyncOperationPayload.BudgetWindowOpen(domain, CLOCK + 1, START_DAY, 5, checkNotNull(DailyLimit.of(30)))

        assertNull(SyncOperationCodec.encode(testOperation(130, 2, payload, physical = CLOCK)))
    }

    @Test
    fun `given a close when encoded then it is the tag and the window's operation identifier and refuses anything else`() {
        val payload = SyncOperationPayload.BudgetWindowClose(BundleId(testIdentifier(77)))
        val expected = header(140, 2) + byteArrayOf(25) + identifier(77)
        val versionOne = identifier(77).also { bytes -> bytes[6] = 0x10 }

        assertContentEquals(expected, SyncOperationCodec.encode(testOperation(140, 2, payload)))
        assertEquals(testOperation(140, 2, payload), SyncOperationCodec.decode(expected))
        assertNull(SyncOperationCodec.decode(header(140, 2) + byteArrayOf(25) + versionOne))
        assertNull(SyncOperationCodec.decode(expected + byteArrayOf(0)))
        assertNull(SyncOperationCodec.decode(header(140, 2) + byteArrayOf(25) + identifier(77).copyOf(15)))
    }

    @Test
    fun `given kinds 26 to 127 when decoded then they are still rejected`() {
        listOf(26, 27, 99, 127).forEach { kind ->
            assertNull(SyncOperationCodec.decode(header(150, 2) + byteArrayOf(kind.toByte()) + identifier(77)), "kind $kind")
        }
    }

    private companion object {
        const val START_DAY: Int = 20_833
        const val START: Long = START_DAY * 86_400_000L + 11 * 3_600_000L
        const val CLOCK: Long = START + 1_000L

        fun i32(value: Int): ByteArray {
            return ByteArray(4) { index -> (value ushr ((3 - index) * 8)).toByte() }
        }
    }
}
