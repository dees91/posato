import CloudKit
import Foundation

private final class InflightOperation: @unchecked Sendable {
    private let lock = NSLock()
    private var current: CKDatabaseOperation?

    func set(_ operation: CKDatabaseOperation?) {
        lock.lock()
        defer { lock.unlock() }
        current = operation
    }

    func cancel() {
        lock.lock()
        let operation = current
        lock.unlock()
        operation?.cancel()
    }
}

private final class MailboxBox<Value>: @unchecked Sendable {
    private let lock = NSLock()
    private var value: Value

    init(_ value: Value) {
        self.value = value
    }

    func set(_ value: Value) {
        lock.lock()
        defer { lock.unlock() }
        self.value = value
    }

    func get() -> Value {
        lock.lock()
        defer { lock.unlock() }
        return value
    }
}

private final class MailboxChangesCollector: @unchecked Sendable {
    private let lock = NSLock()
    private var changed: [CKRecord] = []
    private var deleted: [String] = []
    private var latestToken: CKServerChangeToken?
    private var moreComing = false
    private var failure: NSError?

    func recordChanged(_ result: Result<CKRecord, Error>) {
        lock.lock()
        defer { lock.unlock() }
        switch result {
        case .success(let record):
            changed.append(record)
        case .failure(let error):
            if failure == nil {
                failure = error as NSError
            }
        }
    }

    func recordDeleted(_ recordName: String) {
        lock.lock()
        defer { lock.unlock() }
        deleted.append(recordName)
    }

    func zoneToken(_ token: CKServerChangeToken, moreComing more: Bool) {
        lock.lock()
        defer { lock.unlock() }
        latestToken = token
        moreComing = more
    }

    func zoneFailure(_ error: Error) {
        lock.lock()
        defer { lock.unlock() }
        failure = error as NSError
    }

    func operationFailure(_ error: Error) {
        lock.lock()
        defer { lock.unlock() }
        if failure == nil {
            failure = error as NSError
        }
    }

    func drain() -> MailboxChangesResult {
        lock.lock()
        defer { lock.unlock() }
        if let error = failure {
            if MailboxErrorMapper.isZoneAbsent(error) {
                return .zoneMissing
            }
            return .failed(error)
        }
        guard let token = latestToken,
            let archived = MailboxRecordCodec.archiveToken(token)
        else {
            return .failed(NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue))
        }
        return .fetched(
            MailboxChanges(
                changed: changed,
                deletedNames: deleted,
                tokenData: archived,
                moreComing: moreComing
            )
        )
    }
}

/// Live `CloudKitMailboxBackend` over the account's private database. Each
/// call runs one `CKOperation` under the 30-second budget; a timeout or an
/// explicit `cancelInflight` cancels the operation and reports an
/// unclassified failure, which the provider maps to `unknown-outcome`.
final class CloudKitMailboxLiveBackend: CloudKitMailboxBackend {
    private let database: CKDatabase
    private let inflight = InflightOperation()

    init(
        database: CKDatabase? = nil,
        containerIdentifier: String = MailboxCloudLimits.containerIdentifier
    ) {
        if let database {
            self.database = database
        } else {
            self.database = CKContainer(identifier: containerIdentifier).privateCloudDatabase
        }
    }

    func cancelInflight() {
        inflight.cancel()
    }

    func fetchZone(zoneID: CKRecordZone.ID, timeout: TimeInterval) -> MailboxZoneLookup {
        guard timeout > 0 else {
            return .failed(NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue))
        }
        let box = MailboxBox<MailboxZoneLookup?>(nil)
        let done = DispatchSemaphore(value: 0)
        let operation = CKFetchRecordZonesOperation(recordZoneIDs: [zoneID])
        operation.perRecordZoneResultBlock = { _, result in
            switch result {
            case .success:
                box.set(.found)
            case .failure(let error):
                box.set(self.mapZoneLookup(error as NSError))
            }
        }
        operation.fetchRecordZonesResultBlock = { result in
            if case .failure(let error) = result, box.get() == nil {
                box.set(self.mapZoneLookup(error as NSError))
            }
            done.signal()
        }
        return run(
            operation,
            timeout: timeout,
            done: done,
            onTimeout: .failed(Self.timeoutFault())
        ) {
            box.get() ?? .failed(NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue))
        }
    }

    func saveZone(zoneID: CKRecordZone.ID, timeout: TimeInterval) -> NSError? {
        guard timeout > 0 else {
            return NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue)
        }
        let box = MailboxBox<NSError?>(NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue))
        let done = DispatchSemaphore(value: 0)
        let operation = CKModifyRecordZonesOperation(
            recordZonesToSave: [CKRecordZone(zoneID: zoneID)],
            recordZoneIDsToDelete: nil
        )
        operation.modifyRecordZonesResultBlock = { result in
            switch result {
            case .success:
                box.set(nil)
            case .failure(let error):
                box.set(error as NSError)
            }
            done.signal()
        }
        return run(
            operation,
            timeout: timeout,
            done: done,
            onTimeout: Self.timeoutFault()
        ) {
            box.get()
        }
    }

    func saveZoneSubscription(
        zoneID: CKRecordZone.ID,
        subscriptionID: CKSubscription.ID,
        timeout: TimeInterval
    ) -> NSError? {
        guard timeout > 0 else {
            return Self.timeoutFault()
        }
        let box = MailboxBox<NSError?>(Self.timeoutFault())
        let done = DispatchSemaphore(value: 0)
        let subscription = CKRecordZoneSubscription(zoneID: zoneID, subscriptionID: subscriptionID)
        let notificationInfo = CKSubscription.NotificationInfo()
        notificationInfo.shouldSendContentAvailable = true
        subscription.notificationInfo = notificationInfo
        let operation = CKModifySubscriptionsOperation(subscriptionsToSave: [subscription], subscriptionIDsToDelete: nil)
        operation.modifySubscriptionsResultBlock = { result in
            switch result {
            case .success:
                box.set(nil)
            case .failure(let error):
                box.set(error as NSError)
            }
            done.signal()
        }
        return run(operation, timeout: timeout, done: done, onTimeout: Self.timeoutFault()) {
            box.get()
        }
    }

    func fetchRecord(id: CKRecord.ID, timeout: TimeInterval) -> MailboxRecordLookup {
        guard timeout > 0 else {
            return .failed(NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue))
        }
        let box = MailboxBox<MailboxRecordLookup?>(nil)
        let done = DispatchSemaphore(value: 0)
        let operation = CKFetchRecordsOperation(recordIDs: [id])
        operation.perRecordResultBlock = { _, result in
            switch result {
            case .success(let record):
                box.set(.found(record))
            case .failure(let error):
                box.set(self.mapRecordLookup(error as NSError))
            }
        }
        operation.fetchRecordsResultBlock = { result in
            if case .failure(let error) = result, box.get() == nil {
                box.set(self.mapRecordLookup(error as NSError))
            }
            done.signal()
        }
        return run(
            operation,
            timeout: timeout,
            done: done,
            onTimeout: .failed(Self.timeoutFault())
        ) {
            box.get() ?? .failed(NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue))
        }
    }

    func fetchExisting(ids: [CKRecord.ID], timeout: TimeInterval) -> MailboxExistence {
        guard timeout > 0 else {
            return .failed(NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue))
        }
        let names = MailboxBox<Set<String>>([])
        let failure = MailboxBox<MailboxExistence?>(nil)
        let done = DispatchSemaphore(value: 0)
        let operation = CKFetchRecordsOperation(recordIDs: ids)
        operation.desiredKeys = []
        operation.perRecordResultBlock = { id, result in
            switch result {
            case .success:
                names.set(names.get().union([id.recordName]))
            case .failure(let error):
                let unwrapped = MailboxErrorMapper.unwrapSinglePartial(error as NSError)
                if MailboxErrorMapper.isUnknownItem(unwrapped) {
                    break
                }
                if failure.get() == nil {
                    failure.set(MailboxErrorMapper.isZoneAbsent(unwrapped) ? .zoneMissing : .failed(error as NSError))
                }
            }
        }
        operation.fetchRecordsResultBlock = { result in
            // A partial failure of only missing records is the expected answer.
            if case .failure(let error) = result, failure.get() == nil {
                let nsError = error as NSError
                if MailboxErrorMapper.isZoneAbsent(nsError) {
                    failure.set(.zoneMissing)
                } else if MailboxErrorMapper.recordDelete(from: nsError) != nil {
                    failure.set(.failed(nsError))
                }
            }
            done.signal()
        }
        return run(
            operation,
            timeout: timeout,
            done: done,
            onTimeout: .failed(Self.timeoutFault())
        ) {
            failure.get() ?? .names(names.get())
        }
    }

    func saveRecordIfAbsent(_ record: CKRecord, timeout: TimeInterval) -> MailboxRecordSave {
        guard timeout > 0 else {
            return .failed(NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue))
        }
        let box = MailboxBox(MailboxRecordSave.failed(NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue)))
        let done = DispatchSemaphore(value: 0)
        let operation = CKModifyRecordsOperation(recordsToSave: [record], recordIDsToDelete: nil)
        operation.savePolicy = .ifServerRecordUnchanged
        operation.modifyRecordsResultBlock = { result in
            switch result {
            case .success:
                box.set(.saved)
            case .failure(let error):
                box.set(self.mapRecordSave(error as NSError))
            }
            done.signal()
        }
        return run(
            operation,
            timeout: timeout,
            done: done,
            onTimeout: .failed(Self.timeoutFault())
        ) {
            box.get()
        }
    }

    func fetchChanges(zoneID: CKRecordZone.ID, tokenData: Data?, timeout: TimeInterval) -> MailboxChangesResult {
        return fetchChangePage(zoneID: zoneID, tokenData: tokenData, timeout: timeout, shape: .applying)
    }

    func enumerateChanges(zoneID: CKRecordZone.ID, tokenData: Data?, timeout: TimeInterval) -> MailboxEnumerationResult {
        return MailboxEnumerationResult(
            fetchChangePage(zoneID: zoneID, tokenData: tokenData, timeout: timeout, shape: .enumerating)
        )
    }

    /// Applying reads up to 100 changes per page with every field; the replica
    /// applies the page all or nothing with its one token (ADR 0007 amendment
    /// of 2026-12-07). Enumerating asks for many changes per page and no
    /// fields: the removal and sweep traversals read only names and types.
    private enum ChangePageShape {
        case applying
        case enumerating
    }

    private func fetchChangePage(
        zoneID: CKRecordZone.ID,
        tokenData: Data?,
        timeout: TimeInterval,
        shape: ChangePageShape
    ) -> MailboxChangesResult {
        guard timeout > 0 else {
            return .failed(NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue))
        }
        let token: CKServerChangeToken?
        if let tokenData, !tokenData.isEmpty {
            guard let unarchived = MailboxRecordCodec.unarchiveToken(tokenData) else {
                return .invalidCursor
            }
            token = unarchived
        } else {
            token = nil
        }
        let collector = MailboxChangesCollector()
        let done = DispatchSemaphore(value: 0)
        let configuration = CKFetchRecordZoneChangesOperation.ZoneConfiguration()
        configuration.previousServerChangeToken = token
        switch shape {
        case .applying:
            configuration.resultsLimit = MailboxCloudLimits.applyingResultsLimit
        case .enumerating:
            configuration.resultsLimit = MailboxCloudLimits.enumerationResultsLimit
            configuration.desiredKeys = []
        }
        let operation = CKFetchRecordZoneChangesOperation(
            recordZoneIDs: [zoneID],
            configurationsByRecordZoneID: [zoneID: configuration]
        )
        operation.fetchAllChanges = false
        operation.recordWasChangedBlock = { _, result in
            collector.recordChanged(result)
        }
        operation.recordWithIDWasDeletedBlock = { recordID, _ in
            collector.recordDeleted(recordID.recordName)
        }
        operation.recordZoneChangeTokensUpdatedBlock = { _, updated, _ in
            if let updated {
                collector.zoneToken(updated, moreComing: false)
            }
        }
        operation.recordZoneFetchResultBlock = { _, result in
            switch result {
            case .success(let (serverToken, _, more)):
                collector.zoneToken(serverToken, moreComing: more)
            case .failure(let error):
                collector.zoneFailure(error)
            }
        }
        operation.fetchRecordZoneChangesResultBlock = { result in
            if case .failure(let error) = result {
                collector.operationFailure(error)
            }
            done.signal()
        }
        return run(
            operation,
            timeout: timeout,
            done: done,
            onTimeout: .failed(Self.timeoutFault())
        ) {
            collector.drain()
        }
    }

    /// Delete-operation factory: non-atomic so one unknown item or
    /// per-item failure never rolls back the rest of the batch. The
    /// whole-operation result comes from `MailboxErrorMapper.recordDelete`.
    static func makeDeleteOperation(ids: [CKRecord.ID]) -> CKModifyRecordsOperation {
        let operation = CKModifyRecordsOperation(recordsToSave: nil, recordIDsToDelete: ids)
        operation.isAtomic = false
        return operation
    }

    func deleteRecords(ids: [CKRecord.ID], timeout: TimeInterval) -> NSError? {
        guard timeout > 0, !ids.isEmpty else {
            return ids.isEmpty ? nil : NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue)
        }
        let box = MailboxBox<NSError?>(NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue))
        let done = DispatchSemaphore(value: 0)
        let operation = Self.makeDeleteOperation(ids: ids)
        operation.modifyRecordsResultBlock = { result in
            switch result {
            case .success:
                box.set(nil)
            case .failure(let error):
                box.set(MailboxErrorMapper.recordDelete(from: error as NSError))
            }
            done.signal()
        }
        return run(
            operation,
            timeout: timeout,
            done: done,
            onTimeout: Self.timeoutFault()
        ) {
            box.get()
        }
    }

    /// A timeout cancels the operation and reports the explicit failure
    /// instead of reading partial callback state: progress callbacks may
    /// already have stored a token, which must never surface as a caught-up
    /// page for a fetch that never completed.
    private func run<T>(
        _ operation: CKDatabaseOperation,
        timeout: TimeInterval,
        done: DispatchSemaphore,
        onTimeout: T,
        produce: () -> T
    ) -> T {
        inflight.set(operation)
        defer { inflight.set(nil) }
        database.add(operation)
        if done.wait(timeout: .now() + timeout) == .timedOut {
            operation.cancel()
            return onTimeout
        }
        return produce()
    }

    private static func timeoutFault() -> NSError {
        return NSError(domain: CKError.errorDomain, code: CKError.internalError.rawValue)
    }

    private func mapZoneLookup(_ error: NSError) -> MailboxZoneLookup {
        if MailboxErrorMapper.isZoneAbsent(error) {
            return .missing
        }
        return .failed(error)
    }

    private func mapRecordLookup(_ error: NSError) -> MailboxRecordLookup {
        let unwrapped = MailboxErrorMapper.unwrapSinglePartial(error)
        if MailboxErrorMapper.isZoneAbsent(unwrapped) {
            return .zoneMissing
        }
        if MailboxErrorMapper.isUnknownItem(unwrapped) {
            return .missing
        }
        return .failed(error)
    }

    private func mapRecordSave(_ error: NSError) -> MailboxRecordSave {
        if MailboxErrorMapper.isServerRecordChanged(error) {
            return .conflicted
        }
        return .failed(error)
    }
}

/// Defers `CloudKitMailboxLiveBackend` construction until the first mailbox
/// call. Resolving the CloudKit container traps in processes without the
/// container entitlement such as the Swift test host, so production wires
/// this wrapper at startup and the live backend is built only after the
/// explicit sync action reaches it.
final class DeferredCloudKitMailboxBackend: CloudKitMailboxBackend {
    private let make: () -> any CloudKitMailboxBackend
    private let lock = NSLock()
    private var live: (any CloudKitMailboxBackend)?

    init(make: @escaping () -> any CloudKitMailboxBackend) {
        self.make = make
    }

    func fetchZone(zoneID: CKRecordZone.ID, timeout: TimeInterval) -> MailboxZoneLookup {
        return backend().fetchZone(zoneID: zoneID, timeout: timeout)
    }

    func saveZone(zoneID: CKRecordZone.ID, timeout: TimeInterval) -> NSError? {
        return backend().saveZone(zoneID: zoneID, timeout: timeout)
    }

    func saveZoneSubscription(
        zoneID: CKRecordZone.ID,
        subscriptionID: CKSubscription.ID,
        timeout: TimeInterval
    ) -> NSError? {
        return backend().saveZoneSubscription(zoneID: zoneID, subscriptionID: subscriptionID, timeout: timeout)
    }

    func fetchRecord(id: CKRecord.ID, timeout: TimeInterval) -> MailboxRecordLookup {
        return backend().fetchRecord(id: id, timeout: timeout)
    }

    func fetchExisting(ids: [CKRecord.ID], timeout: TimeInterval) -> MailboxExistence {
        return backend().fetchExisting(ids: ids, timeout: timeout)
    }

    func saveRecordIfAbsent(_ record: CKRecord, timeout: TimeInterval) -> MailboxRecordSave {
        return backend().saveRecordIfAbsent(record, timeout: timeout)
    }

    func fetchChanges(zoneID: CKRecordZone.ID, tokenData: Data?, timeout: TimeInterval) -> MailboxChangesResult {
        return backend().fetchChanges(zoneID: zoneID, tokenData: tokenData, timeout: timeout)
    }

    func enumerateChanges(zoneID: CKRecordZone.ID, tokenData: Data?, timeout: TimeInterval) -> MailboxEnumerationResult {
        return backend().enumerateChanges(zoneID: zoneID, tokenData: tokenData, timeout: timeout)
    }

    func deleteRecords(ids: [CKRecord.ID], timeout: TimeInterval) -> NSError? {
        return backend().deleteRecords(ids: ids, timeout: timeout)
    }

    func cancelInflight() {
        lock.lock()
        let backend = live
        lock.unlock()
        backend?.cancelInflight()
    }

    private func backend() -> any CloudKitMailboxBackend {
        lock.lock()
        defer { lock.unlock() }
        if let live {
            return live
        }
        let backend = make()
        live = backend
        return backend
    }
}
