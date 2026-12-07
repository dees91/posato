package app.posato.feature.sync.data

import app.posato.feature.sync.domain.AuditedProjection
import app.posato.feature.sync.domain.SyncAuditEntry
import app.posato.feature.sync.domain.SyncAuditOutcome
import app.posato.feature.sync.domain.SyncOperation
import app.posato.feature.sync.domain.SyncReducer
import app.posato.feature.sync.domain.SyncIdentifier
import app.posato.feature.sync.domain.SyncProjection

/** The outcome of each operation in the full ordered reduction of [operations]. */
internal fun auditOf(operations: Collection<SyncOperation>): List<SyncAuditEntry> {
    return SyncReducer.reduceWithAudit(operations).audit
}

/** The canonical digest of the full reduction of [operations], its audit included. */
internal fun reducedDigest(
    operations: Collection<SyncOperation>,
    cryptoProvider: SyncCryptoProvider,
): ImmutableBytes? {
    return SyncReducer.reduceWithAudit(operations).canonicalDigest(cryptoProvider)
}

private fun AuditedProjection.canonicalDigest(cryptoProvider: SyncCryptoProvider): ImmutableBytes? {
    val writer = CanonicalWriter()
    val audit = audit
    return with(projection) { writeProjection(writer, audit, cryptoProvider) }
}

private fun SyncProjection.writeProjection(
    writer: CanonicalWriter,
    audit: List<SyncAuditEntry>,
    cryptoProvider: SyncCryptoProvider,
): ImmutableBytes? {
    return try {
        writer.writeOwnedBytes("PSP1".encodeToByteArray())
        if (applicationPolicyName == null) {
            writer.writeByte(0)
        } else {
            writer.writeByte(1)
            writer.writeCanonicalString(applicationPolicyName.canonicalValue)
        }
        writer.writeSessionStarts(this)
        writer.writeU32(conflictedSessionIds.size.toLong())
        conflictedSessionIds.sortedBy { sessionId -> sessionId.value }.forEach { sessionId ->
            writer.writeOwnedBytes(sessionId.value.copyBytes())
        }
        writer.writeU32((schedules + refusedSchedules).size.toLong())
        (schedules.map { it to 1 } + refusedSchedules.map { it to 0 }).sortedBy { (schedule) ->
            schedule.scheduleId.value
        }.forEach { (schedule, live) ->
            writer.writeByte(live)
            writer.writeOwnedBytes(schedule.scheduleId.value.copyBytes())
            writer.writeCanonicalString(schedule.name)
            writer.writeByte(schedule.weekdays)
            writer.writeU16(schedule.startMinute)
            writer.writeU16(schedule.endMinute)
            writer.writeByte(if (schedule.enabled) 1 else 0)
            writer.writeOwnedBytes(schedule.setId.value.copyBytes())
        }
        writer.writeU32(removedScheduleIds.size.toLong())
        removedScheduleIds.sortedBy { id -> id.value }.forEach { id -> writer.writeOwnedBytes(id.value.copyBytes()) }
        listOf(scheduleSkips, scheduleEnds).forEach { facts ->
            writer.writeU32(facts.size.toLong())
            facts.sortedWith(compareBy({ it.scheduleId.value }, { it.date })).forEach { fact ->
                writer.writeOwnedBytes(fact.scheduleId.value.copyBytes())
                writer.writeU16(fact.date.year)
                writer.writeByte(fact.date.month)
                writer.writeByte(fact.date.day)
            }
        }
        writer.writePauseSets(this)
        writer.writeU32(audit.size.toLong())
        audit.forEach { entry ->
            writer.writeOwnedBytes(entry.operationId.value.copyBytes())
            writer.writeByte(entry.outcome.formatTag())
        }
        writer.consumeBytes().useAndClear { preimage ->
            cryptoProvider.sha256(preimage)?.let(::ImmutableBytes)
        }
    } finally {
        writer.clear()
    }
}

private fun CanonicalWriter.writeSessionStarts(projection: SyncProjection) {
    writeU32(projection.eligibleSessionStarts.size.toLong())
    projection.eligibleSessionStarts.forEach { start ->
        writeOwnedBytes(start.operationId.value.copyBytes())
        writeOwnedBytes(start.sessionId.value.copyBytes())
        writeLong(start.startEpochMillis)
        writeLong(start.mandatoryEndEpochMillis)
        writeByte(if (start.isEnded) 1 else 0)
        writeOwnedBytes(start.setId.value.copyBytes())
    }
}

private fun CanonicalWriter.writePauseSets(projection: SyncProjection) {
    writeU32(projection.pauseSets.size.toLong())
    projection.pauseSets.forEach { set ->
        writeOwnedBytes(set.setId.value.copyBytes())
        writeByte(if (set.name == null) 0 else 1)
        set.name?.let(::writeCanonicalString)
        writeU32(set.domains.size.toLong())
        set.domains.forEach { domain -> writeCanonicalString(domain.canonicalValue) }
    }
    listOf(projection.removedPauseSetIds, projection.refusedPauseSetIds).forEach { ids ->
        writeU32(ids.size.toLong())
        ids.sortedBy { id -> id.value }.forEach { id -> writeOwnedBytes(id.value.copyBytes()) }
    }
    writeByte(if (projection.defaultPauseSetId == null) 0 else 1)
    writeOwnedBytes((projection.defaultPauseSetId?.value ?: SyncIdentifier.zero()).copyBytes())
    writeByte(if (projection.defaultChosen) 1 else 0)
    writeByte(if (projection.pauseSetsEnabled) 1 else 0)
}

private fun CanonicalWriter.writeCanonicalString(value: String) {
    value.encodeToByteArray(throwOnInvalidSequence = true).useAndClear { bytes ->
        writeU16(bytes.size)
        writeBytes(bytes)
    }
}

private fun SyncAuditOutcome.formatTag(): Int {
    return when (this) {
        SyncAuditOutcome.AUTHOR_REGISTERED -> AUTHOR_REGISTERED_TAG
        SyncAuditOutcome.APPLIED -> APPLIED_TAG
        SyncAuditOutcome.NO_OP -> NO_OP_TAG
        SyncAuditOutcome.DOMAIN_CAPACITY -> DOMAIN_CAPACITY_TAG
        SyncAuditOutcome.SEQUENCE_GAP -> SEQUENCE_GAP_TAG
        SyncAuditOutcome.SESSION_CONFLICT -> SESSION_CONFLICT_TAG
        SyncAuditOutcome.SCHEDULE_CAPACITY -> SCHEDULE_CAPACITY_TAG
        SyncAuditOutcome.SET_CAPACITY -> SET_CAPACITY_TAG
    }
}

private const val AUTHOR_REGISTERED_TAG = 1
private const val APPLIED_TAG = 2
private const val NO_OP_TAG = 3
private const val DOMAIN_CAPACITY_TAG = 4
private const val SEQUENCE_GAP_TAG = 5
private const val SESSION_CONFLICT_TAG = 6
private const val SCHEDULE_CAPACITY_TAG = 7
private const val SET_CAPACITY_TAG = 8
