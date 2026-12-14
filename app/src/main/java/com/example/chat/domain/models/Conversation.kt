package com.example.chat.domain.models

import androidx.compose.runtime.Immutable
import com.example.chat.core.util.parseIsoOrNow
import com.example.chat.core.util.parseIsoToInstant
import java.time.Duration
import java.time.Instant

enum class ConversationType { direct, group }

enum class EncryptionStatus { encrypted, verificationNeeded, demoMode }

/** P-06 (performance audit): the row type of the chat list. Annotated immutable so rows can
 *  skip recomposition; the participant and admin lists are built locally in fromApi and
 *  replaced through copy(), never mutated in place. */
@Immutable
data class Conversation(
    val id: String,
    val type: ConversationType,
    val title: String,
    val participantIds: List<String>,
    val adminIds: List<String> = emptyList(),
    val avatarInitials: String? = null,
    val avatarColorHex: String? = null,
    val lastMessageText: String,
    val lastMessageTime: Instant,
    val lastMessageSenderId: String,
    val unreadCount: Int = 0,
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isMuted: Boolean = false,
    val wallpaperId: String? = null,
    val disappearingDuration: Duration? = null,
    val roomType: String? = null,
    val taskId: String? = null,
    // Chaty must not claim E2EE until audited device-to-device encryption is
    // actually implemented and verified. The option remains in the UI.
    val encryptionStatus: EncryptionStatus = EncryptionStatus.verificationNeeded,
    val draftText: String = "",
    val avatarUrl: String? = null,
) {
    val isTask: Boolean get() = roomType == "task" || !taskId.isNullOrEmpty()
    val isGroup: Boolean get() = type == ConversationType.group
    val isDirect: Boolean get() = type == ConversationType.direct

    companion object {
        /** Exact port of Conversation.fromApi (lib/domain/models/conversation.dart). */
        @Suppress("UNCHECKED_CAST")
        fun fromApi(json: Map<String, Any?>): Conversation {
            var lastText = ""
            var lastTime = parseIsoOrNow(json["updated_at"]?.toString())
            var lastSender = ""

            val lastMsg = json["last_message"] as? Map<String, Any?>
            if (lastMsg != null) {
                val raw = lastMsg["content"]?.toString() ?: ""
                lastText = if (lastMsg["view_once"] == true || json["last_message_view_once"] == true) {
                    com.example.chat.core.messages.ViewOnceTextPolicy.PLACEHOLDER
                } else if (raw.startsWith("{") && raw.contains("\"image\"")) {
                    "📷 Photo"
                } else if (raw.startsWith("{") && raw.contains("\"type\"")) {
                    "📎 Attachment"
                } else if (raw.startsWith("http") && (raw.endsWith(".jpg") || raw.endsWith(".png") ||
                        raw.endsWith(".jpeg") || raw.endsWith(".webp"))
                ) {
                    "📷 Photo"
                } else {
                    raw
                }
                val created = parseIsoToInstant(lastMsg["created_at"]?.toString())
                if (created != null) lastTime = created
                // A display name is never an account ID. Home tick ownership uses this field.
                lastSender = lastMsg["sender_id"]?.toString()?.trim().orEmpty()
            }

            val otherUser = json["other_user"] as? Map<*, *>
                ?: json["otherUser"] as? Map<*, *>
                ?: json["user"] as? Map<*, *>
                ?: json["recipient"] as? Map<*, *>
                ?: json["peer"] as? Map<*, *>
            val participantIds = mutableListOf<String>()
            val rawParticipants = (json["participant_ids"] ?: json["participantIds"]
                ?: json["member_ids"] ?: json["memberIds"]
                ?: json["members"] ?: json["participants"]) as? List<*>
            if (rawParticipants != null) {
                for (p in rawParticipants) {
                    val pid = when (p) {
                        is Map<*, *> -> (p["id"] ?: p["uid"] ?: p["user_id"])?.toString()?.trim()
                        else -> p?.toString()?.trim()
                    }
                    if (!pid.isNullOrEmpty() && !participantIds.contains(pid)) {
                        participantIds.add(pid)
                    }
                }
            }
            listOfNotNull(
                json["created_by_id"], json["created_by"], json["creator_id"],
                json["recipient_id"], json["other_user_id"], json["target_user_id"], json["user_id"]
            ).forEach {
                val cid = it.toString().trim()
                if (cid.isNotEmpty() && !participantIds.contains(cid)) participantIds.add(cid)
            }
            listOfNotNull(
                otherUser?.get("id"), otherUser?.get("uid"), otherUser?.get("user_id")
            ).forEach {
                val otherId = it.toString().trim()
                if (otherId.isNotEmpty() && !participantIds.contains(otherId)) participantIds.add(otherId)
            }

            val rawTitle = json["display_name"]?.toString() ?: json["name"]?.toString() ?: "Chat"
            val effectiveTitle = if (rawTitle.trim().isNotEmpty()) rawTitle.trim() else "Chat"
            val compact = effectiveTitle.replace(Regex("[^A-Za-z0-9]"), "")
            val initials = if (compact.isEmpty()) "C"
            else compact.substring(0, compact.length.coerceIn(1, 2)).uppercase()

            val rType = json["room_type"]?.toString()
            val tId = json["task_id"]?.toString()

            return Conversation(
                id = json["uid"]?.toString() ?: json["id"]?.toString() ?: "",
                type = if (rType == "group") ConversationType.group else ConversationType.direct,
                title = effectiveTitle,
                participantIds = participantIds,
                avatarInitials = initials,
                avatarColorHex = "0xFF6366F1",
                avatarUrl = (otherUser?.get("avatar_url") ?: otherUser?.get("photo")
                    ?: otherUser?.get("avatarUrl") ?: json["avatar_url"])
                    ?.toString()?.takeIf { it.isNotBlank() },
                lastMessageText = lastText,
                lastMessageTime = lastTime,
                lastMessageSenderId = lastSender,
                // REST catch-up must preserve server unread totals even without a live socket.
                unreadCount = parseApiUnreadCount(json["unread_count"]),
                roomType = rType,
                taskId = tId,
            )
        }
    }
}

/** Reject fractional/malformed counts; saturate valid positive integer values instead of overflowing. */
internal fun parseApiUnreadCount(value: Any?): Int {
    val count = when (value) {
        is Byte, is Short, is Int, is Long -> (value as Number).toLong()
        is String -> value.trim().toLongOrNull()
        is Number -> value.toDouble().takeIf { it.isFinite() && it % 1.0 == 0.0 }
            ?.coerceIn(0.0, Int.MAX_VALUE.toDouble())?.toLong()
        else -> null
    } ?: return 0
    return count.coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
}
