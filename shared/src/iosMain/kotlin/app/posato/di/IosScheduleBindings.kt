package app.posato.di

import app.posato.feature.enforcement.PauseLimits
import app.posato.feature.notifications.SessionNotificationPlatform
import app.posato.feature.schedules.IosScheduleBridge
import app.posato.feature.schedules.IosScheduleClaims
import app.posato.feature.schedules.IosScheduleMonitorPublisher
import app.posato.feature.schedules.IosScheduleStartGate
import app.posato.feature.schedules.IosScheduleZone
import app.posato.feature.schedules.ScheduleDependencies
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.schedules.host.ScheduleHost
import app.posato.feature.schedules.host.ScheduleHostPorts
import app.posato.feature.schedules.host.ScheduledPauses
import app.posato.feature.session.domain.LocalSessionStatus
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.session.ui.SessionTransitionOwner
import app.posato.feature.session.ui.loadSessionTargets
import app.posato.feature.sync.data.IosCryptoProvider
import app.posato.feature.sync.data.IosSyncCryptoProvider
import app.posato.feature.targets.data.BudgetCloseRegistrar
import app.posato.feature.targets.data.LocalApplicationMappings
import app.posato.feature.targets.data.LocalTargetPolicyStore
import app.posato.feature.targets.data.SqlBudgetWindowStore
import app.posato.feature.targets.data.admitted
import app.posato.feature.transfer.IosPauseSetFilePicker
import app.posato.feature.transfer.IosPauseSetFiles
import app.posato.feature.transfer.data.TransferPlatform
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map

/** The schedule bindings with this platform's source of the current time zone. */
internal interface IosScheduleBindings : ScheduleBindings {
    @Provides
    @SingleIn(AppScope::class)
    fun provideScheduleZone(): ScheduleZone {
        return IosScheduleZone()
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideScheduleHost(
        schedules: ScheduleDependencies,
        clock: SessionClock,
        bridge: IosScheduleBridge,
        policyStore: LocalTargetPolicyStore,
        applicationMappings: LocalApplicationMappings,
        notifications: SessionNotificationPlatform,
        sessions: SessionTransitionOwner,
        budgetWindowStore: SqlBudgetWindowStore,
    ): ScheduleHost {
        val manualEnd = { (sessions.status.value as? LocalSessionStatus.Active)?.record?.endEpochMillis }
        val publisher = IosScheduleMonitorPublisher(bridge.monitor, schedules.zone, notifications, manualEnd)
        val ports = ScheduleHostPorts(
            claims = IosScheduleClaims(bridge.enforcement, bridge.monitor),
            gate = IosScheduleStartGate(bridge.enforcement),
            // Screen Time authorization is the consent here, and the Schedules screen asks for it.
            hadConsent = { false },
            targets = { setId -> loadSessionTargets(policyStore, applicationMappings, setId) },
            limits = PauseLimits.IPHONE,
            // The monitor's composer, in the app and in the extension, records what each occurrence holds in the
            // App Group, so an empty request still goes to it and never releases what an occurrence holds.
            claimsCompose = true,
            maintenanceClosed = { false },
            // The monitor extension announces starts, including while the app is closed; the Swift publisher
            // announces a running start it has not recorded, such as one an edit began.
            announcesStarts = false,
            announcedElsewhere = { publisher.startedOccurrences() },
            publish = publisher::publish,
            armBreak = publisher::armBreak,
            coveredBreaks = publisher::coveredBreaks,
            advanceHistory = { now -> schedules.history.advance(now, schedules.zone) },
            budgetWindows = { budgetWindowStore.read().admitted() },
            // A window opened or closed here or on another device reaches the monitor's table at once.
            targetChanges = budgetWindowStore.revision.drop(1).map {},
        )
        return ScheduleHost(schedules.store, schedules.zone, clock, ports)
    }

    /** The monitor registers a budget window's close before the window is stored (close before open). */
    @Provides
    fun provideBudgetCloseRegistrar(bridge: IosScheduleBridge): BudgetCloseRegistrar {
        return BudgetCloseRegistrar { close -> bridge.monitor.registerWindowClose(close) }
    }

    @Provides
    fun provideScheduledPauses(host: ScheduleHost): ScheduledPauses {
        return host
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideTransferPlatform(
        pauseSetFilePicker: IosPauseSetFilePicker,
        cryptoProvider: IosCryptoProvider,
    ): TransferPlatform {
        return TransferPlatform(IosPauseSetFiles(pauseSetFilePicker), IosSyncCryptoProvider(cryptoProvider))
    }
}
