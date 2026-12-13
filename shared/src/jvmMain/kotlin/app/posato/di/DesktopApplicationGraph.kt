package app.posato.di

import app.posato.core.database.PosatoDatabase
import app.posato.core.database.createDesktopDatabaseDriver
import app.posato.core.database.defaultDesktopPolicyDatabasePath
import app.posato.feature.enforcement.EnforcementPort
import app.posato.feature.notifications.SessionNotificationPlatform
import app.posato.feature.notifications.UnavailableSessionNotifications
import app.posato.feature.onboarding.ApplicationAccessPort
import app.posato.feature.onboarding.MacHelperPort
import app.posato.feature.onboarding.OnboardingDependencies
import app.posato.feature.onboarding.OnboardingPermissionPlatform
import app.posato.feature.onboarding.UnavailableApplicationAccess
import app.posato.feature.onboarding.data.SqlLocalSetupStore
import app.posato.feature.presence.DesktopPresence
import app.posato.feature.schedules.data.ScheduleSyncStore
import app.posato.feature.schedules.domain.ScheduleZone
import app.posato.feature.schedules.host.MacScheduleStartGate
import app.posato.feature.schedules.host.ScheduleStartGate
import app.posato.feature.schedules.host.StartGate
import app.posato.feature.session.JvmSessionTimeFormat
import app.posato.feature.session.data.KeptApplicationRequirements
import app.posato.feature.session.data.LocalSessionSyncStore
import app.posato.feature.session.data.SqlLocalSessionStore
import app.posato.feature.session.domain.RandomSessionIdGenerator
import app.posato.feature.session.domain.SessionClock
import app.posato.feature.session.domain.SessionIdGenerator
import app.posato.feature.session.domain.SessionTimeFormat
import app.posato.feature.session.ui.SessionComposition
import app.posato.feature.session.ui.SessionTransitionOwner
import app.posato.feature.session.ui.loadSessionTargets
import app.posato.feature.sync.bootstrap.AppleBootstrap
import app.posato.feature.sync.bootstrap.AppleSync
import app.posato.feature.sync.bootstrap.BootstrapCoordinator
import app.posato.feature.sync.bootstrap.BudgetWindowSync
import app.posato.feature.sync.bootstrap.ScheduleSync
import app.posato.feature.sync.bootstrap.SqlBootstrapStore
import app.posato.feature.sync.bootstrap.SqlCheckpointWritingStore
import app.posato.feature.sync.bootstrap.SqlLastSyncStore
import app.posato.feature.sync.bootstrap.checkpointDeviceMarker
import app.posato.feature.sync.bootstrap.desktopCheckpointWritingAllowed
import app.posato.feature.sync.bootstrap.desktopCompactionPolicy
import app.posato.feature.sync.bootstrap.macPlatformUuid
import app.posato.feature.sync.data.JdkSyncCryptoProvider
import app.posato.feature.sync.data.SqlSyncReplicaStore
import app.posato.feature.sync.domain.SyncOperationCore
import app.posato.feature.sync.domain.SyncWallClock
import app.posato.feature.sync.folder.AppleSyncPorts
import app.posato.feature.sync.folder.FolderSync
import app.posato.feature.sync.folder.FolderSyncControls
import app.posato.feature.sync.folder.NioFolderFileSystem
import app.posato.feature.sync.macos.MacOsBootstrapCloudAdapter
import app.posato.feature.sync.macos.MacOsBootstrapKeychainAdapter
import app.posato.feature.sync.macos.MacOsMailboxAdapter
import app.posato.feature.sync.macos.MaintenanceCompanionTransport
import app.posato.feature.sync.macos.SyncCompanionTransport
import app.posato.feature.sync.macos.verification.DesktopVerificationSeams
import app.posato.feature.targets.data.LocalApplicationMappings
import app.posato.feature.targets.data.LocalPolicySyncStore
import app.posato.feature.targets.data.LocalTargetPolicyStore
import app.posato.feature.targets.data.PauseSetPreparation
import app.posato.feature.targets.data.SqlBudgetWindowStore
import app.posato.feature.targets.data.SqlLocalTargetPolicyStore
import app.posato.feature.targets.data.SyncTargetPolicyStore
import app.posato.feature.targets.data.retainSets
import app.posato.feature.transfer.DesktopPauseSetFiles
import app.posato.feature.transfer.data.TransferPlatform
import app.posato.feature.update.DesktopUpdateMaintenance
import app.posato.feature.update.MaintenanceAdmission
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.DependencyGraph
import dev.zacsweers.metro.Named
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.createGraph
import dev.zacsweers.metro.createGraphFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import java.nio.file.Paths

@DependencyGraph(AppScope::class)
internal interface DesktopApplicationGraph :
    DesktopApplicationComponents,
    DesktopUpdateBindings,
    DesktopScheduleBindings,
    DesktopFolderSyncBindings,
    DesktopVerificationBindings {
    val localTargetPolicyStore: LocalTargetPolicyStore
    val appleSync: AppleSync
    val appleBootstrap: AppleBootstrap
        get() {
            return appleSync.bootstrap
        }

    @DependencyGraph.Factory
    fun interface Factory {
        fun create(
            @Provides applicationMappings: LocalApplicationMappings,
            @Provides @Named("helper") enforcement: EnforcementPort,
            @Provides databasePath: String,
            @Provides macHelper: MacHelperPort,
            @Provides notifications: SessionNotificationPlatform,
            @Provides platform: OnboardingPermissionPlatform,
            @Provides applicationAccess: ApplicationAccessPort,
        ): DesktopApplicationGraph
    }

    @Provides
    @Named("database")
    @SingleIn(AppScope::class)
    fun provideDatabaseDispatcher(): CoroutineDispatcher {
        return Dispatchers.IO
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideDatabase(databasePath: String): PosatoDatabase {
        return PosatoDatabase(createDesktopDatabaseDriver(databasePath))
    }

    @Provides
    @SingleIn(AppScope::class)
    fun providePolicyStore(
        sync: AppleSync,
        policySync: LocalPolicySyncStore,
    ): LocalTargetPolicyStore {
        return SyncTargetPolicyStore(policySync, sync)
    }

    @Provides
    @SingleIn(AppScope::class)
    fun providePolicySyncStore(
        database: PosatoDatabase,
        @Named("database") databaseDispatcher: CoroutineDispatcher,
    ): LocalPolicySyncStore {
        return SqlLocalTargetPolicyStore(database, databaseDispatcher)
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideSessionStore(
        database: PosatoDatabase,
        @Named("database") databaseDispatcher: CoroutineDispatcher,
    ): LocalSessionSyncStore {
        return SqlLocalSessionStore(
            database = database,
            databaseDispatcher = databaseDispatcher,
        )
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideSessionOwner(
        sync: AppleSync,
        sessions: LocalSessionSyncStore,
        enforcement: EnforcementPort,
        clock: SessionClock,
        policyStore: LocalTargetPolicyStore,
        applicationMappings: LocalApplicationMappings,
        @Named("database") databaseDispatcher: CoroutineDispatcher,
        composition: SessionComposition,
        macHelper: MacHelperPort,
        platform: OnboardingPermissionPlatform,
        admission: MaintenanceAdmission,
    ): SessionTransitionOwner {
        // MACOS-029: on a Mac a running pause applies again by itself under the scheduled-start gate; an
        // update that is closing reads as transient. Other hosts re-apply without a prompt already.
        val automaticApply = if (platform == OnboardingPermissionPlatform.MAC) {
            val gate = MacScheduleStartGate(macHelper) { macHelper.console?.isOurs() }
            ScheduleStartGate { if (admission.closed.value == true) StartGate.TRANSIENT else gate.check() }
        } else {
            null
        }
        val owner = SessionTransitionOwner(
            backgroundDispatcher = databaseDispatcher,
            store = sessions,
            clock = clock,
            enforcement = enforcement,
            loadTargets = { setId -> loadSessionTargets(policyStore, applicationMappings, setId) },
            triggers = sync.sessionTriggers,
            composition = composition,
            automaticApply = automaticApply,
        )
        sync.sessionObserver = owner
        return owner
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideOnboarding(
        database: PosatoDatabase,
        @Named("database") databaseDispatcher: CoroutineDispatcher,
        macHelper: MacHelperPort,
        platform: OnboardingPermissionPlatform,
        applicationAccess: ApplicationAccessPort,
    ): OnboardingDependencies {
        return OnboardingDependencies(
            setupStore = SqlLocalSetupStore(database, databaseDispatcher),
            applicationAccess = applicationAccess,
            macHelper = macHelper,
            permissionPlatform = platform,
        )
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideSessionIds(): SessionIdGenerator {
        return RandomSessionIdGenerator
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideSessionClock(): SessionClock {
        return SessionClock { System.currentTimeMillis() }
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideSessionTimeFormat(): SessionTimeFormat {
        return JvmSessionTimeFormat()
    }

    @Provides
    @SingleIn(AppScope::class)
    fun provideAppleSync(
        database: PosatoDatabase,
        @Named("database") databaseDispatcher: CoroutineDispatcher,
        policySync: LocalPolicySyncStore,
        sessions: LocalSessionSyncStore,
        folderSync: FolderSync,
        schedules: ScheduleSyncStore,
        zone: ScheduleZone,
        clock: SessionClock,
        applicationMappings: LocalApplicationMappings,
        budgetWindows: SqlBudgetWindowStore,
    ): AppleSync {
        val ports = folderSync.ports
        val crypto = JdkSyncCryptoProvider()
        val store = SqlBootstrapStore(database, databaseDispatcher, clock)
        val coordinator = BootstrapCoordinator(ports, ports, ports, store, crypto, ports)
        val core = SyncOperationCore(SqlSyncReplicaStore(database, databaseDispatcher, crypto), crypto, SyncWallClock { System.currentTimeMillis() })
        return AppleSync(
            coordinator,
            core,
            ports,
            ports,
            store,
            policySync,
            crypto,
            Dispatchers.IO,
            onWorkspaceRemoved = {
                // Ownership ends with the discarded replica: drop transfer
                // obligations while keeping the occupant's local terminality.
                // Removal already succeeded, so a failed purge stays
                // best-effort instead of failing the removal itself.
                sessions.dropRetainedMarkersExceptCurrent()
            },
            scheduleSync = ScheduleSync(schedules) { zone.localAt(clock.currentEpochMillis()).date },
            budgetWindowSync = BudgetWindowSync(budgetWindows) { zone.localAt(clock.currentEpochMillis()).date.epochDay.toInt() },
            onSetsRemoved = applicationMappings::retainSets,
            lastSyncStore = SqlLastSyncStore(database, databaseDispatcher),
            checkpointWritingStore = SqlCheckpointWritingStore(database, databaseDispatcher, checkpointDeviceMarker(crypto, macPlatformUuid())),
            checkpointWritingAllowed = desktopCheckpointWritingAllowed(),
            compactionPolicy = desktopCompactionPolicy(),
            pauseSignals = ports,
            pauseAlerts = ports,
        ).also(folderSync::startPolling)
    }
}

fun createDesktopApplicationGraph(
    applicationMappings: LocalApplicationMappings,
    enforcement: EnforcementPort,
    macHelper: MacHelperPort,
    databasePath: String = defaultDesktopPolicyDatabasePath(),
    notifications: SessionNotificationPlatform = UnavailableSessionNotifications,
    platform: OnboardingPermissionPlatform = OnboardingPermissionPlatform.MAC,
    applicationAccess: ApplicationAccessPort = UnavailableApplicationAccess,
): DesktopApplicationComponents {
    return synchronized(desktopGraphLock) {
        val existing = processDesktopGraph
        if (existing != null) {
            require(processDatabasePath == databasePath)
            existing
        } else {
            createGraphFactory<DesktopApplicationGraph.Factory>().create(
                applicationMappings,
                enforcement,
                databasePath,
                macHelper,
                notifications,
                platform,
                applicationAccess,
            ).also {
                processDatabasePath = databasePath
                processDesktopGraph = it
            }
        }
    }
}

interface DesktopApplicationComponents : ApplicationGraph {
    val verificationSeams: DesktopVerificationSeams
    val updateMaintenance: DesktopUpdateMaintenance
    val presence: DesktopPresence
    val pauseSetPreparation: PauseSetPreparation
    val keptApplicationRequirements: KeptApplicationRequirements
}

private val desktopGraphLock = Any()
private var processDesktopGraph: DesktopApplicationComponents? = null
private var processDatabasePath: String? = null
