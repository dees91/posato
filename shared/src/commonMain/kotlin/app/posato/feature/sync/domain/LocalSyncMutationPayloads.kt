package app.posato.feature.sync.domain

import app.posato.feature.schedules.domain.ScheduleDate
import app.posato.feature.schedules.domain.ScheduleLimits
import app.posato.feature.targets.domain.ApplicationPolicyName
import app.posato.feature.targets.domain.normalizeApplicationPolicyNameNfc

internal fun LocalSyncMutation.toPayload(): SyncOperationPayload? {
    return when (this) {
        is LocalSyncMutation.PresentDomain -> {
            SyncOperationPayload.DomainPresent(domain, setId)
        }

        is LocalSyncMutation.RemoveDomain -> {
            SyncOperationPayload.DomainAbsent(domain, setId)
        }

        is LocalSyncMutation.PutPauseSet,
        is LocalSyncMutation.RemovePauseSet,
        is LocalSyncMutation.ChoosePauseSetDefault,
        LocalSyncMutation.EnablePauseSets -> {
            toPauseSetPayload()
        }

        is LocalSyncMutation.StartSession -> {
            SyncOperationPayload.SessionStart(sessionId, startEpochMillis, mandatoryEndEpochMillis, setId)
                .takeIf { payload ->
                    val duration = payload.mandatoryEndEpochMillis - payload.startEpochMillis
                    payload.startEpochMillis in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS &&
                        payload.mandatoryEndEpochMillis in 0..SyncFormatLimits.MAX_PHYSICAL_MILLIS &&
                        duration in 1..SyncFormatLimits.MAX_SESSION_DURATION_MILLIS
                }
        }

        is LocalSyncMutation.EndSession -> {
            SyncOperationPayload.SessionEnd(sessionId)
        }

        is LocalSyncMutation.SetDomainWindow,
        is LocalSyncMutation.SetDomainBudget,
        is LocalSyncMutation.OpenBudgetWindow,
        is LocalSyncMutation.CloseBudgetWindow -> {
            toRuleOrBudgetPayload()
        }

        is LocalSyncMutation.PutSchedule -> {
            val normalized = normalizeApplicationPolicyNameNfc(name.trim())
            SyncOperationPayload.SchedulePut(scheduleId, normalized, weekdays, startMinute, endMinute, enabled, setId)
                .takeIf { payload -> scheduleId.value.isUuidV4() && ScheduleWireRules.isValid(payload) }
        }

        is LocalSyncMutation.RemoveSchedule -> {
            SyncOperationPayload.ScheduleRemove(scheduleId).takeIf { scheduleId.value.isUuidV4() }
        }

        is LocalSyncMutation.SkipOccurrence,
        is LocalSyncMutation.EndOccurrence,
        is LocalSyncMutation.BreakOccurrence,
        is LocalSyncMutation.EndOccurrenceBreak -> {
            toOccurrencePayload()
        }
    }
}

/** Kinds 22-25: a rule or a limit of one website in one set, or a window and its close. */
private fun LocalSyncMutation.toRuleOrBudgetPayload(): SyncOperationPayload? {
    return when (this) {
        is LocalSyncMutation.SetDomainWindow -> {
            SyncOperationPayload.SetDomainWindow(setId, domain, window)
        }

        is LocalSyncMutation.SetDomainBudget -> {
            SyncOperationPayload.SetDomainBudget(setId, domain, limit)
        }

        is LocalSyncMutation.OpenBudgetWindow -> {
            SyncOperationPayload.BudgetWindowOpen(domain, startEpochMillis, date, lengthMinutes, appliedLimit)
                .takeIf { payload -> windowId.isUuidV4() && BudgetWireRules.isValid(payload) }
        }

        is LocalSyncMutation.CloseBudgetWindow -> {
            SyncOperationPayload.BudgetWindowClose(windowId)
        }

        else -> {
            null
        }
    }
}

/** Kinds 10, 11, 20 and 21: one fact about one occurrence, authored only for a date the writer may name. */
private fun LocalSyncMutation.toOccurrencePayload(): SyncOperationPayload? {
    return when (this) {
        is LocalSyncMutation.SkipOccurrence -> {
            SyncOperationPayload.ScheduleSkip(occurrence).takeIf { occurrence.isAuthorable(authorLocalDate) }
        }

        is LocalSyncMutation.EndOccurrence -> {
            SyncOperationPayload.ScheduleOccurrenceEnd(occurrence).takeIf { occurrence.isAuthorable(authorLocalDate) }
        }

        is LocalSyncMutation.BreakOccurrence -> {
            SyncOperationPayload.ScheduleBreak(occurrence, startEpochMillis, minutes)
                .takeIf { payload -> occurrence.isAuthorable(authorLocalDate) && ScheduleWireRules.isValid(payload) }
        }

        is LocalSyncMutation.EndOccurrenceBreak -> {
            SyncOperationPayload.ScheduleBreakEnd(occurrence).takeIf { occurrence.isAuthorable(authorLocalDate) }
        }

        else -> {
            null
        }
    }
}

private fun LocalSyncMutation.toPauseSetPayload(): SyncOperationPayload? {
    return when (this) {
        is LocalSyncMutation.PutPauseSet -> {
            SyncOperationPayload.PauseSetPut(setId, normalizeApplicationPolicyNameNfc(name.trim()))
                .takeIf { payload -> ScheduleWireRules.isValidName(payload.name) }
        }

        is LocalSyncMutation.RemovePauseSet -> {
            SyncOperationPayload.PauseSetRemove(setId)
        }

        is LocalSyncMutation.ChoosePauseSetDefault -> {
            SyncOperationPayload.PauseSetDefault(setId)
        }

        LocalSyncMutation.EnablePauseSets -> {
            SyncOperationPayload.PauseSetsEnabled
        }

        else -> {
            null
        }
    }
}

/** A writer never authors a fact for a date that is not real or is more than 400 days after its own local date. */
private fun ScheduleOccurrenceRef.isAuthorable(authorLocalDate: ScheduleDate): Boolean {
    return scheduleId.value.isUuidV4() &&
        ScheduleWireRules.isValidDate(date) &&
        date.epochDay - authorLocalDate.epochDay <= ScheduleLimits.MAX_FACT_DAYS_AHEAD
}
