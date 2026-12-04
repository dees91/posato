import DeviceActivity
import Foundation
import ManagedSettings
import PosatoShared
import XCTest
@testable import Posato

final class FakeScheduleShieldStore: ScheduleShieldStore {
    var applied: (domains: Set<WebDomain>, applications: Set<ApplicationToken>)?
    var clears = 0
    /// Runs once just before the next clear, where a test lets another caller act.
    var beforeClear: (() -> Void)?

    func applySchedule(domains: Set<WebDomain>, applications: Set<ApplicationToken>) {
        applied = (domains, applications)
    }

    func clearSchedule() {
        let hook = beforeClear
        beforeClear = nil
        hook?()
        clears += 1
        applied = nil
    }

    var holdsAnyShield: Bool {
        applied != nil
    }

    var shieldedHosts: [String] {
        (applied?.domains ?? []).compactMap(\.domain)
    }

    var shieldedTokens: Set<ApplicationToken> {
        applied?.applications ?? []
    }
}

final class FakeSchedulePoster: ScheduleNoticePoster {
    var posted: [String] = []
    var removed: [String] = []

    func post(identifier: String, title: String, body: String) {
        posted.append(identifier)
    }

    func removePending(identifier: String) {
        removed.append(identifier)
    }
}

/// Whether another descriptor holds the App Group compose lock, tried without waiting.
func composeLockIsHeld(in directory: URL) -> Bool {
    let descriptor = open(directory.appendingPathComponent("compose.lock").path, O_CREAT | O_RDWR, 0o600)
    guard descriptor >= 0 else { return false }
    defer { close(descriptor) }
    guard flock(descriptor, LOCK_EX | LOCK_NB) == 0 else { return true }
    flock(descriptor, LOCK_UN)
    return false
}

final class FakeScheduleCenter: ScheduleActivityCenter {
    var installed: [DeviceActivityName: DeviceActivitySchedule] = [:]
    var starts: [DeviceActivityName] = []
    var stops: [[DeviceActivityName]] = []
    var refusing: Set<DeviceActivityName> = []
    /// Set to the store's directory to record the calls that deliver a callback at once, a stop or the start of an
    /// interval that has already begun, made while the compose lock is held: iOS can return from the call only after that
    /// callback, which waits for the lock (#236, 31 s on the device).
    var lockDirectory: URL?
    var clock: () -> Date = Date.init
    var calendar = ScheduleMonitor.calendar
    var deliveredUnderLock: [DeviceActivityName] = []
    /// Runs the callback such a call delivers inside the call, as iOS can, when the lock is free.
    var deliver: ((DeviceActivityName) -> Void)?
    /// Runs once at the next start, before it is refused or installed: another process acting in that gap.
    var beforeNextStart: (() -> Void)?

    var monitoredActivities: [DeviceActivityName] {
        Array(installed.keys)
    }

    func monitoredSchedule(for activity: DeviceActivityName) -> DeviceActivitySchedule? {
        installed[activity]
    }

    func startMonitoringSchedule(_ activity: DeviceActivityName, during schedule: DeviceActivitySchedule) throws {
        if let gap = beforeNextStart {
            beforeNextStart = nil
            gap()
        }
        if refusing.contains(activity) {
            throw CocoaError(.featureUnsupported)
        }
        starts.append(activity)
        installed[activity] = schedule
        var start = schedule.intervalStart
        start.calendar = calendar
        start.timeZone = calendar.timeZone
        if let begins = calendar.date(from: start), begins <= clock() {
            delivers(activity)
        }
    }

    func stopMonitoringSchedules(_ activities: [DeviceActivityName]) {
        stops.append(activities)
        activities.forEach { installed[$0] = nil }
        activities.forEach(delivers)
    }

    private func delivers(_ activity: DeviceActivityName) {
        guard let lockDirectory else { return }
        if composeLockIsHeld(in: lockDirectory) {
            deliveredUnderLock.append(activity)
        } else {
            deliver?(activity)
        }
    }
}

final class ScheduleMonitorTests: XCTestCase {
    private let focusId = "000000000000400080000000000000a1"
    private var calendar: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/Warsaw")!
        return calendar
    }

    private func local(_ year: Int, _ month: Int, _ day: Int, _ hour: Int, _ minute: Int = 0, _ second: Int = 0) -> Date {
        calendar.date(from: DateComponents(year: year, month: month, day: day, hour: hour, minute: minute, second: second))!
    }

    private func schedule(
        weekdays: Int = 0b0011111,
        start: Int = 9 * 60,
        end: Int = 10 * 60,
        stopped: [String] = []
    ) -> ScheduleMonitorFile.Schedule {
        ScheduleMonitorFile.Schedule(
            id: focusId, weekdays: weekdays, startMinute: start, endMinute: end,
            stoppedDates: stopped, startTitle: "Scheduled pause started", startBody: "Focus, until 10:00."
        )
    }

    private func file(
        _ schedules: [ScheduleMonitorFile.Schedule],
        running: [ScheduleMonitorFile.Running] = [],
        notices: Bool = true
    ) -> ScheduleMonitorFile {
        ScheduleMonitorFile(
            version: ScheduleMonitor.fileVersion, schedules: schedules, running: running,
            domains: ["example.com"], applicationTokens: [],
            notices: ScheduleMonitorFile.Notices(enabled: notices, endTitle: "Pause over", endBody: "Available again.")
        )
    }

    private func isolatedFiles() throws -> ScheduleMonitorFileStore {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true)
        addTeardownBlock { try? FileManager.default.removeItem(at: directory) }
        return ScheduleMonitorFileStore(directoryURL: directory)
    }

    // MARK: - Rule (2026-09-28 is a Monday)

    func testWeekdayOfTheStartDecidesAndTheEndIsExclusive() {
        let focus = schedule()
        XCTAssertNil(ScheduleMonitorRule.active(focus, at: local(2026, 9, 28, 8, 59), calendar: calendar))
        XCTAssertEqual(ScheduleMonitorRule.active(focus, at: local(2026, 9, 28, 9), calendar: calendar)?.date, "2026-09-28")
        XCTAssertNil(ScheduleMonitorRule.active(focus, at: local(2026, 9, 28, 10), calendar: calendar))
        XCTAssertNil(ScheduleMonitorRule.active(focus, at: local(2026, 9, 27, 9, 30), calendar: calendar))
    }

    func testAPlanAcrossMidnightRunsFromItsStartDayIntoTheNextMorning() {
        let night = schedule(weekdays: 1 << 4, start: 22 * 60, end: 6 * 60)
        let saturday = ScheduleMonitorRule.active(night, at: local(2026, 9, 26, 5, 59), calendar: calendar)
        XCTAssertEqual(saturday?.date, "2026-09-25")
        XCTAssertEqual(saturday?.end, local(2026, 9, 26, 6))
    }

    func testAStoppedDateNeverRunsAndALateCallbackWithinTheMarginCounts() {
        XCTAssertNil(ScheduleMonitorRule.active(schedule(stopped: ["2026-09-28"]), at: local(2026, 9, 28, 9, 30), calendar: calendar))
        let early = local(2026, 9, 28, 8, 59).addingTimeInterval(30)
        XCTAssertNotNil(ScheduleMonitorRule.active(schedule(), at: early, calendar: calendar, leading: 60))
    }

    func testASkippedWallTimeStartsAtTheChangeItself() {
        // 2026-03-29 02:00 jumps to 03:00 in Warsaw.
        let sunday = schedule(weekdays: 1 << 6, start: 2 * 60 + 30, end: 4 * 60)
        let occurrence = ScheduleMonitorRule.occurrence(sunday, on: local(2026, 3, 29, 0), calendar: calendar)
        XCTAssertEqual(occurrence?.start, local(2026, 3, 29, 3))
    }

    func testARunningOverrideRunsOnItsStoppedDateOnlyFromItsStart() {
        let resumed = ScheduleMonitorFile.Running(
            id: focusId, date: "2026-09-28",
            startEpoch: Int64(local(2026, 9, 28, 10).timeIntervalSince1970),
            endEpoch: Int64(local(2026, 9, 28, 12).timeIntervalSince1970)
        )
        let table = file([schedule(start: 9 * 60, end: 12 * 60, stopped: ["2026-09-28"])], running: [resumed])
        XCTAssertTrue(ScheduleMonitorRule.running(in: table, at: local(2026, 9, 28, 9, 45), calendar: calendar).isEmpty)
        let running = ScheduleMonitorRule.running(in: table, at: local(2026, 9, 28, 10, 30), calendar: calendar)
        XCTAssertEqual(running.map(\.start), [local(2026, 9, 28, 10)])
    }

    // MARK: - Files

    func testTheTableRoundTripsAndAnotherVersionIsRefused() throws {
        let files = try isolatedFiles()
        let table = file([schedule()])
        try files.writeTable(table)
        XCTAssertEqual(files.readTable(), table)

        let other = ScheduleMonitorFile(
            version: ScheduleMonitor.fileVersion + 1, schedules: [], running: [], domains: [], applicationTokens: [],
            notices: ScheduleMonitorFile.Notices(enabled: false, endTitle: "", endBody: "")
        )
        try files.writeTable(other)
        XCTAssertNil(files.readTable())
    }

    func testStartRecordsAreKeptPerOccurrenceAndPruned() throws {
        let files = try isolatedFiles()
        let occurrence = ScheduleMonitorOccurrence(scheduleId: focusId, date: "2026-09-28", start: Date(), end: Date())
        try files.recordStarted(occurrence, at: Date())
        XCTAssertTrue(files.hasStarted(scheduleId: focusId, date: "2026-09-28"))
        XCTAssertEqual(files.startedOccurrences(), ["\(focusId):2026-09-28"])

        files.removeStarted(except: [])
        XCTAssertEqual(files.startedOccurrences(), [])
    }

    // MARK: - Events

    func testAStartAppliesTheScheduleStoreAndAnnouncesOnce() throws {
        let files = try isolatedFiles()
        try files.writeTable(file([schedule()]))
        let store = FakeScheduleShieldStore()
        let poster = FakeSchedulePoster()
        let activity = ScheduleMonitor.activityName(scheduleId: focusId)

        for _ in 0 ..< 2 {
            ScheduleMonitorEvents.handleIntervalStart(
                activity: activity, store: store, files: files, poster: poster,
                now: { self.local(2026, 9, 28, 9) }, calendar: calendar
            )
        }

        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["example.com"]))
        XCTAssertEqual(poster.posted, ["\(ScheduleMonitor.startNoticePrefix)\(focusId).2026-09-28"])
    }

    func testASkippedOccurrenceOrNoticesOffDoNotApplyOrPost() throws {
        let files = try isolatedFiles()
        try files.writeTable(file([schedule(stopped: ["2026-09-28"])]))
        let store = FakeScheduleShieldStore()
        let poster = FakeSchedulePoster()

        ScheduleMonitorEvents.handleIntervalStart(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, files: files, poster: poster,
            now: { self.local(2026, 9, 28, 9) }, calendar: calendar
        )
        XCTAssertNil(store.applied)

        try files.writeTable(file([schedule()], notices: false))
        ScheduleMonitorEvents.handleIntervalStart(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, files: files, poster: poster,
            now: { self.local(2026, 9, 28, 9) }, calendar: calendar
        )
        XCTAssertNotNil(store.applied)
        XCTAssertEqual(poster.posted, [])
    }

    func testAnEndClearsOnlyTheScheduleStoreAndSaysPauseOverWhenNoSessionHoldsShields() throws {
        let files = try isolatedFiles()
        try files.writeTable(file([schedule()]))
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: PosatoWebDomains.domains(from: ["example.com"]), applications: [])
        let session = FakeScheduleShieldStore()
        let poster = FakeSchedulePoster()

        ScheduleMonitorEvents.handleIntervalEnd(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: session,
            files: files, poster: poster, now: { self.local(2026, 9, 28, 10) }, calendar: calendar
        )

        XCTAssertEqual(store.clears, 1)
        XCTAssertEqual(session.clears, 0)
        XCTAssertEqual(poster.posted, [ScheduleMonitor.endNoticeIdentifier])
    }

    func testAnEarlyEndFromARestartOrAnOverlapKeepsTheShields() throws {
        let files = try isolatedFiles()
        let overlapping = ScheduleMonitorFile.Schedule(
            id: "000000000000400080000000000000a2", weekdays: 0b0011111, startMinute: 9 * 60 + 30, endMinute: 11 * 60,
            stoppedDates: [], startTitle: "", startBody: ""
        )
        try files.writeTable(file([schedule(), overlapping]))
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: PosatoWebDomains.domains(from: ["example.com"]), applications: [])

        ScheduleMonitorEvents.handleIntervalEnd(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: FakeSchedulePoster(), now: { self.local(2026, 9, 28, 10) }, calendar: calendar
        )
        ScheduleMonitorEvents.handleIntervalEnd(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: FakeSchedulePoster(), now: { self.local(2026, 9, 28, 9, 20) }, calendar: calendar
        )

        XCTAssertEqual(store.clears, 0)
    }

    func testAnUnreadableTableClearsAtTheEnd() throws {
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: [], applications: [])
        ScheduleMonitorEvents.handleIntervalEnd(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: try isolatedFiles(), poster: FakeSchedulePoster()
        )
        XCTAssertEqual(store.clears, 1)
    }

    // MARK: - Pause sets (version 2)

    private let workSet = "000000000000400080000000000000b1"
    private let leisureSet = "000000000000400080000000000000b2"
    private let eveningId = "000000000000400080000000000000a2"

    private func setsFile(
        _ schedules: [ScheduleMonitorFile.Schedule],
        sets: [(id: String, domains: [String])]
    ) -> ScheduleMonitorFile {
        var domains: [String] = []
        let indexed = sets.map { set in
            ScheduleMonitorFile.PauseSet(
                id: set.id,
                domainIndexes: set.domains.map { domain in
                    if let index = domains.firstIndex(of: domain) { return index }
                    domains.append(domain)
                    return domains.count - 1
                },
                tokenIndexes: []
            )
        }
        var file = ScheduleMonitorFile(
            version: ScheduleMonitor.fileVersion, schedules: schedules, running: [], domains: domains, applicationTokens: [],
            notices: ScheduleMonitorFile.Notices(enabled: false, endTitle: "", endBody: "")
        )
        file.sets = indexed
        return file
    }

    private func plan(_ id: String, set: String, start: Int = 9 * 60, end: Int = 10 * 60) -> ScheduleMonitorFile.Schedule {
        var plan = ScheduleMonitorFile.Schedule(
            id: id, weekdays: 0b0011111, startMinute: start, endMinute: end, stoppedDates: [], startTitle: "", startBody: ""
        )
        plan.setId = set
        return plan
    }

    private func hosts(_ prefix: String, _ range: ClosedRange<Int>) -> [String] {
        range.map { String(format: "%@%02d.example", prefix, $0) }
    }

    func testTwoRunningOccurrencesOnDifferentSetsPauseBothSets() throws {
        let files = try isolatedFiles()
        try files.writeTable(setsFile(
            [plan(focusId, set: workSet), plan(eveningId, set: leisureSet, end: 11 * 60)],
            sets: [(workSet, ["work.example"]), (leisureSet, ["leisure.example"])]
        ))
        let store = FakeScheduleShieldStore()

        ScheduleMonitorEvents.handleIntervalStart(
            activity: ScheduleMonitor.activityName(scheduleId: eveningId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: FakeSchedulePoster(), now: { self.local(2026, 9, 28, 9, 5) }, calendar: calendar
        )

        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example", "leisure.example"]))
    }

    func testOneOccurrenceEndingKeepsOnlyWhatTheOtherNeeds() throws {
        let files = try isolatedFiles()
        try files.writeTable(setsFile(
            [plan(focusId, set: workSet), plan(eveningId, set: leisureSet, end: 11 * 60)],
            sets: [(workSet, ["work.example"]), (leisureSet, ["leisure.example"])]
        ))
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: PosatoWebDomains.domains(from: ["work.example", "leisure.example"]), applications: [])

        ScheduleMonitorEvents.handleIntervalEnd(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: FakeSchedulePoster(), now: { self.local(2026, 9, 28, 10) }, calendar: calendar
        )

        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["leisure.example"]))
    }

    func testAnEndCallbackWithinTheMarginReleasesTheEndingOccurrencesSet() throws {
        let files = try isolatedFiles()
        try files.writeTable(setsFile(
            [plan(focusId, set: workSet), plan(eveningId, set: leisureSet, end: 11 * 60)],
            sets: [(workSet, ["work.example"]), (leisureSet, ["leisure.example"])]
        ))
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: PosatoWebDomains.domains(from: ["work.example", "leisure.example"]), applications: [])
        let justBeforeTheEnd = local(2026, 9, 28, 9, 59).addingTimeInterval(30)

        ScheduleMonitorEvents.handleIntervalEnd(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: FakeSchedulePoster(), now: { justBeforeTheEnd }, calendar: calendar
        )

        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["leisure.example"]))
    }

    func testAnEndWhoseRemainingOccurrencesPauseNothingClearsTheStore() throws {
        let files = try isolatedFiles()
        try files.writeTable(setsFile(
            [plan(focusId, set: workSet), plan(eveningId, set: leisureSet, end: 11 * 60)],
            sets: [(workSet, ["work.example"]), (leisureSet, [])]
        ))
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: PosatoWebDomains.domains(from: ["work.example"]), applications: [])

        ScheduleMonitorEvents.handleIntervalEnd(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: FakeSchedulePoster(), now: { self.local(2026, 9, 28, 10, 0) }, calendar: calendar
        )

        XCTAssertNil(store.applied)
    }

    func testAWebsiteTheOccurrenceHeldStaysAfterItLeftTheSet() throws {
        let files = try isolatedFiles()
        try files.writeTable(setsFile(
            [plan(focusId, set: workSet)],
            sets: [(workSet, ["work.example"])]
        ))
        let occurrence = ScheduleMonitorOccurrence(
            scheduleId: focusId, date: "2026-09-28", start: local(2026, 9, 28, 9, 0), end: local(2026, 9, 28, 10, 0)
        )
        try files.recordHeld(occurrence, domains: ["kept.example", "work.example"], tokens: [])
        let store = FakeScheduleShieldStore()

        ScheduleMonitorEvents.handleIntervalStart(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: FakeSchedulePoster(), now: { self.local(2026, 9, 28, 9, 5) }, calendar: calendar
        )

        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["kept.example", "work.example"]))
    }

    func testTheManualSessionsWebsitesTakeTheirShareOfTheFiftyDomains() throws {
        let files = try isolatedFiles()
        try files.writeTable(setsFile([plan(focusId, set: workSet)], sets: [(workSet, hosts("sched", 1 ... 10))]))
        let session = FakeScheduleShieldStore()
        session.applySchedule(domains: PosatoWebDomains.domains(from: hosts("manual", 1 ... 20)), applications: [])
        let store = FakeScheduleShieldStore()

        ScheduleMonitorEvents.handleIntervalStart(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: session,
            files: files, poster: FakeSchedulePoster(), now: { self.local(2026, 9, 28, 9, 5) }, calendar: calendar
        )

        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: hosts("sched", 1 ... 5)))
    }

    func testAnUnreadableNewestTableClearsAndNeverFallsBackToAnOlderOne() throws {
        let files = try isolatedFiles()
        try files.writeLegacyTable(legacyFile())
        try files.writeTable(setsFile([plan(focusId, set: workSet)], sets: []))
        try Data("not json".utf8).write(to: files.directoryURL.appendingPathComponent("table-v3.json"))
        try files.writeLegacyTable(legacyFile())
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: PosatoWebDomains.domains(from: ["example.com"]), applications: [])

        ScheduleMonitorEvents.handleIntervalEnd(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: FakeSchedulePoster(), now: { self.local(2026, 9, 28, 9, 30) }, calendar: calendar
        )

        XCTAssertNil(files.readTable())
        XCTAssertEqual(store.clears, 1)
    }

    func testAVersionOneTableIsReadAsTheFirstSetUntilVersionTwoIsWritten() throws {
        let files = try isolatedFiles()
        try files.writeLegacyTable(legacyFile())
        let store = FakeScheduleShieldStore()

        ScheduleMonitorEvents.handleIntervalStart(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: FakeSchedulePoster(), now: { self.local(2026, 9, 28, 9, 5) }, calendar: calendar
        )
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["example.com"]))

        try files.writeTable(setsFile([plan(focusId, set: workSet)], sets: [(workSet, ["work.example"])]))
        XCTAssertFalse(FileManager.default.fileExists(atPath: files.directoryURL.appendingPathComponent("table-v1.json").path))
        XCTAssertEqual(files.readTable()?.setItems(setId: workSet).domains, ["work.example"])
    }

    /// Repeated from PauseCompositionTest in Kotlin: the app and the extension admit the same websites.
    func testPlannerVectorsMatchTheApp() {
        let first = PausePlanner.plan(
            [.init(id: "session", start: Date(timeIntervalSince1970: 10), currentDomains: Set(hosts("site", 1 ... 26) + ["www.site01.example"]), heldDomains: [])],
            occupiedDomains: []
        )
        XCTAssertEqual(first.domains, Set(hosts("site", 1 ... 25) + ["www.site01.example"]))
        XCTAssertEqual(first.deferred["session"], 1)

        let second = PausePlanner.plan(
            [.init(id: "evening", start: Date(timeIntervalSince1970: 10), currentDomains: Set(hosts("sched", 1 ... 10)), heldDomains: [])],
            occupiedDomains: Set(hosts("manual", 1 ... 20))
        )
        XCTAssertEqual(second.domains, Set(hosts("sched", 1 ... 5)))
        XCTAssertEqual(second.deferred["evening"], 5)
    }

    private func legacyFile() -> ScheduleMonitorFile {
        ScheduleMonitorFile(
            version: ScheduleMonitor.legacyFileVersion, schedules: [schedule()], running: [], domains: ["example.com"], applicationTokens: [],
            notices: ScheduleMonitorFile.Notices(enabled: false, endTitle: "", endBody: "")
        )
    }

    // MARK: - Registration

    func testRegistrationWaitsForScreenTimeThenKeepsOneActivityPerPlanAndStopsRemovedOnes() throws {
        let center = FakeScheduleCenter()
        let files = try isolatedFiles()
        var approved = false
        let publisher = IosScheduleMonitorPublisher(
            files: files, center: { center }, authorized: { approved }, isCapable: true,
            storedMappings: { [] }, calendar: { self.calendar }, now: { self.local(2026, 9, 28, 8) }
        )
        let table = file([schedule()])

        publisher.reconcile(table)
        XCTAssertEqual(center.starts, [])

        approved = true
        publisher.reconcile(table)
        publisher.reconcile(table)
        XCTAssertEqual(center.starts, [ScheduleMonitor.activityName(scheduleId: focusId)])

        publisher.reconcile(file([]))
        XCTAssertEqual(center.stops, [[ScheduleMonitor.activityName(scheduleId: focusId)]])
    }

    func testAnEditedPlanRegistersNoTailAndALeftoverTailIsStopped() throws {
        let center = FakeScheduleCenter()
        center.installed[ScheduleMonitor.tailActivity] = ScheduleMonitorRule.capSchedule(endingAt: local(2026, 9, 28, 12), calendar: calendar)
        let publisher = IosScheduleMonitorPublisher(
            files: try isolatedFiles(), center: { center }, authorized: { true }, isCapable: true,
            storedMappings: { [] }, calendar: { self.calendar }, now: { self.local(2026, 9, 28, 9, 30) }
        )
        let before = ScheduleMonitorFile.Running(
            id: focusId, date: "2026-09-28",
            startEpoch: Int64(local(2026, 9, 28, 9).timeIntervalSince1970),
            endEpoch: Int64(local(2026, 9, 28, 12).timeIntervalSince1970)
        )

        publisher.reconcile(file([schedule(start: 11 * 60, end: 12 * 60)], running: [before]))

        XCTAssertNil(center.installed[ScheduleMonitor.tailActivity])
        XCTAssertEqual(Array(center.installed.keys), [ScheduleMonitor.activityName(scheduleId: focusId)])
    }

    func testTheAppAnnouncesARunningStartTheMonitorHasNotRecordedOnce() throws {
        let files = try isolatedFiles()
        let poster = FakeSchedulePoster()
        let publisher = IosScheduleMonitorPublisher(
            files: files, center: { FakeScheduleCenter() }, authorized: { true }, isCapable: true,
            storedMappings: { [] }, poster: poster, calendar: { self.calendar }, now: { self.local(2026, 9, 28, 22, 5) }
        )
        let evening = ScheduleMonitorFile.Running(
            id: focusId, date: "2026-09-28",
            startEpoch: Int64(local(2026, 9, 28, 22).timeIntervalSince1970),
            endEpoch: Int64(local(2026, 9, 28, 23).timeIntervalSince1970)
        )
        let table = file([schedule(start: 22 * 60, end: 23 * 60)], running: [evening])

        publisher.announceStarts(table)
        publisher.announceStarts(table)

        XCTAssertEqual(poster.posted, ["\(ScheduleMonitor.startNoticePrefix)\(focusId).2026-09-28"])
        XCTAssertTrue(files.hasStarted(scheduleId: focusId, date: "2026-09-28"))
    }

    func testTheAppLeavesAStartTheMonitorRecordedOrCannotEnforceUnannounced() throws {
        let files = try isolatedFiles()
        let poster = FakeSchedulePoster()
        let evening = ScheduleMonitorFile.Running(
            id: focusId, date: "2026-09-28",
            startEpoch: Int64(local(2026, 9, 28, 22).timeIntervalSince1970),
            endEpoch: Int64(local(2026, 9, 28, 23).timeIntervalSince1970)
        )
        let table = file([schedule(start: 22 * 60, end: 23 * 60)], running: [evening])
        let unauthorized = IosScheduleMonitorPublisher(
            files: files, center: { FakeScheduleCenter() }, authorized: { false }, isCapable: true,
            storedMappings: { [] }, poster: poster, calendar: { self.calendar }, now: { self.local(2026, 9, 28, 22, 5) }
        )
        unauthorized.announceStarts(table)
        XCTAssertFalse(files.hasStarted(scheduleId: focusId, date: "2026-09-28"))

        try files.recordStarted(
            ScheduleMonitorOccurrence(scheduleId: focusId, date: "2026-09-28", start: local(2026, 9, 28, 22), end: local(2026, 9, 28, 23)),
            at: local(2026, 9, 28, 22)
        )
        let publisher = IosScheduleMonitorPublisher(
            files: files, center: { FakeScheduleCenter() }, authorized: { true }, isCapable: true,
            storedMappings: { [] }, poster: poster, calendar: { self.calendar }, now: { self.local(2026, 9, 28, 22, 5) }
        )
        publisher.announceStarts(table)
        XCTAssertEqual(poster.posted, [])
    }

    func testEveryPublishReconcilesSoALaterScreenTimeApprovalRegistersWithoutAChangedTable() throws {
        let center = FakeScheduleCenter()
        let files = try isolatedFiles()
        var approved = false
        let publisher = IosScheduleMonitorPublisher(
            files: files, center: { center }, authorized: { approved }, isCapable: true,
            storedMappings: { [] }, calendar: { self.calendar }, now: { self.local(2026, 9, 28, 8) }
        )
        let table = IosScheduleMonitorTable(
            schedules: [IosMonitorSchedule(
                id: focusId, weekdays: 0b0011111, startMinute: 540, endMinute: 600,
                stoppedDates: ["2026-09-28"], startTitle: "Scheduled pause started", startBody: "Focus, until 10:00.",
                setId: ScheduleMonitor.firstSetId
            )],
            running: [], noticesEnabled: true, endTitle: "Pause over", endBody: "Available again.", manualSessionEndEpochSeconds: 0,
            sets: [IosMonitorSet(id: ScheduleMonitor.firstSetId, domains: ["example.com"], mappingIds: [])], breaks: []
        )

        publisher.publish(table: table)
        XCTAssertEqual(center.starts, [])
        XCTAssertEqual(files.readTable()?.schedules.first?.stoppedDates, ["2026-09-28"])

        approved = true
        publisher.publish(table: table)
        XCTAssertEqual(center.starts, [ScheduleMonitor.activityName(scheduleId: focusId)])
    }

    // MARK: - The app's side of pause sets

    private func setsTable(sets: [IosMonitorSet]) -> IosScheduleMonitorTable {
        IosScheduleMonitorTable(
            schedules: [
                IosMonitorSchedule(
                    id: focusId, weekdays: 0b0011111, startMinute: 540, endMinute: 600,
                    stoppedDates: [], startTitle: "", startBody: "", setId: workSet
                ),
                IosMonitorSchedule(
                    id: eveningId, weekdays: 0b0011111, startMinute: 1_200, endMinute: 1_320,
                    stoppedDates: [], startTitle: "", startBody: "", setId: leisureSet
                ),
            ],
            running: [], noticesEnabled: false, endTitle: "", endBody: "", manualSessionEndEpochSeconds: 0, sets: sets, breaks: []
        )
    }

    private func composingPublisher(
        files: ScheduleMonitorFileStore,
        store: FakeScheduleShieldStore,
        session: FakeScheduleShieldStore = FakeScheduleShieldStore(),
        authorized: Bool = true,
        mappings: [StoredApplicationMapping] = [],
        at time: Date
    ) -> IosScheduleMonitorPublisher {
        IosScheduleMonitorPublisher(
            files: files, center: { FakeScheduleCenter() }, authorized: { authorized }, isCapable: true,
            storedMappings: { mappings }, scheduleStore: { store }, sessionStore: { session },
            calendar: { self.calendar }, now: { time }
        )
    }

    private func applySchedule(_ publisher: IosScheduleMonitorPublisher) throws -> IosEnforcementOutcome {
        var result: IosEnforcementOutcome?
        publisher.applySchedule { result = $0 }
        return try XCTUnwrap(result)
    }

    func testThePublishedTableNamesEachPlansSetAndListsEachAppOnce() throws {
        let files = try isolatedFiles()
        let shared = Data("shared-token".utf8)
        let mapping = StoredApplicationMapping(token: shared)
        let mappingId = ApplicationTokenIdentity.identifier(for: shared)
        let publisher = composingPublisher(files: files, store: FakeScheduleShieldStore(), mappings: [mapping], at: local(2026, 9, 28, 8))

        publisher.publish(table: setsTable(sets: [
            IosMonitorSet(id: workSet, domains: ["work.example"], mappingIds: [mappingId]),
            IosMonitorSet(id: leisureSet, domains: ["leisure.example"], mappingIds: [mappingId]),
        ]))

        let table = try XCTUnwrap(files.readTable())
        XCTAssertEqual(table.version, ScheduleMonitor.fileVersion)
        XCTAssertEqual(table.schedules.map(\.setId), [workSet, leisureSet])
        XCTAssertEqual(table.applicationTokens, [shared])
        XCTAssertEqual(table.sets?.map(\.tokenIndexes), [[0], [0]])
        XCTAssertEqual(table.setItems(scheduleId: eveningId).domains, ["leisure.example"])
    }

    /// The largest supported table: 1,024 websites of the longest valid length shared by ten sets, 64 apps in
    /// every set, and ten plans, each with every date from yesterday to the furthest a fact may name stopped.
    func testTheLargestSupportedConfigurationFitsTheTable() throws {
        let files = try isolatedFiles()
        // Tokens are opaque system data; 1 KiB each is several times what Screen Time hands out.
        let tokens = (0 ..< 64).map { Data(repeating: UInt8($0), count: 1_024) }
        let publisher = composingPublisher(
            files: files, store: FakeScheduleShieldStore(), mappings: tokens.map { StoredApplicationMapping(token: $0) }, at: local(2026, 9, 28, 8)
        )
        // 253 characters with labels of at most 63: the longest hosts the website policy accepts.
        let sites = (0 ..< 1024).map {
            String(format: "site%04d", $0) + String(repeating: "a", count: 55) + "." + String(repeating: "b", count: 63) + "."
                + String(repeating: "c", count: 63) + "." + String(repeating: "d", count: 53) + ".example"
        }
        XCTAssertEqual(sites[0].count, 253)
        let mappingIds = tokens.map { ApplicationTokenIdentity.identifier(for: $0) }
        let sets = (1 ... 10).map { IosMonitorSet(id: String(format: "%032x", $0), domains: sites, mappingIds: mappingIds) }
        let stopped = (-1 ... 400).map { ScheduleMonitorRule.dateText(local(2026, 9, 28 + $0, 0), calendar: calendar) }
        let title = String(repeating: "t", count: 160)
        let schedules = (1 ... 10).map {
            IosMonitorSchedule(
                id: String(format: "%032x", 0x100 + $0), weekdays: 0b1111111, startMinute: 540, endMinute: 600,
                stoppedDates: stopped, startTitle: title, startBody: title, setId: String(format: "%032x", $0)
            )
        }

        publisher.publish(table: IosScheduleMonitorTable(
            schedules: schedules, running: [], noticesEnabled: true, endTitle: title, endBody: title, manualSessionEndEpochSeconds: 0, sets: sets, breaks: []
        ))

        let table = try XCTUnwrap(files.readTable())
        XCTAssertEqual(table.sets?.count, 10)
        XCTAssertEqual(table.schedules.last?.stoppedDates.count, 402)
        let items = table.setItems(scheduleId: String(format: "%032x", 0x10a))
        XCTAssertEqual(items.domains, sites)
        XCTAssertEqual(items.tokens, tokens)
    }

    /// A table that cannot be written must not leave the previous one in force: the app reports a failure, and
    /// the monitor starts nothing while the app is closed.
    func testATableThatCannotBeWrittenIsReportedInsteadOfKeepingThePreviousOne() throws {
        let files = try isolatedFiles()
        let store = FakeScheduleShieldStore()
        let time = local(2026, 9, 28, 9, 5)
        let publisher = composingPublisher(files: files, store: store, at: time)
        publisher.publish(table: setsTable(sets: [IosMonitorSet(id: workSet, domains: ["previous.example"], mappingIds: [])]))

        // Beyond any supported configuration, so the write is refused.
        let oversized = (0 ..< 8_192).map { String(format: "site%04d", $0) + String(repeating: "a", count: 240) + ".example" }
        publisher.publish(table: setsTable(sets: [IosMonitorSet(id: workSet, domains: oversized, mappingIds: [])]))

        XCTAssertEqual(try applySchedule(publisher), .platformFailure)
        ScheduleMonitorEvents.handleIntervalStart(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, files: files, poster: FakeSchedulePoster(),
            now: { time }, calendar: calendar
        )
        XCTAssertNil(store.applied)
    }

    func testTheAppComposesLikeTheMonitorWithinTheManualSessionsShareAndRecordsWhatTheOccurrenceHolds() throws {
        let files = try isolatedFiles()
        let store = FakeScheduleShieldStore()
        let session = FakeScheduleShieldStore()
        session.applySchedule(domains: PosatoWebDomains.domains(from: hosts("manual", 1 ... 20)), applications: [])
        let time = local(2026, 9, 28, 9, 5)
        let publisher = composingPublisher(files: files, store: store, session: session, at: time)
        publisher.publish(table: setsTable(sets: [IosMonitorSet(id: workSet, domains: hosts("sched", 1 ... 10), mappingIds: [])]))

        XCTAssertEqual(try applySchedule(publisher), .applied)

        // Twenty manual hosts cost 40 of the 50 web domains, so the starting occurrence takes five hosts.
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: hosts("sched", 1 ... 5)))
        XCTAssertEqual(files.held(scheduleId: focusId, date: "2026-09-28")?.domains, hosts("sched", 1 ... 5))
    }

    func testTheAppClearsTheScheduleStoreWhenNothingIsLeftToPause() throws {
        let files = try isolatedFiles()
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: PosatoWebDomains.domains(from: ["old.example"]), applications: [])
        let publisher = composingPublisher(files: files, store: store, at: local(2026, 9, 28, 9, 5))
        publisher.publish(table: setsTable(sets: [IosMonitorSet(id: workSet, domains: [], mappingIds: [])]))

        XCTAssertEqual(try applySchedule(publisher), .nothingToEnforce)
        XCTAssertNil(store.applied)
    }

    func testTheAppComposesNothingBeforeScreenTimeIsApproved() throws {
        let files = try isolatedFiles()
        let store = FakeScheduleShieldStore()
        let publisher = composingPublisher(files: files, store: store, authorized: false, at: local(2026, 9, 28, 9, 5))
        publisher.publish(table: setsTable(sets: [IosMonitorSet(id: workSet, domains: ["work.example"], mappingIds: [])]))

        XCTAssertEqual(try applySchedule(publisher), .authorizationRequired)
        XCTAssertNil(store.applied)
    }

    func testAPublishForgetsWhatEndedOccurrencesHeld() throws {
        let files = try isolatedFiles()
        let ended = ScheduleMonitorOccurrence(scheduleId: focusId, date: "2026-09-27", start: local(2026, 9, 27, 9), end: local(2026, 9, 27, 10))
        try files.recordHeld(ended, domains: ["kept.example"], tokens: [])
        let publisher = composingPublisher(files: files, store: FakeScheduleShieldStore(), at: local(2026, 9, 28, 8))

        publisher.publish(table: setsTable(sets: []))

        XCTAssertNil(files.held(scheduleId: focusId, date: "2026-09-27"))
    }

    func testTheExtensionReadsDatesInTheGregorianCalendarWhateverTheDeviceUses() {
        XCTAssertEqual(ScheduleMonitor.calendar.identifier, .gregorian)
        var buddhist = Calendar(identifier: .buddhist)
        buddhist.timeZone = TimeZone(identifier: "Europe/Warsaw")!
        let day = buddhist.date(from: DateComponents(year: 2569, month: 9, day: 28))!
        XCTAssertEqual(ScheduleMonitorRule.dateText(day, calendar: ScheduleMonitor.calendar), "2026-09-28")
    }

    func testPauseOverWaitsForAManualSessionStillActive() throws {
        let files = try isolatedFiles()
        var table = file([schedule()])
        table = ScheduleMonitorFile(
            version: table.version, schedules: table.schedules, running: [], domains: table.domains, applicationTokens: [],
            notices: ScheduleMonitorFile.Notices(
                enabled: true, endTitle: "Pause over", endBody: "",
                manualSessionEnd: Int64(local(2026, 9, 28, 11).timeIntervalSince1970)
            )
        )
        try files.writeTable(table)
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: PosatoWebDomains.domains(from: ["example.com"]), applications: [])
        let poster = FakeSchedulePoster()

        ScheduleMonitorEvents.handleIntervalEnd(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: poster, now: { self.local(2026, 9, 28, 10) }, calendar: calendar
        )

        XCTAssertEqual(store.clears, 1)
        XCTAssertEqual(poster.posted, [])
    }

    func testAnOnTimeEndClearsEvenWhenAnotherPlanStartsAMinuteLater() throws {
        let files = try isolatedFiles()
        let next = ScheduleMonitorFile.Schedule(
            id: "000000000000400080000000000000a2", weekdays: 0b0011111, startMinute: 10 * 60 + 1, endMinute: 11 * 60,
            stoppedDates: [], startTitle: "", startBody: ""
        )
        try files.writeTable(file([schedule(), next]))
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: PosatoWebDomains.domains(from: ["example.com"]), applications: [])

        ScheduleMonitorEvents.handleIntervalEnd(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: FakeSchedulePoster(), now: { self.local(2026, 9, 28, 10) }, calendar: calendar
        )

        XCTAssertEqual(store.clears, 1)
    }

    func testAStartInsideAManualSessionThatEndsFirstWithdrawsTheAppsEarlierPauseOver() throws {
        let files = try isolatedFiles()
        let base = file([schedule()])
        let withManual = ScheduleMonitorFile(
            version: base.version, schedules: base.schedules, running: [], domains: base.domains, applicationTokens: [],
            notices: ScheduleMonitorFile.Notices(
                enabled: true, endTitle: "Pause over", endBody: "",
                manualSessionEnd: Int64(local(2026, 9, 28, 9, 30).timeIntervalSince1970)
            )
        )
        try files.writeTable(withManual)
        let poster = FakeSchedulePoster()

        ScheduleMonitorEvents.handleIntervalStart(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: FakeScheduleShieldStore(), files: files, poster: poster,
            now: { self.local(2026, 9, 28, 9) }, calendar: calendar
        )

        XCTAssertEqual(poster.removed, [ScheduleMonitor.endNoticeIdentifier])
    }

    func testAFallBackOccurrenceLongerThanADayGetsAnEndAtTheCap() throws {
        // 2026-10-25 falls back from 03:00 to 02:00 in Warsaw, so Saturday 04:00 until Sunday 03:45 is 24 h 45 min.
        let saturday = ScheduleMonitorFile.Schedule(
            id: focusId, weekdays: 1 << 5, startMinute: 4 * 60, endMinute: 3 * 60 + 45,
            stoppedDates: [], startTitle: "", startBody: ""
        )
        let publisher = IosScheduleMonitorPublisher(
            files: try isolatedFiles(), center: { FakeScheduleCenter() }, authorized: { true }, isCapable: true,
            storedMappings: { [] }, calendar: { self.calendar }, now: { self.local(2026, 10, 24, 12) }
        )

        let cap = try XCTUnwrap(publisher.cap(for: file([saturday])))

        XCTAssertEqual(calendar.date(from: cap.intervalEnd), local(2026, 10, 24, 4).addingTimeInterval(24 * 60 * 60))
        XCTAssertNil(publisher.cap(for: file([schedule()])))
    }

    func testAFallBackOccurrenceRegistersItsCapWhenItStartsEvenWithoutTheApp() throws {
        let saturday = ScheduleMonitorFile.Schedule(
            id: focusId, weekdays: 1 << 5, startMinute: 4 * 60, endMinute: 3 * 60 + 45,
            stoppedDates: [], startTitle: "", startBody: ""
        )
        let files = try isolatedFiles()
        try files.writeTable(file([saturday]))
        let caps = RecordingCapRegistrar()

        ScheduleMonitorEvents.handleIntervalStart(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: FakeScheduleShieldStore(), files: files,
            poster: FakeSchedulePoster(), caps: caps, now: { self.local(2026, 10, 24, 4) }, calendar: calendar
        )

        let cap = try XCTUnwrap(caps.registered.first)
        XCTAssertEqual(caps.registered.count, 1)
        XCTAssertEqual(calendar.date(from: cap.intervalEnd), local(2026, 10, 24, 4).addingTimeInterval(24 * 60 * 60))
        XCTAssertFalse(cap.repeats)

        let ordinary = RecordingCapRegistrar()
        try files.writeTable(file([schedule()]))
        ScheduleMonitorEvents.handleIntervalStart(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: FakeScheduleShieldStore(), files: files,
            poster: FakeSchedulePoster(), caps: ordinary, now: { self.local(2026, 9, 28, 9) }, calendar: calendar
        )
        XCTAssertTrue(ordinary.registered.isEmpty)
    }

    /// Warsaw, 24 to 25 October 2026: B runs Saturday 04:00 to Sunday 03:15 (cap Sunday 03:00 by the
    /// 24-hour rule), A Saturday 05:00 to Sunday 04:45 (cap 04:00). Both caps share one activity.
    private func overlappingFallBack(bFirst: Bool) -> (file: ScheduleMonitorFile, aId: String, bCap: Date, aCap: Date) {
        let aId = "000000000000400080000000000000a2"
        let a = ScheduleMonitorFile.Schedule(
            id: aId, weekdays: 1 << 5, startMinute: 5 * 60, endMinute: 4 * 60 + 45, stoppedDates: [], startTitle: "", startBody: ""
        )
        let b = ScheduleMonitorFile.Schedule(
            id: focusId, weekdays: 1 << 5, startMinute: 4 * 60, endMinute: 3 * 60 + 15, stoppedDates: [], startTitle: "", startBody: ""
        )
        let day = 24 * 60 * 60.0
        return (file(bFirst ? [b, a] : [a, b]), aId, local(2026, 10, 24, 4).addingTimeInterval(day), local(2026, 10, 24, 5).addingTimeInterval(day))
    }

    func testOverlappingFallBackOccurrencesChainTheirCapsInEitherTableOrder() throws {
        for bFirst in [true, false] {
            let setup = overlappingFallBack(bFirst: bFirst)
            let files = try isolatedFiles()
            try files.writeTable(setup.file)
            let store = FakeScheduleShieldStore()
            let caps = RecordingCapRegistrar()

            ScheduleMonitorEvents.handleIntervalStart(
                activity: ScheduleMonitor.activityName(scheduleId: setup.aId), store: store, files: files,
                poster: FakeSchedulePoster(), caps: caps, now: { self.local(2026, 10, 24, 5) }, calendar: calendar
            )
            XCTAssertEqual(caps.registered.last.flatMap { calendar.date(from: $0.intervalEnd) }, setup.bCap, "bFirst \(bFirst)")

            // B's cap passes while A still runs: the shields stay and A's cap is registered next.
            ScheduleMonitorEvents.handleIntervalEnd(
                activity: ScheduleMonitor.capActivity, store: store, sessionStore: FakeScheduleShieldStore(), files: files,
                poster: FakeSchedulePoster(), caps: caps, now: { setup.bCap }, calendar: calendar
            )
            XCTAssertNotNil(store.applied, "bFirst \(bFirst)")
            XCTAssertEqual(caps.registered.last.flatMap { calendar.date(from: $0.intervalEnd) }, setup.aCap, "bFirst \(bFirst)")

            // A's cap ends the pause and registers nothing more.
            let before = caps.registered.count
            ScheduleMonitorEvents.handleIntervalEnd(
                activity: ScheduleMonitor.capActivity, store: store, sessionStore: FakeScheduleShieldStore(), files: files,
                poster: FakeSchedulePoster(), caps: caps, now: { setup.aCap }, calendar: calendar
            )
            XCTAssertNil(store.applied, "bFirst \(bFirst)")
            XCTAssertEqual(caps.registered.count, before, "bFirst \(bFirst)")
        }
    }

    func testThePublisherKeepsTheNearestCapOfOverlappingOccurrencesInEitherOrder() throws {
        for bFirst in [true, false] {
            let setup = overlappingFallBack(bFirst: bFirst)
            let publisher = IosScheduleMonitorPublisher(
                files: try isolatedFiles(), center: { FakeScheduleCenter() }, authorized: { true }, isCapable: true,
                storedMappings: { [] }, calendar: { self.calendar }, now: { self.local(2026, 10, 24, 12) }
            )

            let cap = try XCTUnwrap(publisher.cap(for: setup.file))

            XCTAssertEqual(calendar.date(from: cap.intervalEnd), setup.bCap, "bFirst \(bFirst)")
        }
    }

    // MARK: - Breaks (version 3)

    /// 2026-09-28 (a Monday): Focus runs 09:00-10:00 on the work set; a 5-minute break from 09:10 to 09:15.
    private func breakFile(
        _ schedules: [ScheduleMonitorFile.Schedule]? = nil,
        sets: [(id: String, domains: [String])]? = nil,
        breaks: [ScheduleMonitorFile.Break]? = nil,
        notices: Bool = false
    ) -> ScheduleMonitorFile {
        var table = setsFile(
            schedules ?? [plan(focusId, set: workSet)],
            sets: sets ?? [(workSet, ["work.example"]), (leisureSet, ["leisure.example"])]
        )
        table = ScheduleMonitorFile(
            version: table.version, schedules: table.schedules, running: table.running, domains: table.domains,
            applicationTokens: table.applicationTokens,
            notices: ScheduleMonitorFile.Notices(enabled: notices, endTitle: "Pause over", endBody: ""),
            sets: table.sets, breaks: breaks ?? [focusBreak()]
        )
        return table
    }

    private func focusBreak(
        id: String? = nil,
        from start: Date? = nil,
        minutes: Int = 5,
        over: Bool = false
    ) -> ScheduleMonitorFile.Break {
        let begin = start ?? local(2026, 9, 28, 9, 10)
        return ScheduleMonitorFile.Break(
            id: id ?? focusId, date: "2026-09-28",
            startEpoch: Int64(begin.timeIntervalSince1970),
            endEpoch: Int64(begin.timeIntervalSince1970) + Int64(minutes * 60), over: over
        )
    }

    private func armedCenter(deadline: Date?) -> FakeScheduleCenter {
        let center = FakeScheduleCenter()
        if let deadline {
            center.installed[ScheduleMonitor.breakActivity] = ScheduleBreakActivity.schedule(deadline: deadline, calendar: calendar)
        }
        return center
    }

    private func breakCallback(
        files: ScheduleMonitorFileStore?,
        store: FakeScheduleShieldStore,
        center: FakeScheduleCenter,
        at time: Date,
        session: FakeScheduleShieldStore = FakeScheduleShieldStore(),
        activity: DeviceActivityName? = nil
    ) {
        ScheduleMonitorEvents.handleBreakCallback(
            activity: activity, store: store, sessionStore: session, files: files, center: center, now: { time }, calendar: calendar
        )
    }

    private func scheduleStart(
        _ scheduleId: String,
        files: ScheduleMonitorFileStore,
        store: FakeScheduleShieldStore,
        center: FakeScheduleCenter,
        at time: Date
    ) {
        ScheduleMonitorEvents.handleIntervalStart(
            activity: ScheduleMonitor.activityName(scheduleId: scheduleId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: FakeSchedulePoster(), center: center, now: { time }, calendar: calendar
        )
    }

    func testTableVersionThreeKeepsBreaksAndAVersionTwoTableReadsAsNoBreak() throws {
        let files = try isolatedFiles()
        var older = setsFile([plan(focusId, set: workSet)], sets: [(workSet, ["work.example"])])
        older = ScheduleMonitorFile(
            version: ScheduleMonitor.setsFileVersion, schedules: older.schedules, running: [], domains: older.domains,
            applicationTokens: [], notices: older.notices, sets: older.sets
        )
        try files.writeSetsTable(older)
        XCTAssertEqual(files.readTable()?.version, 2)
        XCTAssertNil(files.readTable()?.breaks)

        let table = breakFile()
        try files.writeTable(table)
        XCTAssertEqual(files.readTable(), table)
        XCTAssertFalse(FileManager.default.fileExists(atPath: files.directoryURL.appendingPathComponent("table-v2.json").path))
    }

    func testTheBreakActivityIsRoutedApartAndItsCallbackNeverClears() throws {
        XCTAssertTrue(ScheduleMonitor.isScheduleActivity(ScheduleMonitor.breakActivity))
        XCTAssertNil(ScheduleMonitor.scheduleId(of: ScheduleMonitor.breakActivity))
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: PosatoWebDomains.domains(from: ["work.example"]), applications: [])

        breakCallback(files: try isolatedFiles(), store: store, center: armedCenter(deadline: nil), at: local(2026, 9, 28, 9, 15))
        breakCallback(files: nil, store: store, center: armedCenter(deadline: nil), at: local(2026, 9, 28, 9, 15))

        XCTAssertEqual(store.clears, 0)
        XCTAssertNotNil(store.applied)
    }

    func testTheNearestOpenDeadlineIsChosenAndOnlyARegistrationInsideAWindowCoversIt() {
        let early = focusBreak()
        let late = focusBreak(id: eveningId, from: local(2026, 9, 28, 9, 12), minutes: 10)
        let ended = focusBreak(id: "000000000000400080000000000000a3", from: local(2026, 9, 28, 9, 0), over: true)
        let table = breakFile(breaks: [late, early, ended])

        XCTAssertEqual(ScheduleBreakWindows.nearestDeadline(table, over: [], at: local(2026, 9, 28, 9, 11)), local(2026, 9, 28, 9, 15))
        XCTAssertEqual(ScheduleBreakWindows.nearestDeadline(table, over: [early.key], at: local(2026, 9, 28, 9, 11)), local(2026, 9, 28, 9, 22))
        XCTAssertNil(ScheduleBreakWindows.nearestDeadline(table, over: [], at: local(2026, 9, 28, 9, 22)))

        XCTAssertTrue(ScheduleBreakWindows.covered(early, armed: local(2026, 9, 28, 9, 15)))
        XCTAssertTrue(ScheduleBreakWindows.covered(late, armed: local(2026, 9, 28, 9, 15)))
        // A registration left from an earlier break, or none, covers nothing.
        XCTAssertFalse(ScheduleBreakWindows.covered(early, armed: local(2026, 9, 28, 9, 5)))
        XCTAssertFalse(ScheduleBreakWindows.covered(early, armed: nil))
    }

    func testTheShapeRoundTripsItsDeadline() {
        let deadline = local(2026, 9, 28, 9, 15)
        let schedule = ScheduleBreakActivity.schedule(deadline: deadline, calendar: calendar)
        XCTAssertFalse(schedule.repeats)
        XCTAssertEqual(ScheduleBreakActivity.deadline(of: schedule, calendar: calendar), deadline)
    }

    func testTheAppReleasesACoveredBreakAndKeepsWhatThePartHolds() throws {
        let files = try isolatedFiles()
        let store = FakeScheduleShieldStore()
        let center = armedCenter(deadline: nil)
        let time = local(2026, 9, 28, 9, 11)
        let publisher = IosScheduleMonitorPublisher(
            files: files, center: { center }, authorized: { true }, isCapable: true, storedMappings: { [] },
            scheduleStore: { store }, sessionStore: { FakeScheduleShieldStore() }, calendar: { self.calendar }, now: { time }
        )
        let occurrence = ScheduleMonitorOccurrence(scheduleId: focusId, date: "2026-09-28", start: local(2026, 9, 28, 9), end: local(2026, 9, 28, 10))
        try files.recordHeld(occurrence, domains: ["work.example"], tokens: [])
        try files.recordStarted(occurrence, at: local(2026, 9, 28, 9))
        try files.writeTable(breakFile())

        XCTAssertTrue(publisher.armBreak(deadlineEpochSeconds: Int64(local(2026, 9, 28, 9, 15).timeIntervalSince1970)))
        XCTAssertEqual(try applySchedule(publisher), .nothingToEnforce)
        XCTAssertNil(store.applied)
        XCTAssertEqual(publisher.coveredBreaks(), ["\(focusId):2026-09-28"])
        XCTAssertEqual(files.held(scheduleId: focusId, date: "2026-09-28")?.domains, ["work.example"])
        XCTAssertTrue(files.hasStarted(scheduleId: focusId, date: "2026-09-28"))
        XCTAssertEqual(files.heldDuringBreak(at: time).domains, ["work.example"])
    }

    func testAnEvaluationInTheBreaksLastMinuteKeepsItReleasedUntilTheDeadlineCallback() throws {
        let files = try isolatedFiles()
        let store = FakeScheduleShieldStore()
        let center = armedCenter(deadline: local(2026, 9, 28, 9, 15))
        let publisher = IosScheduleMonitorPublisher(
            files: files, center: { center }, authorized: { true }, isCapable: true, storedMappings: { [] },
            scheduleStore: { store }, sessionStore: { FakeScheduleShieldStore() }, calendar: { self.calendar },
            now: { self.local(2026, 9, 28, 9, 14, 30) }
        )
        try files.writeTable(breakFile())

        XCTAssertEqual(try applySchedule(publisher), .nothingToEnforce)
        XCTAssertNil(store.applied)
        XCTAssertEqual(publisher.coveredBreaks(), ["\(focusId):2026-09-28"])

        // The deadline callback alone, up to a minute early, ends the break.
        breakCallback(files: files, store: store, center: center, at: local(2026, 9, 28, 9, 14, 30))
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example"]))
    }

    func testAnUncoveredWindowReleasesNothing() throws {
        let files = try isolatedFiles()
        try files.writeTable(breakFile())
        let store = FakeScheduleShieldStore()

        scheduleStart(focusId, files: files, store: store, center: armedCenter(deadline: nil), at: local(2026, 9, 28, 9, 11))

        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example"]))
    }

    func testArmingThatFailsTakesNoBreak() throws {
        let files = try isolatedFiles()
        let center = FakeScheduleCenter()
        center.refusing = Set(ScheduleMonitor.breakActivities)
        let publisher = IosScheduleMonitorPublisher(
            files: files, center: { center }, authorized: { true }, isCapable: true, storedMappings: { [] },
            calendar: { self.calendar }, now: { self.local(2026, 9, 28, 9, 10) }
        )

        XCTAssertFalse(publisher.armBreak(deadlineEpochSeconds: Int64(local(2026, 9, 28, 9, 15).timeIntervalSince1970)))
        XCTAssertEqual(publisher.coveredBreaks(), [])
    }

    // MARK: - #236: no call that delivers a callback at once while the compose lock is held

    func testArmingABreakRegistersOutsideTheLockAndItsStartCallbackReleasesNothingYet() throws {
        let files = try isolatedFiles()
        let store = FakeScheduleShieldStore()
        let time = local(2026, 9, 28, 9, 10)
        let center = deliveringCenter(files: files, at: time)
        center.deliver = { activity in
            guard activity == ScheduleMonitor.breakActivity else { return }
            self.breakCallback(files: files, store: store, center: center, at: time)
        }
        let publisher = IosScheduleMonitorPublisher(
            files: files, center: { center }, authorized: { true }, isCapable: true, storedMappings: { [] },
            scheduleStore: { store }, sessionStore: { FakeScheduleShieldStore() }, calendar: { self.calendar }, now: { time }
        )
        try files.writeTable(breakFile(breaks: []))

        XCTAssertTrue(publisher.armBreak(deadlineEpochSeconds: Int64(local(2026, 9, 28, 9, 15).timeIntervalSince1970)))
        XCTAssertEqual(center.starts, [ScheduleMonitor.breakActivity])
        XCTAssertEqual(center.deliveredUnderLock, [], "the start callback waits for the compose lock")
        // The break is recorded only after arming, so its start callback keeps the part shielded.
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example"]))
    }

    func testRetiringBreaksStopsTheBreakActivityOutsideTheLock() throws {
        let files = try isolatedFiles()
        let store = FakeScheduleShieldStore()
        let center = armedCenter(deadline: local(2026, 9, 28, 9, 15))
        try files.writeTable(breakFile())
        // The 09:15 callback has fired and ended the first break before a second one reaches this phone.
        breakCallback(files: files, store: store, center: center, at: local(2026, 9, 28, 9, 15))
        let later = focusBreak(id: eveningId, from: local(2026, 9, 28, 9, 12), minutes: 10)
        let table = breakFile([plan(focusId, set: workSet), plan(eveningId, set: leisureSet)], breaks: [focusBreak(), later])
        try files.writeTable(table)
        center.refusing = Set(ScheduleMonitor.breakActivities)
        let time = local(2026, 9, 28, 9, 16)
        center.lockDirectory = files.directoryURL
        center.clock = { time }
        center.calendar = calendar
        center.deliver = { activity in
            guard activity == ScheduleMonitor.breakActivity else { return }
            self.breakCallback(files: files, store: store, center: center, at: time)
        }
        let publisher = IosScheduleMonitorPublisher(
            files: files, center: { center }, authorized: { true }, isCapable: true, storedMappings: { [] },
            scheduleStore: { store }, sessionStore: { FakeScheduleShieldStore() }, calendar: { self.calendar }, now: { time }
        )

        publisher.reconcile(table)

        XCTAssertTrue(center.stops.contains { $0.contains(ScheduleMonitor.breakActivity) })
        XCTAssertEqual(center.deliveredUnderLock, [], "the end callback waits for the compose lock")
        XCTAssertTrue(files.breaksOver().contains(later.key))
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example", "leisure.example"]))
    }

    func testTheBreakCallbackChainsTheNextDeadlineOutsideTheLockAndKeepsTheLaterBreak() throws {
        let files = try isolatedFiles()
        let store = FakeScheduleShieldStore()
        let time = local(2026, 9, 28, 9, 15)
        let center = deliveringCenter(files: files, at: time)
        center.installed[ScheduleMonitor.breakActivity] = ScheduleBreakActivity.schedule(deadline: time, calendar: calendar)
        let later = focusBreak(id: eveningId, from: local(2026, 9, 28, 9, 12), minutes: 10)
        try files.writeTable(breakFile([plan(focusId, set: workSet), plan(eveningId, set: leisureSet)], breaks: [focusBreak(), later]))
        center.deliver = { activity in
            guard ScheduleMonitor.isBreakActivity(activity) else { return }
            self.breakCallback(files: files, store: store, center: center, at: time, activity: activity)
        }

        breakCallback(files: files, store: store, center: center, at: time, activity: ScheduleMonitor.breakActivity)

        XCTAssertEqual(center.starts, [ScheduleMonitor.alternateBreakActivity])
        XCTAssertEqual(center.deliveredUnderLock, [], "the next deadline's start callback waits for the compose lock")
        XCTAssertEqual(ScheduleBreakActivity.armed(center: center, calendar: calendar), local(2026, 9, 28, 9, 22))
        XCTAssertEqual(files.breaksOver(), ["\(focusId):2026-09-28"])
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example"]), "Evening's break ends at 09:22")
    }

    /// #236, observed on the test iPhone: after a break activity's end callback returns, iOS deletes that one-shot
    /// name, and with it a deadline the callback chained under the same name, so the later break was shielded again
    /// seven minutes early. The chained deadline must survive the ending name's deletion.
    func testAChainedDeadlineSurvivesIOSDeletingTheBreakNameThatEnded() throws {
        let files = try isolatedFiles()
        let store = FakeScheduleShieldStore()
        let time = local(2026, 9, 28, 9, 15)
        let center = deliveringCenter(files: files, at: time)
        let ending = ScheduleMonitor.breakActivity
        center.installed[ending] = ScheduleBreakActivity.schedule(deadline: time, calendar: calendar)
        let later = focusBreak(id: eveningId, from: local(2026, 9, 28, 9, 12), minutes: 10)
        try files.writeTable(breakFile([plan(focusId, set: workSet), plan(eveningId, set: leisureSet)], breaks: [focusBreak(), later]))

        breakCallback(files: files, store: store, center: center, at: time, activity: ending)
        center.installed[ending] = nil

        XCTAssertFalse(center.starts.contains(ending), "the name that is ending is never registered again")
        XCTAssertEqual(ScheduleBreakActivity.armed(center: center, calendar: calendar), local(2026, 9, 28, 9, 22))
        // A later evaluation, such as a window callback, keeps Evening's break released until 09:22.
        breakCallback(files: files, store: store, center: center, at: local(2026, 9, 28, 9, 16))
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example"]))
    }

    func testARefusedChainLeavesABreakTheAppArmedMeanwhileRunning() throws {
        let files = try isolatedFiles()
        let store = FakeScheduleShieldStore()
        let time = local(2026, 9, 28, 9, 15)
        let center = deliveringCenter(files: files, at: time)
        center.installed[ScheduleMonitor.breakActivity] = ScheduleBreakActivity.schedule(deadline: time, calendar: calendar)
        let later = focusBreak(id: eveningId, from: local(2026, 9, 28, 9, 12), minutes: 10)
        try files.writeTable(breakFile([plan(focusId, set: workSet), plan(eveningId, set: leisureSet)], breaks: [focusBreak(), later]))
        center.refusing = Set(ScheduleMonitor.breakActivities)
        // The extension's chain to 09:22 is refused, and in that gap the app registers 09:22 itself.
        center.beforeNextStart = {
            center.installed[ScheduleMonitor.breakActivity] = ScheduleBreakActivity.schedule(
                deadline: self.local(2026, 9, 28, 9, 22), calendar: self.calendar
            )
        }

        breakCallback(files: files, store: store, center: center, at: time)

        XCTAssertFalse(files.breaksOver().contains(later.key), "the registered 09:22 deadline still returns Evening's break")
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example"]))
    }

    private func deliveringCenter(files: ScheduleMonitorFileStore, at time: Date) -> FakeScheduleCenter {
        let center = FakeScheduleCenter()
        center.lockDirectory = files.directoryURL
        center.clock = { time }
        center.calendar = calendar
        return center
    }

    func testTheBreakCallbackBeforeTheDeadlineChangesNothingAndAtTheDeadlineReappliesOnce() throws {
        let files = try isolatedFiles()
        try files.writeTable(breakFile())
        let store = FakeScheduleShieldStore()
        let center = armedCenter(deadline: local(2026, 9, 28, 9, 15))

        // The start callback of an interval that began in the past arrives right after registration.
        breakCallback(files: files, store: store, center: center, at: local(2026, 9, 28, 9, 10, 30))
        XCTAssertNil(store.applied)
        XCTAssertEqual(center.starts, [])
        XCTAssertEqual(center.stops, [])

        // Up to a minute early counts as the deadline.
        breakCallback(files: files, store: store, center: center, at: local(2026, 9, 28, 9, 14, 30))
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example"]))
        XCTAssertEqual(files.breaksOver(), ["\(focusId):2026-09-28"])

        // A clock set back afterwards never releases that break again.
        store.clearSchedule()
        scheduleStart(focusId, files: files, store: store, center: center, at: local(2026, 9, 28, 9, 11))
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example"]))
    }

    func testAnotherScheduleStartingDuringABreakRestrictsOnlyItsOwnItems() throws {
        let files = try isolatedFiles()
        try files.writeTable(breakFile([plan(focusId, set: workSet), plan(eveningId, set: leisureSet, start: 9 * 60 + 12, end: 11 * 60)]))
        let store = FakeScheduleShieldStore()

        scheduleStart(eveningId, files: files, store: store, center: armedCenter(deadline: local(2026, 9, 28, 9, 15)), at: local(2026, 9, 28, 9, 12))

        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["leisure.example"]))
    }

    func testAnOverlapEndingDuringABreakKeepsTheBrokenPartReleased() throws {
        let files = try isolatedFiles()
        try files.writeTable(breakFile(
            [plan(focusId, set: workSet, end: 11 * 60), plan(eveningId, set: leisureSet, start: 8 * 60, end: 9 * 60 + 12)],
            breaks: [focusBreak(), focusBreak(id: eveningId)]
        ))
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: PosatoWebDomains.domains(from: ["leisure.example"]), applications: [])

        ScheduleMonitorEvents.handleIntervalEnd(
            activity: ScheduleMonitor.activityName(scheduleId: eveningId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: FakeSchedulePoster(), center: armedCenter(deadline: local(2026, 9, 28, 9, 15)),
            now: { self.local(2026, 9, 28, 9, 12) }, calendar: calendar
        )

        XCTAssertNil(store.applied)
    }

    func testARestartCallbackDuringABreakDoesNotReapply() throws {
        let files = try isolatedFiles()
        try files.writeTable(breakFile())
        let store = FakeScheduleShieldStore()

        scheduleStart(focusId, files: files, store: store, center: armedCenter(deadline: local(2026, 9, 28, 9, 15)), at: local(2026, 9, 28, 9, 12))

        XCTAssertNil(store.applied)
    }

    func testTheDeadlineCallbackChainsToTheNextWindowAndAStartRightAfterKeepsItReleased() throws {
        let files = try isolatedFiles()
        let later = focusBreak(id: eveningId, from: local(2026, 9, 28, 9, 12), minutes: 10)
        try files.writeTable(breakFile(
            [plan(focusId, set: workSet), plan(eveningId, set: leisureSet)],
            breaks: [focusBreak(), later]
        ))
        let store = FakeScheduleShieldStore()
        let center = armedCenter(deadline: local(2026, 9, 28, 9, 15))

        breakCallback(files: files, store: store, center: center, at: local(2026, 9, 28, 9, 15))

        XCTAssertEqual(ScheduleBreakActivity.armed(center: center, calendar: calendar), local(2026, 9, 28, 9, 22))
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example"]))
        // The new registration's immediate start callback.
        breakCallback(files: files, store: store, center: center, at: local(2026, 9, 28, 9, 15, 5))
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example"]))
        XCTAssertEqual(center.starts, [ScheduleMonitor.alternateBreakActivity])
    }

    func testAFailedChainReappliesEveryPendingBreakAndNoLaterCallbackReleasesThem() throws {
        let files = try isolatedFiles()
        let later = focusBreak(id: eveningId, from: local(2026, 9, 28, 9, 12), minutes: 10)
        try files.writeTable(breakFile(
            [plan(focusId, set: workSet), plan(eveningId, set: leisureSet)],
            breaks: [focusBreak(), later]
        ))
        let store = FakeScheduleShieldStore()
        let center = armedCenter(deadline: local(2026, 9, 28, 9, 15))
        center.refusing = Set(ScheduleMonitor.breakActivities)

        breakCallback(files: files, store: store, center: center, at: local(2026, 9, 28, 9, 15))
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example", "leisure.example"]))
        XCTAssertEqual(files.breaksOver(), ["\(focusId):2026-09-28", "\(eveningId):2026-09-28"])

        store.clearSchedule()
        scheduleStart(focusId, files: files, store: store, center: center, at: local(2026, 9, 28, 9, 16))
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example", "leisure.example"]))
    }

    func testAnOccurrenceEndingBeforeTheDeadlineIsNotReshieldedAndSaysPauseOver() throws {
        let files = try isolatedFiles()
        try files.writeTable(breakFile(
            [plan(focusId, set: workSet, end: 9 * 60 + 13)], breaks: [focusBreak()], notices: true
        ))
        let store = FakeScheduleShieldStore()
        let poster = FakeSchedulePoster()
        let center = armedCenter(deadline: local(2026, 9, 28, 9, 15))

        ScheduleMonitorEvents.handleIntervalEnd(
            activity: ScheduleMonitor.activityName(scheduleId: focusId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: poster, center: center, now: { self.local(2026, 9, 28, 9, 13) }, calendar: calendar
        )
        XCTAssertEqual(poster.posted, [ScheduleMonitor.endNoticeIdentifier])

        breakCallback(files: files, store: store, center: center, at: local(2026, 9, 28, 9, 15, 30))
        XCTAssertNil(store.applied)
    }

    func testAPartStartingDuringABreakAdmitsOnlyWhatFitsBesideTheBrokenPartsHold() throws {
        let files = try isolatedFiles()
        let held = hosts("held", 1 ... 20)
        try files.writeTable(breakFile(
            [plan(focusId, set: workSet), plan(eveningId, set: leisureSet, start: 9 * 60 + 12, end: 11 * 60)],
            sets: [(workSet, held), (leisureSet, hosts("new", 1 ... 10))]
        ))
        try files.recordHeld(
            ScheduleMonitorOccurrence(scheduleId: focusId, date: "2026-09-28", start: local(2026, 9, 28, 9), end: local(2026, 9, 28, 10)),
            domains: held, tokens: []
        )
        let store = FakeScheduleShieldStore()

        scheduleStart(eveningId, files: files, store: store, center: armedCenter(deadline: local(2026, 9, 28, 9, 15)), at: local(2026, 9, 28, 9, 12))

        // Twenty held hosts cost 40 of the 50 web domains, so the new part takes five, and the return always fits.
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: hosts("new", 1 ... 5)))
        XCTAssertEqual(files.held(scheduleId: focusId, date: "2026-09-28")?.domains, held)
    }

    func testReconcileArmsTheNearestOpenDeadlineLeavesItAloneAndStopsItWhenNoBreakRemains() throws {
        let center = FakeScheduleCenter()
        var time = local(2026, 9, 28, 9, 11)
        let publisher = IosScheduleMonitorPublisher(
            files: try isolatedFiles(), center: { center }, authorized: { true }, isCapable: true, storedMappings: { [] },
            calendar: { self.calendar }, now: { time }
        )

        publisher.reconcile(breakFile())
        publisher.reconcile(breakFile())
        XCTAssertEqual(ScheduleBreakActivity.armed(center: center, calendar: calendar), local(2026, 9, 28, 9, 15))
        XCTAssertEqual(center.starts.filter { $0 == ScheduleMonitor.breakActivity }.count, 1)

        time = local(2026, 9, 28, 9, 13)
        publisher.reconcile(breakFile(breaks: [focusBreak(over: true)]))
        XCTAssertNil(center.installed[ScheduleMonitor.breakActivity])
    }

    // MARK: - Compose lock races and failed reconciliation (repairs R1 and R2)

    // The extension's callbacks run in another process; another thread contending for the same App Group file lock
    // stands for it. E2E cannot place a callback at these exact points. Every wait is bounded, so a deadlock fails.

    private func concurrently(_ group: DispatchGroup, _ work: @escaping () -> Void) {
        DispatchQueue.global().async(group: group, execute: work)
    }

    func testADeadlineCallbackWaitingWhileTheAppReleasesABreakKeepsItsShields() throws {
        let files = try isolatedFiles()
        try files.writeTable(breakFile())
        let store = FakeScheduleShieldStore()
        let center = armedCenter(deadline: local(2026, 9, 28, 9, 15))
        let publisher = IosScheduleMonitorPublisher(
            files: files, center: { center }, authorized: { true }, isCapable: true, storedMappings: { [] },
            scheduleStore: { store }, sessionStore: { FakeScheduleShieldStore() },
            calendar: { self.calendar }, now: { self.local(2026, 9, 28, 9, 13, 59) }
        )
        let callback = DispatchGroup()
        store.beforeClear = {
            self.concurrently(callback) {
                self.breakCallback(files: files, store: store, center: center, at: self.local(2026, 9, 28, 9, 14))
            }
            // Outside the lock the callback completes here; inside it, the callback waits until the app is done.
            _ = callback.wait(timeout: .now() + 0.5)
        }

        XCTAssertEqual(try applySchedule(publisher), .nothingToEnforce)

        XCTAssertEqual(callback.wait(timeout: .now() + 5), .success, "The deadline callback never got the lock")
        XCTAssertEqual(files.breaksOver(), ["\(focusId):2026-09-28"])
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example"]), "The app erased the return the callback applied")
    }

    func testADeadlineCallbackWaitingWhileAnOverlapEndsKeepsItsShields() throws {
        let files = try isolatedFiles()
        try files.writeTable(breakFile([plan(focusId, set: workSet), plan(eveningId, set: leisureSet, start: 8 * 60, end: 9 * 60 + 14)]))
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: PosatoWebDomains.domains(from: ["leisure.example"]), applications: [])
        let center = armedCenter(deadline: local(2026, 9, 28, 9, 15))
        let callback = DispatchGroup()
        store.beforeClear = {
            self.concurrently(callback) {
                self.breakCallback(files: files, store: store, center: center, at: self.local(2026, 9, 28, 9, 14))
            }
            _ = callback.wait(timeout: .now() + 0.5)
        }

        // The overlap's end, 30 seconds early, while Focus is on its break: nothing remains to pause.
        ScheduleMonitorEvents.handleIntervalEnd(
            activity: ScheduleMonitor.activityName(scheduleId: eveningId), store: store, sessionStore: FakeScheduleShieldStore(),
            files: files, poster: FakeSchedulePoster(), center: center,
            now: { self.local(2026, 9, 28, 9, 13, 30) }, calendar: calendar
        )

        XCTAssertEqual(callback.wait(timeout: .now() + 5), .success, "The deadline callback never got the lock")
        XCTAssertEqual(files.breaksOver(), ["\(focusId):2026-09-28"])
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example"]), "The end erased the return the callback applied")
    }

    func testAnOccurrencePublishedAndAppliedWhileAnotherEndsKeepsItsShields() throws {
        let files = try isolatedFiles()
        try files.writeTable(breakFile([plan(focusId, set: workSet)], breaks: [], notices: true))
        // Published by the app while Focus ends: Evening runs from 09:30 and so still runs at 10:00.
        let withEvening = breakFile(
            [plan(focusId, set: workSet), plan(eveningId, set: leisureSet, start: 9 * 60 + 30, end: 11 * 60)], breaks: [], notices: true
        )
        let end = local(2026, 9, 28, 10)
        let store = FakeScheduleShieldStore()
        store.applySchedule(domains: PosatoWebDomains.domains(from: ["work.example"]), applications: [])
        let poster = FakeSchedulePoster()

        // The app holds the lock, then publishes and applies Evening when released.
        let publishing = DispatchGroup()
        let holding = DispatchSemaphore(value: 0)
        let release = DispatchSemaphore(value: 0)
        concurrently(publishing) {
            files.withComposeLock {
                holding.signal()
                _ = release.wait(timeout: .now() + 5)
                try? files.writeTable(withEvening)
                let running = ScheduleMonitorRule.running(in: withEvening, at: end, calendar: self.calendar)
                ScheduleMonitorEvents.applyComposed(running: running, file: withEvening, files: files, store: store, sessionStore: nil)
            }
        }
        XCTAssertEqual(holding.wait(timeout: .now() + 5), .success)
        // An end that read the table without Evening and clears without the lock lets the app apply first.
        store.beforeClear = {
            release.signal()
            _ = publishing.wait(timeout: .now() + 5)
        }

        let ending = DispatchGroup()
        concurrently(ending) {
            ScheduleMonitorEvents.handleIntervalEnd(
                activity: ScheduleMonitor.activityName(scheduleId: self.focusId), store: store, sessionStore: FakeScheduleShieldStore(),
                files: files, poster: poster, now: { end }, calendar: self.calendar
            )
        }
        // An end that waits for the lock sees the app's table only once the app is done.
        _ = ending.wait(timeout: .now() + 0.5)
        release.signal()

        XCTAssertEqual(publishing.wait(timeout: .now() + 5), .success, "The app never published")
        XCTAssertEqual(ending.wait(timeout: .now() + 5), .success, "The end never got the lock")
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["leisure.example"]), "The end erased Evening's shields")
        XCTAssertEqual(poster.posted, [], "Pause over while Evening runs")
    }

    func testAFailedReconcileRetiresPendingBreaksSoAFiredRegistrationReleasesNothing() throws {
        let files = try isolatedFiles()
        let center = armedCenter(deadline: local(2026, 9, 28, 9, 15))
        let store = FakeScheduleShieldStore()
        try files.writeTable(breakFile())
        // The 09:15 callback has fired and ended the first break before a second one reaches this phone.
        breakCallback(files: files, store: store, center: center, at: local(2026, 9, 28, 9, 15))
        let later = focusBreak(id: eveningId, from: local(2026, 9, 28, 9, 12), minutes: 10)
        let table = breakFile([plan(focusId, set: workSet), plan(eveningId, set: leisureSet)], breaks: [focusBreak(), later])
        try files.writeTable(table)
        center.refusing = Set(ScheduleMonitor.breakActivities)
        let publisher = IosScheduleMonitorPublisher(
            files: files, center: { center }, authorized: { true }, isCapable: true, storedMappings: { [] },
            scheduleStore: { store }, sessionStore: { FakeScheduleShieldStore() },
            calendar: { self.calendar }, now: { self.local(2026, 9, 28, 9, 16) }
        )

        publisher.reconcile(table)

        XCTAssertTrue(files.breaksOver().contains(later.key), "The pending break was not retired on this phone")
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example", "leisure.example"]))
        XCTAssertEqual(publisher.coveredBreaks(), [], "A fired registration still covers the new window")
        XCTAssertEqual(try applySchedule(publisher), .applied)
        XCTAssertEqual(store.applied?.domains, PosatoWebDomains.domains(from: ["work.example", "leisure.example"]))
    }

    /// A receiving phone whose first arming fails has released nothing: it records nothing and arms on a later try.
    func testAFailedFirstArmingOnAReceivingPhoneRecordsNothingAndArmsLater() throws {
        let files = try isolatedFiles()
        let center = FakeScheduleCenter()
        center.refusing = Set(ScheduleMonitor.breakActivities)
        let store = FakeScheduleShieldStore()
        try files.writeTable(breakFile())
        let publisher = IosScheduleMonitorPublisher(
            files: files, center: { center }, authorized: { true }, isCapable: true, storedMappings: { [] },
            scheduleStore: { store }, sessionStore: { FakeScheduleShieldStore() },
            calendar: { self.calendar }, now: { self.local(2026, 9, 28, 9, 11) }
        )

        publisher.reconcile(breakFile())
        XCTAssertEqual(files.breaksOver(), [])
        XCTAssertEqual(publisher.coveredBreaks(), [])

        center.refusing = []
        publisher.reconcile(breakFile())
        XCTAssertEqual(publisher.coveredBreaks(), ["\(focusId):2026-09-28"])
    }
}

final class RecordingCapRegistrar: ScheduleCapRegistrar {
    var registered: [DeviceActivitySchedule] = []

    func register(cap: DeviceActivitySchedule) {
        registered.append(cap)
    }

}
