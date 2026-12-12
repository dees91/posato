package app.posato.feature.sync.data

import app.posato.feature.sync.domain.BudgetWireRules
import app.posato.feature.sync.domain.BundleId
import app.posato.feature.sync.domain.SyncOperationPayload
import app.posato.feature.targets.domain.DailyLimit

internal const val SET_DOMAIN_BUDGET_TAG = 23
internal const val BUDGET_WINDOW_OPEN_TAG = 24
internal const val BUDGET_WINDOW_CLOSE_TAG = 25

private const val NO_LIMIT = 0
private const val U32_MASK = 0xFFFF_FFFFL

/** Kind 23: set, kind 2 domain, then minutes from the fixed choices, or 0 for none; anything else is refused. */
internal fun CanonicalReader.readSetDomainBudget(): SyncOperationPayload.SetDomainBudget? {
    val setId = readPauseSetId()
    val domain = readCanonicalDomain()
    val minutes = readByte()
    val limit = minutes?.takeIf { value -> value != NO_LIMIT }?.let(DailyLimit::of)
    val valid = setId != null && domain != null && minutes != null && (minutes == NO_LIMIT || limit != null)
    return if (valid) SyncOperationPayload.SetDomainBudget(checkNotNull(setId), checkNotNull(domain), limit) else null
}

/** Kinds 22-25 in their amendments' layouts. Returns false for a payload the rules refuse. */
internal fun CanonicalWriter.writeRuleOrBudgetPayload(payload: SyncOperationPayload): Boolean {
    return when (payload) {
        is SyncOperationPayload.SetDomainWindow -> {
            writeSetDomain(SET_DOMAIN_WINDOW_TAG, payload.setId, payload.domain.canonicalValue)
            writeByte(payload.window?.periodMinutes ?: 0)
            writeByte(payload.window?.lengthMinutes ?: 0)
            true
        }

        is SyncOperationPayload.SetDomainBudget -> {
            writeSetDomain(SET_DOMAIN_BUDGET_TAG, payload.setId, payload.domain.canonicalValue)
            writeByte(payload.limit?.minutes ?: NO_LIMIT)
            true
        }

        else -> {
            writeBudgetWindowPayload(payload)
        }
    }
}

private fun CanonicalWriter.writeBudgetWindowPayload(payload: SyncOperationPayload): Boolean {
    return when (payload) {
        is SyncOperationPayload.BudgetWindowOpen -> {
            if (!BudgetWireRules.isValid(payload)) {
                return false
            }
            writeByte(BUDGET_WINDOW_OPEN_TAG)
            writeString(payload.domain.canonicalValue)
            writeLong(payload.startEpochMillis)
            writeU32(payload.date.toLong() and U32_MASK)
            writeByte(payload.lengthMinutes)
            writeByte(payload.appliedLimit.minutes)
            true
        }

        is SyncOperationPayload.BudgetWindowClose -> {
            writeByte(BUDGET_WINDOW_CLOSE_TAG)
            writeOwnedBytes(payload.windowId.value.copyBytes())
            true
        }

        else -> {
            false
        }
    }
}

internal fun CanonicalReader.readBudgetWindowPayload(tag: Int): SyncOperationPayload? {
    return when (tag) {
        BUDGET_WINDOW_OPEN_TAG -> readBudgetWindowOpen()
        BUDGET_WINDOW_CLOSE_TAG -> readUuidIdentifier()?.let(::BundleId)?.let(SyncOperationPayload::BudgetWindowClose)
        else -> null
    }
}

private fun CanonicalReader.readBudgetWindowOpen(): SyncOperationPayload.BudgetWindowOpen? {
    val domain = readCanonicalDomain()
    val start = readLong()
    val date = readU32()?.toInt()
    val length = readByte()
    val applied = readByte()?.let(DailyLimit::of)
    val complete = domain != null && start != null && date != null && length != null && applied != null
    val payload = if (complete) {
        SyncOperationPayload.BudgetWindowOpen(
            checkNotNull(domain),
            checkNotNull(start),
            checkNotNull(date),
            checkNotNull(length),
            checkNotNull(applied),
        )
    } else {
        null
    }
    return payload?.takeIf(BudgetWireRules::isValid)
}
