package app.posato.android

import android.net.Uri
import androidx.annotation.StringRes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * One kind of request the window sends to the system: at most one is open, and whichever activity is in front when the
 * answer returns completes it, so a rotation or a language or theme change while a picker is open loses nothing. Used
 * on the main thread only, like the launchers that answer it.
 */
internal class RequestSlot<T>(
    private val unanswered: T,
) {
    private var pending: CompletableDeferred<T>? = null

    val isOpen: Boolean
        get() = pending != null

    /** Launches the request and waits for its answer; a second request while one is open is declined with the cancel value. */
    suspend fun request(launch: () -> Unit): T {
        if (pending != null) return unanswered
        val result = CompletableDeferred<T>()
        pending = result
        try {
            launch()
            return result.await()
        } finally {
            if (pending === result) pending = null
        }
    }

    fun answer(value: T) {
        pending?.complete(value)
    }

    /** Ends an open request that can no longer be answered, because the window is finishing, with the cancel value. */
    fun abandon() {
        pending?.complete(unanswered)
    }
}

/** The text of the disclosure that is open, which the activity alive at the time shows, a recreated one again. */
internal class DisclosureText(
    @StringRes val title: Int,
    @StringRes val body: Int,
)

/** The requests of the window, kept for the process rather than one activity instance. */
internal object ActivityRequests {
    val folder = RequestSlot<String?>(null)
    val createdDocument = RequestSlot<Uri?>(null)
    val openedDocument = RequestSlot<Uri?>(null)
    val grant = RequestSlot(Unit)
    val notifications = RequestSlot(Unit)
    val disclosure = RequestSlot(false)
    val disclosureText = MutableStateFlow<DisclosureText?>(null)

    fun abandonAll() {
        listOf(folder, createdDocument, openedDocument, grant, notifications, disclosure).forEach(RequestSlot<*>::abandon)
    }
}
