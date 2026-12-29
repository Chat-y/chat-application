package com.example.chat.ui.chats.detail

import com.example.chat.domain.models.MessageAttachment
import com.example.chat.domain.models.MessageType
import kotlinx.coroutines.ensureActive

/** A platform-picked file handed to the controller (Dart MediaFileDescriptor /
 *  file_picker result). [bytes] is what ChatMediaService.uploadBytes consumes;
 *  [path] is kept for audio/voice uploads that stream from disk. */
data class PickedFile(
    val name: String,
    val bytes: ByteArray? = null,
    val path: String? = null,
    val mimeType: String? = null,
)

/** Submission is not delivery confirmation and never authorizes local-file deletion. */
enum class CapturedPhotoSubmission { Submitted, Failed }

/** Dart _PollDraft. */
data class PollDraft(
    val question: String,
    val options: List<String>,
    val allowMultiple: Boolean,
) {
    companion object {
        const val MIN_OPTIONS = 2
        const val MAX_OPTIONS = 12
        const val QUESTION_MAX_LENGTH = 240
        const val OPTION_MAX_LENGTH = 120

        /** Dart _CreatePollDialog submit guard: trimmed question non-empty and
         *  at least two non-blank options (extra options are dropped). */
        fun normalized(question: String, options: List<String>, allowMultiple: Boolean): PollDraft? {
            val q = question.trim()
            val opts = options.map { it.trim() }.filter { it.isNotEmpty() }
            if (q.isEmpty() || q.length > QUESTION_MAX_LENGTH || opts.size !in MIN_OPTIONS..MAX_OPTIONS ||
                opts.any { it.length > OPTION_MAX_LENGTH }) return null
            return PollDraft(q, opts, allowMultiple)
        }
    }
}

/** Dart location permission ladder (geolocator). */
enum class LocationPermissionState { denied, deniedForever, granted }

interface LocationPort {
    suspend fun isLocationServiceEnabled(): Boolean
    suspend fun checkPermission(): LocationPermissionState
    suspend fun requestPermission(): LocationPermissionState
    suspend fun getCurrentPosition(): Triple<Double, Double, Double> // lat, lon, accuracyMeters
}

/** Dart flutter_contacts access ladder. */
enum class ContactReadAccess { granted, limited, denied }

data class PickedContactRef(val id: String?, val displayName: String?)

data class ContactDetails(
    val displayName: String?,
    val phones: List<String>,
    val emails: List<String>,
)

interface ContactsPort {
    suspend fun requestReadAccess(): ContactReadAccess
    /** showPicker(properties: phone+email when readable, null otherwise). */
    suspend fun showPicker(canRead: Boolean): PickedContactRef?
    /** FlutterContacts.get(id, properties: phone,email); null keeps the ref. */
    suspend fun fetchDetails(id: String): ContactDetails?
}

/** Backend effect seams - every one maps onto an EXISTING Dart call; the
 *  owner binds them to the selected backend's real endpoints (or reports the
 *  endpoint missing; none are invented here). */
interface AttachmentBackendPort {
    /** ChatMediaService.uploadFile: (type, file) -> stored attachment. */
    suspend fun upload(type: String, file: PickedFile, durationSeconds: Int = 0): MessageAttachment

    /** dataStore.sendMessage(text, type, attachment, extraMetadata). */
    suspend fun sendMessage(
        text: String,
        type: MessageType,
        attachment: MessageAttachment? = null,
        extraMetadata: Map<String, Any?>? = null,
    )

    /** GbFeatureBackendService.sendStructuredMessage (location/contact). */
    suspend fun sendStructuredMessage(type: String, body: String, metadata: Map<String, Any?>)

    /** GbFeatureBackendService.createPoll. */
    suspend fun createPoll(question: String, options: List<String>, allowMultiple: Boolean)

    /** Supabase rpc 'get_poll' (p_message_id) -> row map. */
    suspend fun getPoll(messageId: String): Map<String, Any?>?

    /** GbFeatureBackendService.votePoll. */
    suspend fun votePoll(messageId: String, optionId: String)

    /** dataStore.ensureConversationLoaded(conversationId). */
    suspend fun reloadConversation()
}

/** Exact port of lib/features/messages/chat_attachment_actions.dart's flow
 *  logic (validation, limits, payload shapes, error/toast strings). All UI
 *  (view-once sheet, poll dialog, pickers) and platform effects (toasts,
 *  location, contacts) are injected seams; the controller is pure JVM.
 *  conversationId is carried for the backend port binding (Dart instance
 *  field); effect closures capture it at wiring time. */
/** Reject NaN, infinite, out-of-range coordinates, and negative accuracy from faulty providers. */
internal fun validateLocationFix(latitude: Double, longitude: Double, accuracyMeters: Double) {
    require(latitude.isFinite() && latitude in -90.0..90.0) { "The location provider returned an invalid latitude." }
    require(longitude.isFinite() && longitude in -180.0..180.0) { "The location provider returned an invalid longitude." }
    require(accuracyMeters.isFinite() && accuracyMeters >= 0.0) { "The location provider returned invalid accuracy." }
}

class ChatAttachmentActionController(
    val conversationId: String,
    private val backend: AttachmentBackendPort,
    private val toast: (String) -> Unit,
    /** gbDouble('Img_share_limit', 30) preference seam. */
    private val imageShareLimit: () -> Int = { 30 },
    /** gbBool('key_more_docs_send') preference seam. */
    private val moreDocsSend: () -> Boolean = { false },
    private val now: () -> Long = System::currentTimeMillis,
    // audit-05 v1 seam doc (replaced in v3, kept inactive per standing rule):
    // /** Notified with the local path whenever a captured final outlives its
    //  *  send call (submitted or failed). Tracking only: the registry this feeds
    //  *  (CameraRetainedFinals) never deletes files; the retention window and the
    //  *  close-on-durable-ack signal remain open owner decisions. */
    /** Notified once, at pipeline start, with the local path of every finalized
     *  capture entering the send pipeline (OpenCode 612): registration at start
     *  covers every exit - submitted, failed, stale-account bail-outs,
     *  cancellation, and an account switch after send - using the owner key the
     *  caller captured at attachment start. Tracking only: the registry this
     *  feeds (CameraRetainedFinals) never sends, retries, or deletes; rows whose
     *  file is later removed by the owner are dropped by the hygiene prune. */
    private val onLocalFinalRetained: (path: String) -> Unit = {},
) {
    private fun noteLocalFinalRetained(path: String) {
        try { onLocalFinalRetained(path) } catch (_: Exception) { /* Tracking must never break a send. */ }
    }
    // ------------------------------------------------------------------ media

    /** Dart shareMedia(). [pickFiles] plays the platform picker for the type
     *  (document -> multi custom picker; image/video/audio -> single or multi
     *  per prefs); [confirmViewOnce] plays the view-once sheet for single
     *  image/video sends. Returns after the flow completes; cancellation propagates without a failure toast. */
    suspend fun shareMedia(
        type: String,
        pickFiles: suspend (multiple: Boolean, maxFiles: Int) -> List<PickedFile>?,
        confirmViewOnce: suspend (type: String) -> Boolean,
    ) {
        try {
            if (type == "document") {
                // Dart: CustomFilePickerScreen(document) multi-pick branch.
                val picked = pickFiles(true, Int.MAX_VALUE)
                if (picked.isNullOrEmpty()) return
                for (item in picked) {
                    val attachment = backend.upload("document", item)
                    backend.sendMessage("", MessageType.document, attachment)
                }
                toast("${picked.size} ${if (picked.size == 1) "document" else "documents"} sent.")
                return
            }
            val imageLimit = imageShareLimit().coerceIn(1, 100)
            val multiple = (type == "image" && imageLimit > 1) ||
                (type == "document" && moreDocsSend())
            if (multiple) {
                val items = pickFiles(true, if (type == "image") imageLimit else 30).orEmpty()
                for (item in items) {
                    val attachment = backend.upload(type, item)
                    backend.sendMessage("", messageTypeFor(type), attachment)
                }
                if (items.isNotEmpty()) {
                    toast("${items.size} ${if (items.size == 1) "file" else "files"} sent.")
                }
            } else {
                val picked = pickFiles(false, 1)?.firstOrNull() ?: return
                val attachment = backend.upload(type, picked)
                var viewOnce = false
                if (type == "image" || type == "video") {
                    viewOnce = confirmViewOnce(type)
                }
                backend.sendMessage(
                    "",
                    messageTypeFor(type),
                    attachment,
                    if (viewOnce) mapOf("view_once" to true) else null,
                )
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            toast("Unable to send $type. Please try again.")
        }
    }

    /** Explicit local review completes before this method uploads anything. */
    suspend fun sendReviewedMedia(files: List<PickedFile>, type: String, caption: String, viewOnce: Boolean,
        perItemCaptions: List<String>? = null, perItemViewOnce: List<Boolean>? = null,
        isStillCurrent: () -> Boolean = { true }) {
        require(type == "image" || type == "video")
        require(files.isNotEmpty()) { "Choose an attachment first." }
        val limit = if (type == "image") imageShareLimit().coerceIn(1, 100) else 1
        require(files.size <= limit) { "Your configured send limit is $limit." }
        require(perItemCaptions == null || perItemCaptions.size == files.size) { "Attachment caption count changed." }
        require(perItemViewOnce == null || perItemViewOnce.size == files.size) { "Attachment view-once count changed." }
        val onceFlags = perItemViewOnce ?: List(files.size) { viewOnce }
        // Mixed view-once batches are independent messages, never an album with mixed policy.
        val albumId = if (type == "image" && files.size > 1 && onceFlags.none { it }) java.util.UUID.randomUUID().toString() else null
        for ((index, file) in files.withIndex()) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (!isStillCurrent()) return
            val attachment = backend.upload(type, file)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (!isStillCurrent()) return
            backend.sendMessage(
                perItemCaptions?.get(index) ?: if (index == 0) caption else "",
                messageTypeFor(type), attachment,
                if (onceFlags[index]) mapOf("view_once" to true) else albumId?.let { MediaAlbumContract.stamp(it, index, files.size) },
            )
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (!isStillCurrent()) return
        }
    }

    // --------------------------------------------------------------- location

    /** Dart shareLocation(): permission ladder with the exact error strings,
     *  then a structured 'location' message and a conversation reload. */
    suspend fun shareLocation(location: LocationPort) {
        try {
            if (!location.isLocationServiceEnabled()) {
                throw IllegalStateException(
                    "Location services are disabled. Enable GPS and try again.",
                )
            }
            var permission = location.checkPermission()
            if (permission == LocationPermissionState.denied) {
                permission = location.requestPermission()
            }
            if (permission == LocationPermissionState.denied) {
                throw IllegalStateException("Location permission was denied.")
            }
            if (permission == LocationPermissionState.deniedForever) {
                throw IllegalStateException(
                    "Location permission is permanently denied. Enable it in Android app settings.",
                )
            }
            val (latitude, longitude, accuracy) = location.getCurrentPosition()
            validateLocationFix(latitude, longitude, accuracy)
            val mapsUrl = "https://maps.google.com/?q=$latitude,$longitude"
            backend.sendStructuredMessage(
                "location",
                "📍 Location\n$mapsUrl",
                mapOf(
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "accuracy_meters" to accuracy,
                    "maps_url" to mapsUrl,
                ),
            )
            backend.reloadConversation()
            toast("Location sent.")
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            toast("Unable to share location. Please try again.")
        }
    }

    // --------------------------------------------------------------- contacts

    /** Dart shareContact(): read permission decides whether the picker/fetch
     *  carry phone+email properties; body is the 👤/📞/✉️ line format. */
    suspend fun shareContact(contacts: ContactsPort) {
        try {
            val access = contacts.requestReadAccess()
            val canRead = access == ContactReadAccess.granted || access == ContactReadAccess.limited
            val picked = contacts.showPicker(canRead) ?: return
            val details = if (canRead && picked.id != null) {
                contacts.fetchDetails(picked.id)
            } else {
                null
            }
            val name = (details?.displayName ?: picked.displayName)?.trim()
                .let { if (it.isNullOrEmpty()) "Contact" else it }
            val phones = (details?.phones ?: emptyList())
                .map { it.trim() }.filter { it.isNotEmpty() }
            val emails = (details?.emails ?: emptyList())
                .map { it.trim() }.filter { it.isNotEmpty() }
            val body = buildContactBody(name, phones, emails)
            backend.sendStructuredMessage(
                "contact",
                body,
                mapOf("contact_name" to name, "phones" to phones, "emails" to emails),
            )
            backend.reloadConversation()
            toast("Contact sent.")
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            toast("Unable to share contact. Please try again.")
        }
    }

    // ------------------------------------------------------------------ polls

    /** Dart createPoll(): the dialog produces a validated [PollDraft]; the
     *  controller only runs the backend call + toast. */
    suspend fun createPoll(draft: PollDraft) {
        try {
            backend.createPoll(draft.question, draft.options, draft.allowMultiple)
            backend.reloadConversation()
            toast("Poll created.")
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            toast("Unable to create poll. Please try again.")
        }
    }

    /** Dart _PollViewerSheet._load(): rpc 'get_poll'; a non-map payload is the
     *  'Poll data is unavailable.' error. */
    suspend fun loadPoll(messageId: String): PollState {
        val raw = backend.getPoll(messageId)
            ?: throw IllegalStateException("Poll data is unavailable.")
        return PollState.from(raw)
    }

    /** Cancellation propagates; ordinary vote failure shows a generic notice
     *  and leaves the previous state in place. Returns the refreshed state on
     *  success, null on failure (error surfaced via [toast]). */
    suspend fun votePoll(messageId: String, optionId: String): PollState? {
        return try {
            require(messageId.isNotBlank() && optionId.isNotBlank()) { "Invalid poll selection." }
            backend.votePoll(messageId, optionId)
            loadPoll(messageId)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            toast("Unable to vote. Please try again.")
            null
        }
    }

    // ------------------------------------------------------------------ voice

    /** Dart recordVoiceNote()'s post-sheet half: upload the staged recording
     *  then send it as an audio message. */
    suspend fun sendRecordedVoiceNote(path: String, durationSeconds: Int) {
        try {
            val attachment = backend.upload(
                "audio",
                PickedFile(name = VoiceNoteFormat.displayName(now(), path), path = path),
                durationSeconds,
            )
            backend.sendMessage("", MessageType.audio, attachment)
            toast("Voice note sent.")
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            toast("Unable to send voice note. Please try again.")
        }
    }

    // ----------------------------------------------------------------- camera

    /** Dart _captureAndSendPhoto()'s post-capture half: upload the captured
     *  image, send with caption + effect metadata, then [onSent] (Dart:
     *  trackConversation + scrollToBottom + ChatyHaptics.success). */
    suspend fun sendCapturedPhoto(
        path: String,
        caption: String,
        effectId: String,
        effectIntensity: Double,
        onSent: suspend () -> Unit = {},
        isStillCurrent: () -> Boolean = { true },
    ): CapturedPhotoSubmission {
        // Register-at-start (OpenCode 612): every finalized file entering this
        // pipeline is journaled once, so stale-account exits and cancellation
        // are covered by construction. Never authorizes send/retry/delete.
        noteLocalFinalRetained(path)
        try {
            kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.let { if (!it.isActive) throw kotlinx.coroutines.CancellationException("Photo submission cancelled") }
            if (!isStillCurrent()) return CapturedPhotoSubmission.Failed
            val attachment = backend.upload("image", PickedFile(name = path.substringAfterLast('/'), path = path))
            kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.let { if (!it.isActive) throw kotlinx.coroutines.CancellationException("Photo submission cancelled") }
            if (!isStillCurrent()) return CapturedPhotoSubmission.Failed
            backend.sendMessage(
                caption,
                MessageType.image,
                attachment,
                mapOf("effect" to effectId, "effect_intensity" to effectIntensity.toString()),
            )
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // audit-05 v1 exit-path registration (replaced in v3 by register-at-start):
            // // Kept per the toast contract; now also tracked so "kept" is recoverable.
            // noteLocalFinalRetained(path)
            // Kept per the toast contract; the start-of-pipeline registration
            // already journaled it, so "kept" is recoverable.
            if (isStillCurrent()) toast("Could not send photo. Local photo kept.")
            return CapturedPhotoSubmission.Failed
        }
        kotlinx.coroutines.currentCoroutineContext().let { context ->
            context[kotlinx.coroutines.Job]?.let { if (!it.isActive) throw kotlinx.coroutines.CancellationException("Photo submission cancelled") }
        }
        // audit-05 v1 exit-path registration (replaced in v3 by register-at-start):
        // // Submitted is not delivered: the local final outlives this call and is
        // // tracked until an owner-decided retention policy exists. Never deleted here.
        // noteLocalFinalRetained(path)
        // Submitted is not delivered: the local final outlives this call and was
        // already journaled at pipeline start. Never deleted here.
        // UI observer failure cannot reclassify an already-submitted message as an upload failure.
        if (isStillCurrent()) {
            try { onSent() } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { /* Observer failure is not a failed submission or retry request. */ }
        }
        return CapturedPhotoSubmission.Submitted
    }

    /** Explicit video submission, not delivery confirmation. Unit backend
     * send may only enqueue. Never authorizes deletion of the local recording.
     * Caller must supply an account/session/conversation validity guard. */
    suspend fun sendCapturedVideo(
        path: String,
        durationMs: Long,
        mimeType: String,
        caption: String = "",
        isStillCurrent: () -> Boolean,
        onSubmitted: suspend () -> Unit = {},
    ): Boolean {
        require(path.isNotBlank()) { "Missing recorded video." }
        require(mimeType == "video/mp4" && durationMs > 0) { "Invalid finalized video." }
        // Register-at-start (OpenCode 612): covers submitted, failed,
        // stale-account and cancelled exits alike. Never send/retry/delete.
        noteLocalFinalRetained(path)
        try {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (!isStillCurrent()) return false
            val seconds = ((durationMs / 1000) + if (durationMs % 1000 > 0) 1 else 0)
                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            val attachment = backend.upload("video", PickedFile(
                name = path.substringAfterLast('/'), path = path, mimeType = mimeType,
            ), seconds)
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (!isStillCurrent()) {
                toast("Video was not submitted because the account or conversation changed. Local recording kept.")
                return false
            }
            backend.sendMessage(caption, MessageType.video, attachment)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            // audit-05 v1 exit-path registration (replaced in v3 by register-at-start):
            // // Kept per the toast contract; now also tracked so "kept" is recoverable.
            // noteLocalFinalRetained(path)
            // Kept per the toast contract; already journaled at pipeline start.
            toast("Could not send video. Your local recording is kept.")
            return false
        }
        // Submission already happened. Observer/UI failure must not offer a duplicate retry.
        // audit-05 v1 exit-path registration (replaced in v3 by register-at-start):
        // // Local recording outlives the send call and is tracked, never deleted here.
        // noteLocalFinalRetained(path)
        // Local recording outlives the send call; already journaled at pipeline start.
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        if (isStillCurrent()) {
            try {
                onSubmitted()
                toast("Video submission requested. Delivery is not confirmed; local recording kept.")
            } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { /* Submitted, regardless of observer/UI failure. */ }
        }
        return true
    }

    // ------------------------------------------------------------------ demos

    /** Dart sendDemoDocument(). */
    suspend fun sendDemoDocument() {
        try {
            backend.sendMessage(
                "",
                MessageType.document,
                MessageAttachment(
                    id = "demo_doc_spec",
                    type = "document",
                    name = "Project_Architecture_Spec.pdf",
                    size = "2.4 MB",
                    url = "https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf",
                ),
            )
            backend.reloadConversation()
            toast("📄 Demo document sent.")
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            toast("Unable to send demo document. Please try again.")
        }
    }

    /** Dart sendDemoAudio(). */
    suspend fun sendDemoAudio() {
        try {
            backend.sendMessage(
                "",
                MessageType.audio,
                MessageAttachment(
                    id = "demo_audio_track",
                    type = "audio",
                    name = "Hangova - Anirudh (Audio Track).mp3",
                    size = "4.8 MB",
                    url = "https://actions.google.com/sounds/v1/ambiences/rain_heavy.ogg",
                    durationSeconds = 225,
                ),
                mapOf(
                    "artist" to "Anirudh Ravichander",
                    "title" to "Hangova",
                    "album" to "Vettaiyan",
                    "duration" to 225,
                ),
            )
            backend.reloadConversation()
            toast("🎵 Demo music track sent.")
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            toast("Unable to send demo audio. Please try again.")
        }
    }

    /** Dart sendDemoCallCard(). */
    suspend fun sendDemoCallCard() {
        try {
            backend.sendMessage(
                "📞 Voice call ended • 4m 12s",
                MessageType.system,
                null,
                mapOf(
                    "call_id" to "demo_call_${now()}",
                    "call_type" to "voice",
                    "direction" to "incoming",
                    "status" to "completed",
                    "duration_seconds" to 252,
                ),
            )
            backend.reloadConversation()
            toast("📞 Demo call card sent.")
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            toast("Unable to send demo call card. Please try again.")
        }
    }

    /** Dart sendDemoTask(). */
    suspend fun sendDemoTask() {
        try {
            backend.sendMessage(
                "Review Dynamic Island animations & specular shaders",
                MessageType.taskCard,
                null,
                mapOf(
                    "task_title" to "Validate Dynamic Island animations",
                    "status" to "todo",
                    "priority" to "high",
                ),
            )
            backend.reloadConversation()
            toast("📋 Demo task card sent.")
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            toast("Unable to send demo task. Please try again.")
        }
    }

    /** Sends a location the person chose on the map (owner, 2026-12-25), over the normal message send. */
    suspend fun sendLocation(latitude: Double, longitude: Double, accuracyMeters: Double?): Boolean {
        return try {
            val lat = "%.6f".format(java.util.Locale.US, latitude)
            val lng = "%.6f".format(java.util.Locale.US, longitude)
            val mapsUrl = "https://www.openstreetmap.org/?mlat=$lat&mlon=$lng#map=17/$lat/$lng"
            backend.sendMessage(
                "📍 Location\n$mapsUrl",
                MessageType.location,
                null,
                buildMap {
                    put("latitude", latitude); put("longitude", longitude); put("maps_url", mapsUrl)
                    accuracyMeters?.let { put("accuracy_meters", it) }
                },
            )
            backend.reloadConversation()
            true
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            toast("Location could not be sent. Please try again.")
            false
        }
    }

    /** Dart sendDemoLocation(). */
    suspend fun sendDemoLocation() {
        try {
            val latitude = 37.7749
            val longitude = -122.4194
            val mapsUrl = "https://maps.google.com/?q=$latitude,$longitude"
            backend.sendMessage(
                "📍 Market Street, San Francisco, CA\n$mapsUrl",
                MessageType.location,
                null,
                mapOf(
                    "latitude" to latitude,
                    "longitude" to longitude,
                    "accuracy_meters" to 5.0,
                    "maps_url" to mapsUrl,
                ),
            )
            backend.reloadConversation()
            toast("📍 Demo location sent.")
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            toast("Unable to send demo location. Please try again.")
        }
    }

    companion object {
        /** Dart isPollMessage. */
        fun isPollMessage(text: String): Boolean = text.startsWith("[POLL] ")

        /** Dart _messageType (default branch is document). */
        fun messageTypeFor(type: String): MessageType = when (type) {
            "image" -> MessageType.image
            "video" -> MessageType.video
            "audio" -> MessageType.audio
            else -> MessageType.document
        }

        /** Dart contact body: '👤 name', then up to 5 '📞 phone' lines, then
         *  up to 3 '✉️ email' lines. */
        fun buildContactBody(name: String, phones: List<String>, emails: List<String>): String {
            val lines = mutableListOf("👤 $name")
            phones.take(5).forEach { lines.add("📞 $it") }
            emails.take(3).forEach { lines.add("✉️ $it") }
            return lines.joinToString("\n")
        }
    }
}

/** Parsed _PollViewerSheet state (options with votes/voted_by_me, totals). */
data class PollState(
    val question: String,
    val options: List<PollOption>,
    val totalVotes: Int,
    val allowMultiple: Boolean,
) {
    data class PollOption(
        val id: String,
        val label: String,
        val votes: Int,
        val votedByMe: Boolean,
    ) {
        /** Dart LinearProgressIndicator value: votes / totalVotes clamped 0..1. */
        fun progress(totalVotes: Int): Double =
            if (totalVotes <= 0 || votes <= 0) 0.0 else (votes.toDouble() / totalVotes).coerceIn(0.0, 1.0)
    }

    /** Dart footer: 'N total vote(s)' + ' • multiple answers allowed'. */
    val footerText: String
        get() = "$totalVotes total vote${if (totalVotes == 1) "" else "s"}" +
            if (allowMultiple) " • multiple answers allowed" else ""

    companion object {
        fun from(raw: Map<String, Any?>): PollState {
            fun safeCount(value: Any?): Int {
                val number = (value as? Number)?.toDouble() ?: return 0
                return if (!number.isFinite() || number <= 0.0) 0
                    else number.coerceAtMost(Int.MAX_VALUE.toDouble()).toInt()
            }
            val seenIds = mutableSetOf<String>()
            val rawOptions = raw["options"]
            val options = (rawOptions as? List<*>).orEmpty().mapNotNull { item ->
                val map = item as? Map<*, *> ?: return@mapNotNull null
                val id = map["id"]?.toString()?.trim().orEmpty()
                // Reject malformed choices rather than inventing a votable identifier.
                if (id.isBlank() || !seenIds.add(id)) return@mapNotNull null
                PollOption(
                    id = id,
                    label = map["label"]?.toString() ?: "Option",
                    votes = safeCount(map["votes"]),
                    votedByMe = map["voted_by_me"] == true,
                )
            }
            return PollState(
                question = raw["question"]?.toString() ?: "Poll",
                options = options,
                totalVotes = safeCount(raw["total_votes"]),
                allowMultiple = raw["allow_multiple"] == true,
            )
        }
    }
}

/* Previous implementation fragments retained (net230):
    suspend fun sendReviewedMedia(files: List<PickedFile>, type: String, caption: String, viewOnce: Boolean) {
        val albumId = if (type == "image" && files.size > 1 && !viewOnce) java.util.UUID.randomUUID().toString() else null
                if (index == 0) caption else "",
                if (viewOnce) mapOf("view_once" to true) else albumId?.let { MediaAlbumContract.stamp(it, index, files.size) },
*/

/* Previous net235 fragments:
     *  image/video sends. Returns after the flow completes (never throws:
     *  Dart catches everything into a toast). * /
        } catch (error: Throwable) {
            toast("Unable to send $type: ${error.message ?: error}")
        perItemCaptions: List<String>? = null, perItemViewOnce: List<Boolean>? = null) {
        } catch (error: Throwable) {
            toast("Unable to share location: ${error.message ?: error}")
        } catch (error: Throwable) {
            toast("Unable to share contact: ${error.message ?: error}")
        } catch (error: Throwable) {
            toast("Unable to create poll: ${error.message ?: error}")
    / ** Dart _vote(): rethrows nothing; on failure shows 'Unable to vote: ...'
        } catch (error: Throwable) {
            toast("Unable to vote: ${error.message ?: error}")
        } catch (error: Throwable) {
            toast("Unable to send voice note: ${error.message ?: error}")
            if (isStillCurrent()) toast("Could not send photo. ${error.message ?: error}")
        return try {
            if (isStillCurrent()) onSubmitted()
            toast("Video submission requested. Delivery is not confirmed; local recording kept.")
            true
            toast("Could not send video. Your local recording is kept. ${error.message ?: error}")
            false
        } catch (error: Throwable) {
            toast("Unable to send demo document: ${error.message ?: error}")
        } catch (error: Throwable) {
            toast("Unable to send demo audio: ${error.message ?: error}")
        } catch (error: Throwable) {
            toast("Unable to send demo call card: ${error.message ?: error}")
        } catch (error: Throwable) {
            toast("Unable to send demo task: ${error.message ?: error}")
        } catch (error: Throwable) {
            toast("Unable to send demo location: ${error.message ?: error}")
            if (totalVotes == 0) 0.0 else (votes.toDouble() / totalVotes).coerceIn(0.0, 1.0)
                    id = map["id"]?.toString() ?: "",
                    votes = (map["votes"] as? Number)?.toInt() ?: 0,
                totalVotes = (raw["total_votes"] as? Number)?.toInt() ?: 0,
*/
