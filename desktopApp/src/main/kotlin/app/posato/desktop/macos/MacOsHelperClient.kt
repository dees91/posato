@file:Suppress("MagicNumber", "TooManyFunctions")

package app.posato.desktop.macos

import app.posato.desktop.update.UpdateCleanupCommands
import app.posato.feature.enforcement.DomainWindowPlan
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.EOFException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.nio.file.Path
import java.security.SecureRandom
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Parent-side client of the normal-user helper. [helperPath] defaults to the helper embedded in the
 * running packaged application. [launchPrefix] is a test-only parent process signed as the
 * application, which the maintainer-gated physical harness needs because the helper accepts only
 * a parent carrying the application identifier; production leaves it empty.
 */
internal class MacOsHelperClient(
    helperPath: Path? = null,
    private val launchPrefix: List<String> = emptyList(),
    private val maintenance: HelperMaintenance = processHelperMaintenance,
) : Closeable,
    MacHelperCommands,
    MacOsApplicationPicker,
    MacOsBrowserDomainCommands,
    MacOsApplicationCommands,
    MacStandingGrantCommands,
    UpdateCleanupCommands {
    private val helperPath: Path by lazy { helperPath ?: MacOsHelperSigningVerifier.installedHelperPath() }
    private val random = SecureRandom()
    private val readerExecutor = Executors.newSingleThreadExecutor()
    private val sessionIdentifier = randomIdentifier()

    @Volatile private var isClosed = false

    @Volatile private var activeSelectionProcess: Process? = null

    private var process: Process? = null
    private var input: BufferedInputStream? = null
    private var output: BufferedOutputStream? = null
    private var connectionIdentifier = ByteArray(MacOsHelperProtocol.IDENTIFIER_BYTES)
    private var nextSequence = 1
    private var pendingUnknownRequest: HelperMessage? = null

    @Synchronized
    override fun status(): HelperResult {
        return request(HelperOperation.Status)
    }

    @Synchronized
    override fun enable(): HelperResult {
        return request(HelperOperation.Enable)
    }

    @Synchronized
    fun repair(): HelperResult {
        return completeRepair(request(HelperOperation.Repair)) {
            reconcileUnknown()
        }
    }

    @Synchronized
    override fun configureBrowserDomains(
        domains: List<String>,
        sessionEndEpochMilliseconds: Long?,
        windows: List<DomainWindowPlan>,
        pageMinutes: Map<String, Int>,
    ): BrowserDomainConfigureResponse {
        if (domains.isNotEmpty() && maintenance.isBackstopEngaged) {
            return BrowserDomainConfigureResponse(HelperResult.maintenanceRefusal(), 0.toUShort())
        }
        val payload = BrowserDomainConfigurePayload(domains, sessionEndEpochMilliseconds, windows, pageMinutesFor(domains, pageMinutes))
            .encode()
        return configureRequest(payload)
    }

    /** Not an Apply: the helper swaps its listener's websites and nothing reaches the daemon (MACOS-025). */
    @Synchronized
    override fun replaceBrowserDomains(
        domains: List<String>,
        sessionEndEpochMilliseconds: Long?,
        windows: List<DomainWindowPlan>,
        pageMinutes: Map<String, Int>,
    ): BrowserDomainConfigureResponse {
        if (maintenance.isBackstopEngaged) {
            return BrowserDomainConfigureResponse(HelperResult.maintenanceRefusal(), 0.toUShort())
        }
        val payload = BrowserDomainConfigurePayload(domains, sessionEndEpochMilliseconds, windows, pageMinutesFor(domains, pageMinutes))
            .encode()
        return helperOnlyRequest(
            operation = HelperOperation.ReplaceBrowserDomains,
            payload = payload,
            decode = BrowserDomainConfigureResponse::decode,
            unknown = { BrowserDomainConfigureResponse(HelperResult.unknownOutcome(), 0.toUShort()) },
        )
    }

    @Synchronized
    override fun configureApplications(
        requirements: List<ByteArray>,
        sessionEndEpochMilliseconds: Long?,
    ): ApplicationEnforcementResponse {
        if (requirements.isNotEmpty() && maintenance.isBackstopEngaged) {
            return ApplicationEnforcementResponse(HelperResult.maintenanceRefusal(), 0)
        }
        val payload = ApplicationEnforcementPayload(requirements, sessionEndEpochMilliseconds).encode()
        return configureApplicationRequest(payload)
    }

    @Synchronized
    override fun apply(port: UShort): HelperResult {
        require(port > 0u)
        if (maintenance.isBackstopEngaged) {
            return HelperResult.maintenanceRefusal()
        }
        val payload = ByteBuffer.allocate(2)
            .order(ByteOrder.BIG_ENDIAN)
            .putShort(port.toShort())
            .array()
        return request(HelperOperation.Apply, payload)
    }

    @Synchronized
    override fun applyWithGrant(port: UShort): HelperResult {
        require(port > 0u)
        if (maintenance.isBackstopEngaged) {
            return HelperResult.maintenanceRefusal()
        }
        val payload = ByteBuffer.allocate(2)
            .order(ByteOrder.BIG_ENDIAN)
            .putShort(port.toShort())
            .array()
        return request(HelperOperation.ApplyWithGrant, payload)
    }

    @Synchronized
    override fun grantState(): HelperGrantState {
        if (pendingUnknownRequest != null) {
            return HelperGrantState.Unknown
        }
        return decodeGrantState(settledRequest(HelperOperation.Status, GRANT_STATUS_REQUEST))
    }

    @Synchronized
    override fun prepareGrant(): HelperResult {
        return settledResult(HelperOperation.PrepareGrant)
    }

    @Synchronized
    override fun grant(): HelperResult {
        return settledResult(HelperOperation.Grant)
    }

    @Synchronized
    override fun revokeGrant(): HelperResult {
        return settledResult(HelperOperation.RevokeGrant)
    }

    @Synchronized
    override fun restore(): HelperResult {
        return request(HelperOperation.Restore)
    }

    @Synchronized
    fun disable(): HelperResult {
        return request(HelperOperation.Disable)
    }

    @Synchronized
    override fun remove(): HelperRemovalAttempt {
        return removeAfterReconciling(
            pendingOperation = pendingUnknownRequest?.operation,
            reconcileEarlier = ::reconcileUnknown,
            sendRemove = { request(HelperOperation.Remove) },
        )
    }

    @Synchronized
    override fun selectApplications(): MacOsApplicationPickerResult {
        if (isClosed || pendingUnknownRequest != null) {
            return MacOsApplicationPickerResult.Failure
        }
        return try {
            ensureStarted()
            val sequence = takeSequence()
            activeSelectionProcess = checkNotNull(process)
            check(!isClosed)
            val requestIdentifier = randomIdentifier()
            val message = HelperMessage(
                kind = HelperMessageKind.Request,
                operation = HelperOperation.SelectApplications,
                sequence = sequence,
                deadlineMilliseconds = MacOsHelperProtocol.MAXIMUM_SELECTION_DEADLINE_MILLISECONDS,
                connectionIdentifier = connectionIdentifier,
                sessionIdentifier = sessionIdentifier,
                requestIdentifier = requestIdentifier,
                payload = byteArrayOf(),
            )
            write(message)
            val response = readWithDeadline(message.deadlineMilliseconds.toLong())
            check(response.kind == HelperMessageKind.Response)
            check(response.operation == message.operation)
            check(response.sequence == message.sequence)
            check(response.connectionIdentifier.contentEquals(connectionIdentifier))
            check(response.sessionIdentifier.contentEquals(sessionIdentifier))
            check(response.requestIdentifier.contentEquals(requestIdentifier))
            MacOsApplicationSelectionProtocol.decode(response.payload).also {
                terminateProcess()
            }
        } catch (_: Exception) {
            terminateProcess()
            MacOsApplicationPickerResult.Failure
        } finally {
            activeSelectionProcess = null
        }
    }

    @Synchronized
    override fun reconcileUnknown(): HelperResult {
        val pending = pendingUnknownRequest ?: return status()
        val result = request(
            operation = HelperOperation.Reconcile,
            payload = byteArrayOf(pending.operation.code) +
                MacOsHelperProtocol.canonicalInputDigest(pending.operation, pending.payload),
            requestIdentifier = pending.requestIdentifier,
        )
        if (result.concludesReconciliation()) {
            pendingUnknownRequest = null
        }
        return result
    }

    /**
     * Test-only crash simulation: kills the spawned helper without touching the launcher process.
     * A `pkill -f` pattern is unsafe here because the harness launcher command line itself embeds
     * the helper path, so this resolves the helper as the launcher's child instead of matching text.
     */
    fun destroySpawnedHelper() {
        val launcher = synchronized(this) { process } ?: return
        launcher.children().forEach { helper -> helper.destroyForcibly() }
    }

    override fun close() {
        isClosed = true
        activeSelectionProcess?.let { selectionProcess ->
            selectionProcess.destroy()
            if (!selectionProcess.waitFor(1, TimeUnit.SECONDS)) {
                selectionProcess.destroyForcibly()
            }
        }
        synchronized(this) {
            runCatching {
                if (process?.isAlive == true) {
                    request(HelperOperation.Restore)
                }
            }
            runCatching { output?.close() }
            runCatching { input?.close() }
            process?.destroy()
            readerExecutor.shutdownNow()
            output = null
            input = null
            process = null
        }
    }

    private fun configureApplicationRequest(payload: ByteArray): ApplicationEnforcementResponse {
        return helperOnlyRequest(
            operation = HelperOperation.ConfigureApplications,
            payload = payload,
            decode = ApplicationEnforcementResponse::decode,
            unknown = { ApplicationEnforcementResponse(HelperResult.unknownOutcome(), 0) },
        )
    }

    private fun configureRequest(payload: ByteArray): BrowserDomainConfigureResponse {
        return helperOnlyRequest(
            operation = HelperOperation.ConfigureBrowserDomains,
            payload = payload,
            decode = BrowserDomainConfigureResponse::decode,
            unknown = { BrowserDomainConfigureResponse(HelperResult.unknownOutcome(), 0.toUShort()) },
        )
    }

    private fun <T> helperOnlyRequest(
        operation: HelperOperation,
        payload: ByteArray,
        decode: (ByteArray) -> T,
        unknown: () -> T,
    ): T {
        check(pendingUnknownRequest == null)
        ensureStarted()
        val requestIdentifier = randomIdentifier()
        val message = HelperMessage(
            kind = HelperMessageKind.Request,
            operation = operation,
            sequence = takeSequence(),
            deadlineMilliseconds = MacOsHelperProtocol.MAXIMUM_CONFIGURE_DEADLINE_MILLISECONDS,
            connectionIdentifier = connectionIdentifier,
            sessionIdentifier = sessionIdentifier,
            requestIdentifier = requestIdentifier,
            payload = payload,
        )
        return try {
            write(message)
            val response = readWithDeadline(message.deadlineMilliseconds.toLong())
            check(response.kind == HelperMessageKind.Response)
            check(response.operation == message.operation)
            check(response.sequence == message.sequence)
            check(response.connectionIdentifier.contentEquals(connectionIdentifier))
            check(response.sessionIdentifier.contentEquals(sessionIdentifier))
            check(response.requestIdentifier.contentEquals(requestIdentifier))
            decode(response.payload)
        } catch (_: Exception) {
            terminateProcess(cancellation = message)
            unknown()
        }
    }

    private fun settledResult(operation: HelperOperation): HelperResult {
        if (pendingUnknownRequest != null) {
            return HelperResult.unknownOutcome()
        }
        val payload = settledRequest(operation, byteArrayOf()) ?: return HelperResult.unknownOutcome()
        return runCatching { HelperResult.decode(payload) }.getOrElse { HelperResult.unknownOutcome() }
    }

    /**
     * Grant requests and the grant-state Status are idempotent and settled by reading Status back, so
     * a lost reply never becomes a pending request that the next lifecycle call would reconcile.
     */
    private fun settledRequest(
        operation: HelperOperation,
        payload: ByteArray,
    ): ByteArray? {
        val message = runCatching {
            ensureStarted()
            HelperMessage(
                kind = HelperMessageKind.Request,
                operation = operation,
                sequence = takeSequence(),
                deadlineMilliseconds = MacOsHelperProtocol.MAXIMUM_LIFECYCLE_DEADLINE_MILLISECONDS,
                connectionIdentifier = connectionIdentifier,
                sessionIdentifier = sessionIdentifier,
                requestIdentifier = randomIdentifier(),
                payload = payload,
            )
        }.getOrNull() ?: return null
        return try {
            exchange(message).payload
        } catch (_: Exception) {
            terminateProcess(cancellation = message)
            null
        }
    }

    private fun exchange(message: HelperMessage): HelperMessage {
        write(message)
        val response = readWithDeadline(message.deadlineMilliseconds.toLong())
        check(response.kind == HelperMessageKind.Response)
        check(response.operation == message.operation)
        check(response.sequence == message.sequence)
        check(response.connectionIdentifier.contentEquals(connectionIdentifier))
        check(response.sessionIdentifier.contentEquals(sessionIdentifier))
        check(response.requestIdentifier.contentEquals(message.requestIdentifier))
        return response
    }

    private fun request(
        operation: HelperOperation,
        payload: ByteArray = byteArrayOf(),
        requestIdentifier: ByteArray = randomIdentifier(),
    ): HelperResult {
        if (shouldReconcileUnknownRequest(pendingUnknownRequest != null, operation)) {
            return reconcileUnknown()
        }
        check(pendingUnknownRequest == null || operation == HelperOperation.Reconcile)
        ensureStarted()
        val message = HelperMessage(
            kind = HelperMessageKind.Request,
            operation = operation,
            sequence = takeSequence(),
            deadlineMilliseconds = MacOsHelperProtocol.MAXIMUM_LIFECYCLE_DEADLINE_MILLISECONDS,
            connectionIdentifier = connectionIdentifier,
            sessionIdentifier = sessionIdentifier,
            requestIdentifier = requestIdentifier,
            payload = payload,
        )
        return try {
            HelperResult.decode(exchange(message).payload)
        } catch (_: Exception) {
            pendingUnknownRequest = retainPendingUnknownRequest(pendingUnknownRequest, message)
            terminateProcess(cancellation = message)
            HelperResult.unknownOutcome()
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun ensureStarted() {
        if (process?.isAlive == true) {
            return
        }
        check(!isClosed)
        check(maintenance.allowsSpawns)
        check(Files.isRegularFile(helperPath) && Files.isExecutable(helperPath))
        val verifiedHelper = MacOsHelperSigningVerifier.verify(helperPath)
        val builder = ProcessBuilder(launchPrefix + verifiedHelper.toString())
        builder.environment().clear()
        val started = maintenance.spawn { builder.start() }
        process = started
        input = BufferedInputStream(started.inputStream)
        output = BufferedOutputStream(started.outputStream)
        try {
            openConnection()
        } catch (error: Exception) {
            terminateProcess()
            throw error
        }
    }

    /**
     * ADR 0004 bounds one connection at 256 operations. Before a request would take the last
     * sequence, which stays free for its Cancel, the same helper process opens a new connection, so
     * the helper keeps the restrictions it holds, its proxy relay, and its lease. A renewal that
     * fails ends the process as a broken pipe does, and the request starts a new one.
     */
    private fun takeSequence(): Int {
        if (nextSequence >= MacOsHelperProtocol.MAXIMUM_OPERATIONS) {
            try {
                openConnection()
            } catch (_: Exception) {
                terminateProcess()
                ensureStarted()
            }
        }
        return nextSequence++
    }

    private fun openConnection() {
        val previous = connectionIdentifier
        connectionIdentifier = ByteArray(MacOsHelperProtocol.IDENTIFIER_BYTES)
        nextSequence = 1
        val requestIdentifier = randomIdentifier()
        write(
            HelperMessage(
                kind = HelperMessageKind.Hello,
                operation = HelperOperation.None,
                sequence = nextSequence++,
                deadlineMilliseconds = 5_000,
                connectionIdentifier = connectionIdentifier,
                sessionIdentifier = sessionIdentifier,
                requestIdentifier = requestIdentifier,
                payload = MacOsHelperProtocol.capabilityPayload(),
            ),
        )
        val welcome = readWithDeadline(5_000)
        check(welcome.kind == HelperMessageKind.Welcome)
        check(welcome.operation == HelperOperation.None)
        check(welcome.sequence == 1)
        check(welcome.sessionIdentifier.contentEquals(sessionIdentifier))
        check(welcome.requestIdentifier.contentEquals(requestIdentifier))
        check(MacOsHelperProtocol.supportsRequiredParentCapabilities(welcome.payload))
        connectionIdentifier = welcome.connectionIdentifier
        check(connectionIdentifier.any { it != 0.toByte() })
        check(!connectionIdentifier.contentEquals(previous))
    }

    private fun write(message: HelperMessage) {
        val encoded = MacOsHelperProtocol.encode(message)
        val stream = checkNotNull(output)
        val prefix = ByteBuffer.allocate(4)
            .order(ByteOrder.BIG_ENDIAN)
            .putInt(encoded.size)
            .array()
        stream.write(prefix)
        stream.write(encoded)
        stream.flush()
    }

    private fun read(): HelperMessage {
        val stream = checkNotNull(input)
        val prefix = stream.readNBytes(4)
        if (prefix.size != 4) {
            throw EOFException("Helper response ended")
        }
        val size = ByteBuffer.wrap(prefix).order(ByteOrder.BIG_ENDIAN).int
        require(size in 1..MacOsHelperProtocol.MAXIMUM_FRAME_BYTES)
        val encoded = stream.readNBytes(size)
        if (encoded.size != size) {
            throw EOFException("Helper response was incomplete")
        }
        return MacOsHelperProtocol.decode(encoded)
    }

    @Suppress("ThrowsCount")
    private fun readWithDeadline(timeoutMilliseconds: Long): HelperMessage {
        val future = readerExecutor.submit<HelperMessage> { read() }
        return try {
            future.get(timeoutMilliseconds, TimeUnit.MILLISECONDS)
        } catch (error: TimeoutException) {
            future.cancel(true)
            throw error
        } catch (error: InterruptedException) {
            Thread.currentThread().interrupt()
            future.cancel(true)
            throw IllegalStateException("Helper response was cancelled")
        } catch (error: ExecutionException) {
            throw IllegalStateException("Helper response failed", error)
        }
    }

    private fun terminateProcess(cancellation: HelperMessage? = null) {
        if (cancellation != null && nextSequence <= MacOsHelperProtocol.MAXIMUM_OPERATIONS) {
            runCatching {
                write(
                    HelperMessage(
                        kind = HelperMessageKind.Cancel,
                        operation = HelperOperation.None,
                        sequence = nextSequence++,
                        deadlineMilliseconds = 250,
                        connectionIdentifier = connectionIdentifier,
                        sessionIdentifier = sessionIdentifier,
                        requestIdentifier = cancellation.requestIdentifier,
                        payload = byteArrayOf(),
                    ),
                )
                process?.waitFor(250, TimeUnit.MILLISECONDS)
            }
        }
        runCatching { output?.close() }
        runCatching { input?.close() }
        if (process?.isAlive == true) {
            process?.destroyForcibly()
        }
        output = null
        input = null
        process = null
    }

    private fun randomIdentifier(): ByteArray {
        return ByteArray(MacOsHelperProtocol.IDENTIFIER_BYTES).also {
            random.nextBytes(it)
        }
    }
}

internal fun completeRepair(
    result: HelperResult,
    reconcile: () -> HelperResult,
): HelperResult = if (result.outcome == HelperResult.Outcome.UnknownOutcome) reconcile() else result

internal fun retainPendingUnknownRequest(
    pending: HelperMessage?,
    failed: HelperMessage,
): HelperMessage {
    if (pending != null) {
        return pending
    }
    if (failed.operation == HelperOperation.ApplyWithGrant) {
        return failed.copy(operation = HelperOperation.Apply)
    }
    return failed
}

internal fun shouldReconcileUnknownRequest(
    pendingUnknown: Boolean,
    operation: HelperOperation,
): Boolean {
    return pendingUnknown &&
        (operation == HelperOperation.Enable || operation == HelperOperation.Status || operation == HelperOperation.Remove)
}

internal fun reconcilesEarlierRequestBeforeRemoval(pendingOperation: HelperOperation): Boolean {
    return pendingOperation != HelperOperation.Remove
}

internal fun removeAfterReconciling(
    pendingOperation: HelperOperation?,
    reconcileEarlier: () -> HelperResult,
    sendRemove: () -> HelperResult,
): HelperRemovalAttempt {
    if (pendingOperation != null && reconcilesEarlierRequestBeforeRemoval(pendingOperation)) {
        val earlier = reconcileEarlier()
        if (!earlier.concludesReconciliation()) {
            return HelperRemovalAttempt(earlier, concernsRemove = false)
        }
    }
    return HelperRemovalAttempt(sendRemove(), concernsRemove = true)
}

internal enum class HelperGrantState { Unsupported, Off, On, Unknown }

/**
 * A daemon that knows the grant answers a flagged Status with one more byte, and only on success. A
 * five-byte invalid-input rejection comes from a daemon that predates it.
 */
internal fun decodeGrantState(payload: ByteArray?): HelperGrantState {
    if (payload == null || payload.size !in GRANT_STATUS_BYTES - 1..GRANT_STATUS_BYTES) {
        return HelperGrantState.Unknown
    }
    val result = runCatching { HelperResult.decode(payload.copyOf(GRANT_STATUS_BYTES - 1)) }.getOrNull()
    return when {
        result == null -> {
            HelperGrantState.Unknown
        }

        payload.size == GRANT_STATUS_BYTES && result.outcome == HelperResult.Outcome.Success -> {
            if (payload.last().toInt() and GRANTED_BIT != 0) HelperGrantState.On else HelperGrantState.Off
        }

        payload.size == GRANT_STATUS_BYTES - 1 && result.failure == HelperResult.Failure.InvalidInput -> {
            HelperGrantState.Unsupported
        }

        else -> {
            HelperGrantState.Unknown
        }
    }
}

private const val GRANT_STATUS_BYTES: Int = 6
private val GRANT_STATUS_REQUEST: ByteArray = byteArrayOf(1)
private const val GRANTED_BIT: Int = 2

internal data class HelperRemovalAttempt(
    val result: HelperResult,
    val concernsRemove: Boolean,
)

/**
 * Only a reply that still says nothing about the original request keeps it pending: a lost reply and
 * the registered-but-unlaunchable setup tuple. Every other answer, including a daemon recovery
 * response for an apply or restore, is conclusive and releases the request.
 */
internal fun HelperResult.concludesReconciliation(): Boolean {
    return when (outcome) {
        HelperResult.Outcome.UnknownOutcome -> false
        HelperResult.Outcome.ActionRequired -> !isUnlaunchableRegistration()
        HelperResult.Outcome.Success, HelperResult.Outcome.Conflict, HelperResult.Outcome.Failure -> true
    }
}

internal fun HelperResult.isUnlaunchableRegistration(): Boolean {
    return outcome == HelperResult.Outcome.ActionRequired &&
        serviceState == HelperResult.State.RecoveryRequired &&
        ownershipPhase == HelperResult.Phase.RecoveryRequired &&
        requiredAction == HelperResult.RequiredAction.ManualRecovery &&
        failure == HelperResult.Failure.Lifecycle
}

internal data class HelperResult(
    val outcome: Outcome,
    val serviceState: State,
    val ownershipPhase: Phase,
    val requiredAction: RequiredAction,
    val failure: Failure,
) {
    internal enum class Outcome { Success, Conflict, ActionRequired, UnknownOutcome, Failure }

    internal enum class State { NotRegistered, ApprovalRequired, Ready, UnavailableOrIncompatible, RecoveryRequired }

    internal enum class Phase { Idle, Prepared, Applied, RestorePending, RecoveryRequired }

    internal enum class RequiredAction {
        None,
        BackgroundApproval,
        AdministratorAuthentication,
        RuleRepair,
        ProxyRecovery,
        ManualRecovery,
        Incompatible,
    }

    internal enum class Failure {
        None,
        InvalidInput,
        Unavailable,
        Permission,
        Timeout,
        Integrity,
        Storage,
        Ipc,
        Lifecycle,
        Cancelled,
        StandingGrantUnavailable,
    }

    companion object {
        fun maintenanceRefusal(): HelperResult {
            return HelperResult(
                outcome = Outcome.Failure,
                serviceState = State.UnavailableOrIncompatible,
                ownershipPhase = Phase.Idle,
                requiredAction = RequiredAction.None,
                failure = Failure.Unavailable,
            )
        }

        fun unknownOutcome(): HelperResult {
            return HelperResult(
                outcome = Outcome.UnknownOutcome,
                serviceState = State.RecoveryRequired,
                ownershipPhase = Phase.RecoveryRequired,
                requiredAction = RequiredAction.ProxyRecovery,
                failure = Failure.Timeout,
            )
        }

        fun decode(payload: ByteArray): HelperResult {
            require(payload.size == 5)
            return HelperResult(
                outcome = Outcome.entries.value(payload[0]),
                serviceState = State.entries.value(payload[1]),
                ownershipPhase = Phase.entries.value(payload[2]),
                requiredAction = RequiredAction.entries.value(payload[3], zeroBased = true),
                failure = Failure.entries.value(payload[4], zeroBased = true),
            )
        }

        private fun <T> List<T>.value(
            code: Byte,
            zeroBased: Boolean = false,
        ): T {
            val index = code.toInt() - if (zeroBased) 0 else 1
            require(index in indices)
            return this[index]
        }
    }
}

/** Only the page minutes the helper accepts: a held website's, 0 to 120; anything else would refuse the whole frame. */
private fun pageMinutesFor(
    domains: List<String>,
    pageMinutes: Map<String, Int>,
): Map<String, Int> {
    return pageMinutes.filter { (domain, minutes) -> domain in domains && minutes in 0..BrowserDomainConfigureLimits.MAXIMUM_PAGE_MINUTES }
}
