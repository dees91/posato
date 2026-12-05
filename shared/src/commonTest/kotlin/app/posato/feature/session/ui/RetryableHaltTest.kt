package app.posato.feature.session.ui

import app.posato.feature.enforcement.EnforcementActionKind
import app.posato.feature.enforcement.EnforcementState
import app.posato.feature.sync.domain.SessionId
import app.posato.feature.sync.testIdentifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * A halt that may pass releases only the notice it raised itself (`SESSION-012`): a real apply failure shown
 * before a passing halt must survive the reconcile that clears the halt, or the pause would look enforced.
 */
class RetryableHaltTest {
    @Test
    fun `given a real apply failure on an enforced pause when a passing halt clears then the failure stays`() {
        val first = SessionTag(SessionId(testIdentifier(1)), END)
        val second = SessionTag(SessionId(testIdentifier(2)), END)
        val view = MutableStateFlow(EnforcementViewState(state = EnforcementState.Active(false)))
        val halt = RetryableHalt(view)
        halt.show(first, retryable = true, repeatsSystemPrompt = false)
        assertFalse(halt.release(actionTag = second, enforced = second))
        val failure = EnforcementActionKind.APPLY_FAILED.toAction(false)
        view.value = view.value.copy(state = failure)

        halt.show(second, retryable = true, repeatsSystemPrompt = false)
        val released = halt.release(actionTag = second, enforced = second)

        assertFalse(released)
        assertEquals(failure, view.value.state)
    }

    private companion object {
        const val END = 1_000_000_000_000L
    }
}
