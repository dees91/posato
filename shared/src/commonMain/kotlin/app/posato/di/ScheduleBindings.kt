package app.posato.di

import app.posato.core.database.PosatoDatabase
import app.posato.feature.schedules.ScheduleDependencies
import app.posato.feature.schedules.data.ScheduleSyncStore
import app.posato.feature.schedules.data.SqlScheduleHistoryStore
import app.posato.feature.schedules.data.SqlScheduleStore
import app.posato.feature.schedules.data.SyncScheduleStore
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.sync.bootstrap.AppleSync
import app.posato.feature.sync.bootstrap.dailyBudgets
import app.posato.feature.sync.bootstrap.scheduleLink
import app.posato.feature.targets.data.BudgetCloseRegistrar
import app.posato.feature.targets.data.DailyBudgets
import app.posato.feature.targets.data.LocalTargetPolicyStore
import app.posato.feature.targets.data.SqlBudgetWindowStore
import app.posato.feature.transfer.data.TransferStorage
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Named
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineDispatcher

/**
 * Schedule and daily-limit bindings shared by every platform graph; each platform graph adds its own [ScheduleZone].
 */
internal interface ScheduleBindings {
    @Provides
    @SingleIn(AppScope::class)
    fun provideScheduleSyncStore(
        database: PosatoDatabase,
        @Named("database") databaseDispatcher: CoroutineDispatcher,
        clock: SessionClock,
    ): ScheduleSyncStore {
        return SqlScheduleStore(database, databaseDispatcher, clock)
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideScheduleDependencies(
        sync: AppleSync,
        schedules: ScheduleSyncStore,
        zone: ScheduleZone,
        database: PosatoDatabase,
        @Named("database") databaseDispatcher: CoroutineDispatcher,
    ): ScheduleDependencies {
        val history = SqlScheduleHistoryStore(database, databaseDispatcher)
        return ScheduleDependencies(SyncScheduleStore(schedules, sync.scheduleLink()), zone, history)
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideTransferStorage(
        database: PosatoDatabase,
        @Named("database") databaseDispatcher: CoroutineDispatcher,
        policy: LocalTargetPolicyStore,
        schedules: ScheduleDependencies,
        sync: AppleSync,
        clock: SessionClock,
    ): TransferStorage {
        return TransferStorage(database, databaseDispatcher, policy, schedules.store, sync.scheduleLink(), clock)
    }

    /** The daily-limit actions (TARGETS-015): a window asked for waits to be authored in the linked workspace. */
    @Provides
    @SingleIn(AppScope::class)
    fun provideDailyBudgets(
        sync: AppleSync,
        policies: LocalTargetPolicyStore,
        windows: SqlBudgetWindowStore,
        zone: ScheduleZone,
        clock: SessionClock,
        closes: BudgetCloseRegistrar,
    ): DailyBudgets {
        return sync.dailyBudgets(policies, windows, zone, clock, closes)
    }
}
