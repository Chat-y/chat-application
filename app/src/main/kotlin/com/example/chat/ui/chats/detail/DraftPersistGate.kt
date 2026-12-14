package com.example.chat.ui.chats.detail

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * P-01 (performance audit): coalesces draft persistence to one write per typing pause.
 *
 * Before this, every character typed in a chat ran three synchronous
 * EncryptedSharedPreferences commits (draft map, recent-conversation summaries, account
 * registry), four decrypt-and-parse passes over those stores, a full conversation-summary
 * rebuild, a chat-list invalidation and a `set_conversation_draft` RPC. The commit chain ran
 * on the UI thread, because the composer's text-change callback called straight into it.
 *
 * This gate is deliberately NOT a shared buffer inside the API service. A shared buffer was
 * tried before and reverted as unsafe, because a draft captured in one account could be
 * written into another account's store, or into another conversation. This one is created
 * per open conversation, holds the account scope captured when it was created, and dies with
 * the screen, so the draft it writes can only ever belong to the conversation and account it
 * was built for. `PerfIntegrationSourceContractTest.unsafeSharedDraftDebounceIsNotInActiveSource`
 * guards the shared-buffer shape; this class is not it.
 *
 * Ordering: writes are serialised through a [Mutex], so a later write can never land before
 * an earlier one, and an empty draft (send, or an explicit clear) is written immediately
 * rather than after the idle window.
 */
internal class DraftPersistGate(
    private val scope: CoroutineScope,
    private val idleMillis: Long = DEFAULT_IDLE_MS,
    private val persist: suspend (String) -> Unit,
) {
    private val writeLock = Mutex()
    private var scheduled: Job? = null
    private var latest: String? = null

    /** Called on every text change. Cheap: it only records the newest text. */
    fun submit(text: String) {
        latest = text
        scheduled?.cancel()
        if (text.isEmpty()) {
            // Send or clear: the stored draft must not survive the message.
            writeLatest()
            return
        }
        scheduled = scope.launch {
            delay(idleMillis)
            writeLatest()
        }
    }

    /** Write whatever is pending now. Safe to call from onDispose and from submit. */
    fun writeLatest() {
        scheduled?.cancel()
        scheduled = null
        val text = latest ?: return
        latest = null
        scope.launch {
            writeLock.withLock {
                try {
                    persist(text)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // A draft is recoverable state; a failed write must never take the
                    // composer down with it.
                }
            }
        }
    }

    fun cancel() {
        scheduled?.cancel()
        scheduled = null
    }

    companion object {
        /** Short enough that a crash loses at most a moment of typing, long enough that
         *  a normal typing burst costs one write instead of one per character. */
        const val DEFAULT_IDLE_MS = 400L
    }
}
