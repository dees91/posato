package app.posato.feature.targets.ui

import androidx.lifecycle.viewModelScope
import app.posato.feature.targets.data.LocalApplicationMappingId
import app.posato.feature.targets.data.LocalApplicationMappingsLoadResult
import app.posato.feature.targets.data.LocalApplicationRemovalResult
import app.posato.feature.targets.data.LocalApplicationSelectionResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal fun TargetsViewModel.retryApplicationMappings() {
    val state = applicationMappingsState.value
    if (state.isLoading || state.mutation != null) {
        return
    }
    applicationMappingsState.update { current -> current.copy(isLoading = true, failure = null) }
    applicationMappingRefreshRequests.tryEmit(Unit)
}

internal fun TargetsViewModel.chooseApplications() {
    if (!currentState.canChooseApplications()) {
        return
    }
    applicationMappingsState.update { state ->
        state.copy(failure = null, mutation = ApplicationMappingMutation.CHOOSE, failedMutation = null, failedMapping = null)
    }
    viewModelScope.launch {
        try {
            when (val result = applicationMappings.chooseApplications(choiceSet)) {
                is LocalApplicationSelectionResult.Success -> {
                    applicationMappingsState.update { state -> state.copy(snapshot = result.snapshot, failure = null, mutation = null) }
                    if (result.snapshot.mappings.isNotEmpty()) {
                        activateApplicationPolicy()
                    }
                }

                LocalApplicationSelectionResult.Cancelled -> {}

                is LocalApplicationSelectionResult.AccessChanged -> {
                    applicationMappingsState.update { state ->
                        state.copy(snapshot = result.snapshot, access = result.access, failure = null)
                    }
                }

                LocalApplicationSelectionResult.Unavailable -> {
                    applicationMappingsState.update { state ->
                        state.copy(isAvailable = false)
                    }
                }

                is LocalApplicationSelectionResult.Rejected -> {
                    applicationMappingsState.update { state ->
                        state.copy(failure = result.reason.toUiFailure())
                    }
                }

                is LocalApplicationSelectionResult.Failure -> {
                    applicationMappingsState.update { state ->
                        state.copy(failure = result.reason.toUiFailure())
                    }
                }
            }
        } catch (cancellationException: CancellationException) {
            throw cancellationException
        } catch (_: Exception) {
            applicationMappingsState.update { state -> state.copy(failure = ApplicationMappingFailure.PICKER_FAILED) }
        } finally {
            applicationMappingsState.update { state -> state.settled(ApplicationMappingMutation.CHOOSE, null) }
        }
    }
}

internal fun TargetsViewModel.removeApplicationMapping(mappingId: LocalApplicationMappingId) {
    if (!currentState.canRemoveApplicationMapping(mappingId)) {
        return
    }
    applicationMappingsState.update { state ->
        state.copy(failure = null, mutation = ApplicationMappingMutation.REMOVE, removing = mappingId, failedMutation = null, failedMapping = null)
    }
    viewModelScope.launch {
        try {
            when (val result = applicationMappings.remove(mappingId, choiceSet)) {
                is LocalApplicationRemovalResult.Success -> applicationMappingsState.update { state ->
                    state.copy(snapshot = result.snapshot, failure = null)
                }

                LocalApplicationRemovalResult.Unavailable -> applicationMappingsState.update { state ->
                    state.copy(isAvailable = false)
                }

                is LocalApplicationRemovalResult.Failure -> applicationMappingsState.update { state ->
                    state.copy(failure = result.reason.toUiFailure())
                }
            }
        } catch (cancellationException: CancellationException) {
            throw cancellationException
        } catch (_: Exception) {
            applicationMappingsState.update { state -> state.copy(failure = ApplicationMappingFailure.SAVE_FAILED) }
        } finally {
            applicationMappingsState.update { state -> state.settled(ApplicationMappingMutation.REMOVE, mappingId) }
        }
    }
}

internal fun TargetsViewModel.activateApplicationPolicy() {
    val state = currentState
    if (state.canMutatePolicy() && state.applicationPolicyName == null && state.applicationMappings.isNotEmpty()) {
        submitApplicationPolicy("Applications")
    }
}

internal fun TargetsViewModel.clearApplicationMappings() {
    val clearingCorruption = currentState.applicationMappingFailure == ApplicationMappingFailure.CORRUPTED_MAPPINGS ||
        currentState.applicationMappingFailure == ApplicationMappingFailure.CORRUPTED_CLEAR_FAILED
    if (!currentState.canClearApplicationMappings()) {
        return
    }
    applicationMappingsState.update { state ->
        if (clearingCorruption) {
            state.copy(mutation = ApplicationMappingMutation.CLEAR, failedMutation = null, failedMapping = null)
        } else {
            state.copy(failure = null, mutation = ApplicationMappingMutation.CLEAR, failedMutation = null, failedMapping = null)
        }
    }
    viewModelScope.launch {
        try {
            val result = applicationMappings.clear(choiceSet)
            if (clearingCorruption && result is LocalApplicationRemovalResult.Failure) {
                applicationMappingsState.update { state ->
                    state.copy(failure = ApplicationMappingFailure.CORRUPTED_CLEAR_FAILED)
                }
            } else {
                applyApplicationRemovalResult(result)
                if (clearingCorruption && result is LocalApplicationRemovalResult.Success) {
                    applicationMappingRefreshRequests.tryEmit(Unit)
                }
            }
        } catch (cancellationException: CancellationException) {
            throw cancellationException
        } catch (_: Exception) {
            applicationMappingsState.update { state ->
                state.copy(
                    failure = if (clearingCorruption) {
                        ApplicationMappingFailure.CORRUPTED_CLEAR_FAILED
                    } else {
                        ApplicationMappingFailure.SAVE_FAILED
                    },
                )
            }
        } finally {
            applicationMappingsState.update { state -> state.settled(ApplicationMappingMutation.CLEAR, null) }
        }
    }
}

/**
 * Ends [mutation]: a failure it left keeps it, and [mapping] for a Remove, so Try again can repeat it. A corrupted
 * store is not repeated: its notice offers Clear instead.
 */
private fun ApplicationMappingsState.settled(
    mutation: ApplicationMappingMutation,
    mapping: LocalApplicationMappingId?,
): ApplicationMappingsState {
    val repeatable = failure != null && !hasLoadFailure()
    return copy(
        mutation = null,
        removing = null,
        failedMutation = mutation.takeIf { repeatable },
        failedMapping = mapping.takeIf { repeatable },
    )
}

private fun ApplicationMappingsState.hasLoadFailure(): Boolean {
    return failure == ApplicationMappingFailure.LOAD_FAILED ||
        failure == ApplicationMappingFailure.CORRUPTED_MAPPINGS ||
        failure == ApplicationMappingFailure.CORRUPTED_CLEAR_FAILED
}

/** Repeats the app change that failed: the choice, the removal of the same app, or clearing. */
internal fun TargetsViewModel.retryApplicationMappingChange() {
    val state = applicationMappingsState.value
    when (state.failedMutation) {
        ApplicationMappingMutation.CHOOSE -> chooseApplications()
        ApplicationMappingMutation.REMOVE -> state.failedMapping?.let(::removeApplicationMapping)
        ApplicationMappingMutation.CLEAR -> clearApplicationMappings()
        null -> retryApplicationMappings()
    }
}

private fun TargetsViewModel.applyApplicationRemovalResult(result: LocalApplicationRemovalResult) {
    when (result) {
        is LocalApplicationRemovalResult.Success -> applicationMappingsState.update { state ->
            state.copy(snapshot = result.snapshot, failure = null)
        }

        LocalApplicationRemovalResult.Unavailable -> applicationMappingsState.update { state ->
            state.copy(isAvailable = false)
        }

        is LocalApplicationRemovalResult.Failure -> applicationMappingsState.update { state ->
            state.copy(failure = result.reason.toUiFailure())
        }
    }
}

internal fun TargetsViewModel.observeApplicationMappingReads(): Flow<Unit> {
    return merge(
        applicationMappingRefreshRequests.onStart { emit(Unit) },
        applicationMappings.invalidations,
    ).transform {
        applicationMappingsState.update { state -> state.copy(isLoading = true, failure = null) }
        emit(Unit)
        when (val result = applicationMappings.load(choiceSet)) {
            is LocalApplicationMappingsLoadResult.Success -> {
                applicationMappingsState.update { state ->
                    ApplicationMappingsState(
                        snapshot = result.snapshot,
                        isLoading = false,
                        hasLoaded = true,
                        isAvailable = true,
                        access = result.access,
                        mutation = state.mutation,
                        removing = state.removing,
                    )
                }
            }

            is LocalApplicationMappingsLoadResult.Unavailable -> {
                applicationMappingsState.update { state ->
                    ApplicationMappingsState(
                        snapshot = result.snapshot,
                        isLoading = false,
                        hasLoaded = true,
                        isAvailable = false,
                        mutation = state.mutation,
                        removing = state.removing,
                    )
                }
            }

            is LocalApplicationMappingsLoadResult.Failure -> {
                applicationMappingsState.update { state ->
                    state.copy(
                        isLoading = false,
                        hasLoaded = true,
                        isAvailable = true,
                        failure = result.reason.toUiFailure(),
                    )
                }
            }
        }
    }
}
