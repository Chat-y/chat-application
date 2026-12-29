package com.example.chat.data.services

import org.json.JSONObject

/**
 * Group calls (owner, 2026-12-29): the plain-data half, kept free of Android and WebRTC so it is tested on the JVM.
 *
 * A group call belongs to one group chat. The backend keeps who is in it (the roster) and routes call messages
 * between two people in it. Each pair of people connects directly (a mesh), so every phone holds one peer
 * connection per other person; through the backend's call session relay where no direct path exists.
 */
data class GroupCallPerson(
    val userId: String,
    val name: String,
    val muted: Boolean = false,
    val video: Boolean = false,
    val connected: Boolean = false,
    val joinedAt: Long = 0L,
)

data class GroupCallInfo(
    val callId: String,
    val roomId: String,
    val kind: String,
    val active: Boolean,
    val endedReason: String? = null,
    val startedBy: String = "",
    val startedByName: String = "",
    val startedAt: Long = 0L,
    val maxParticipants: Int = 8,
    val participants: List<GroupCallPerson> = emptyList(),
    val joined: Boolean = false,
) {
    val isVideo: Boolean get() = kind == "video"
    fun person(userId: String?): GroupCallPerson? = participants.firstOrNull { it.userId == userId }
}

object GroupCallJson {
    /** One call as the backend sends it (GET /calls/group/{id}, a roster event), or null when it is not one. */
    fun parse(json: JSONObject?): GroupCallInfo? {
        if (json == null) return null
        val callId = json.optString("call_id").takeIf { it.isNotBlank() } ?: return null
        val people = json.optJSONArray("participants")
        val list = buildList {
            if (people != null) for (i in 0 until people.length()) {
                val p = people.optJSONObject(i) ?: continue
                val id = p.optString("user_id").takeIf { it.isNotBlank() } ?: continue
                add(GroupCallPerson(id, p.optString("name"), p.optBoolean("muted"), p.optBoolean("video"),
                    p.optBoolean("connected"), p.optLong("joined_at")))
            }
        }
        return GroupCallInfo(
            callId = callId,
            roomId = json.optString("room_id"),
            kind = if (json.optString("kind") == "video") "video" else "audio",
            active = json.optString("state", "active") == "active",
            endedReason = json.optString("ended_reason").takeIf { it.isNotBlank() && it != "null" },
            startedBy = json.optString("started_by"),
            startedByName = json.optString("started_by_name"),
            startedAt = json.optLong("started_at"),
            maxParticipants = json.optInt("max_participants", 8),
            participants = list,
            joined = json.optBoolean("joined"),
        )
    }
}

/** Which peer connections a phone should hold for a roster, and which side of each pair makes the offer. */
object GroupMeshPlan {
    data class Plan(val connect: List<Pair<String, Boolean>>, val drop: List<String>)

    /** The person who joined later offers, so two phones never offer to each other at once. Ties go by id. */
    fun iOffer(me: GroupCallPerson, peer: GroupCallPerson): Boolean =
        if (me.joinedAt != peer.joinedAt) me.joinedAt > peer.joinedAt else me.userId > peer.userId

    /** Both phones of a pair must agree who is "caller" in their relay session; this needs no roster at all. */
    fun relayIsCaller(myId: String, peerId: String): Boolean = myId < peerId

    /**
     * [current] is the set of peers this phone is already connected (or connecting) to. The plan connects to
     * everyone else in the roster, saying for each whether this phone offers, and drops anyone no longer in it.
     */
    fun plan(myId: String, current: Set<String>, roster: List<GroupCallPerson>): Plan {
        val me = roster.firstOrNull { it.userId == myId } ?: return Plan(emptyList(), current.sorted())
        val others = roster.filter { it.userId != myId }
        val wanted = others.map { it.userId }.toSet()
        val connect = others.filter { it.userId !in current }.map { it.userId to iOffer(me, it) }
        val drop = current.filter { it !in wanted }.sorted()
        return Plan(connect, drop)
    }
}

enum class GroupCallPhase { idle, ringing, joining, inCall, ended }

enum class GroupPeerLink { connecting, connected, reconnecting, failed }

data class GroupCallUi(
    val phase: GroupCallPhase = GroupCallPhase.idle,
    val info: GroupCallInfo? = null,
    val title: String = "",
    val myUserId: String? = null,
    val muted: Boolean = false,
    val cameraOn: Boolean = false,
    val speakerOn: Boolean = false,
    val links: Map<String, GroupPeerLink> = emptyMap(),
    /** Set while ringing: who started it, for the incoming screen. */
    val ringFrom: String = "",
    val message: String? = null,
    val joinedAtMillis: Long = 0L,
) {
    val isVideoCall: Boolean get() = info?.isVideo == true
    val others: List<GroupCallPerson> get() = info?.participants.orEmpty().filter { it.userId != myUserId }
}

/** Pure decisions for the ring and the call screen. */
object GroupCallPolicy {
    const val RING_MILLIS = 45_000L

    /** Turning the camera on in a voice call is allowed while the call is small enough for video. */
    const val MAX_VIDEO_PEOPLE = 4

    /** Ring only when this phone is not already in a call of either kind, and the ring is not from itself. */
    fun shouldRing(myUserId: String?, startedBy: String, current: GroupCallPhase, oneToOneBusy: Boolean): Boolean =
        myUserId != null && startedBy != myUserId && !oneToOneBusy &&
            (current == GroupCallPhase.idle || current == GroupCallPhase.ended)

    fun canTurnOnCamera(info: GroupCallInfo?): Boolean =
        info != null && (info.isVideo || info.participants.size <= MAX_VIDEO_PEOPLE)

    /** Columns for the participant grid: one or two people stack, up to four share two columns, more need three. */
    fun tileColumns(count: Int, landscape: Boolean = false): Int = when {
        count <= 1 -> 1
        count == 2 -> if (landscape) 2 else 1
        count <= 4 -> 2
        else -> if (landscape) 4 else 2
    }

    fun endedText(reason: String?): String = when (reason) {
        "no_answer" -> "No one joined"
        "everyone_left" -> "Call ended"
        "full" -> "This call is full"
        "too_long" -> "Call ended"
        null, "" -> "Call ended"
        else -> "Call ended"
    }

    /** Short status for one tile. */
    fun linkText(link: GroupPeerLink?, connected: Boolean): String = when {
        !connected -> "Joining…"
        link == GroupPeerLink.connected -> ""
        link == GroupPeerLink.reconnecting -> "Reconnecting…"
        link == GroupPeerLink.failed -> "Can't reach"
        else -> "Connecting…"
    }
}
