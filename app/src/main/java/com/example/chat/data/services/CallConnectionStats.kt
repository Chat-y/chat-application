package com.example.chat.data.services

import java.util.Locale

/**
 * One entry of WebRTC's standard statistics report (getStats), copied out of the native object so the call screen
 * can read it on any thread and tests can build it by hand. [members] holds numbers, strings and booleans exactly
 * as WebRTC reports them (an unsigned 64-bit counter arrives as a BigInteger).
 */
data class CallRtcStat(
    val id: String,
    val type: String,
    val timestampUs: Double,
    val members: Map<String, Any?>,
)

/** A live call that can report its connection numbers. Read only while someone looks at them. */
interface CallConnectionStatsSource {
    /** Answers once, on a WebRTC thread, with the current report; an empty list when there is no connection. */
    fun readConnectionStats(onResult: (List<CallRtcStat>) -> Unit)
}

/** How the call's media travels: straight between the two phones, or through the server. */
enum class CallMediaPath { direct, relayed, unknown }

/** A video stream's size and frame rate as measured, not as requested. */
data class CallVideoFormat(val width: Int, val height: Int, val fps: Int?)

/** The numbers the Connection health sheet shows, worked out from two reports about one second apart. */
data class CallConnectionHealth(
    /** Kilobits per second right now. Null until two reports exist. */
    val sendKbps: Int?,
    val receiveKbps: Int?,
    /** Everything sent and received on this call so far, packet headers included. */
    val sentBytes: Long,
    val receivedBytes: Long,
    val roundTripMs: Int?,
    /** Packets lost on the way to this phone, as a percentage of those that should have arrived. */
    val incomingLossPercent: Double?,
    /** Packets lost on the way to the other phone, as their side reports it. */
    val outgoingLossPercent: Double?,
    val jitterMs: Int?,
    val audioCodec: String?,
    val videoCodec: String?,
    val sentVideo: CallVideoFormat?,
    val receivedVideo: CallVideoFormat?,
    val path: CallMediaPath,
    /** UDP or TCP, from the connection in use. */
    val protocol: String?,
)

/** Turns raw getStats reports into the plain numbers people read. Pure, so it is tested on the JVM. */
object CallConnectionHealthMapper {

    fun map(current: List<CallRtcStat>, previous: List<CallRtcStat>?): CallConnectionHealth {
        val byId = current.associateBy { it.id }
        val transport = current.firstOrNull { it.type == "transport" && it.str("selectedCandidatePairId") != null }
            ?: current.firstOrNull { it.type == "transport" }
        val pair = transport?.str("selectedCandidatePairId")?.let { byId[it] }
            ?: current.firstOrNull { it.type == "candidate-pair" && it.bool("selected") == true }
            ?: current.filter { it.type == "candidate-pair" && it.str("state") == "succeeded" && it.bool("nominated") == true }
                .maxByOrNull { it.num("bytesReceived") ?: 0.0 }

        val sent = totalBytes(current, "bytesSent", transport, pair)
        val received = totalBytes(current, "bytesReceived", transport, pair)
        var sendKbps: Int? = null
        var receiveKbps: Int? = null
        if (previous != null) {
            val before = previous.associateBy { it.id }
            val prevTransport = transport?.let { before[it.id] }
            val prevPair = pair?.let { before[it.id] }
            val now = (if (prevTransport != null) transport else pair)?.timestampUs
            val then = (prevTransport ?: prevPair)?.timestampUs
            if (now != null && then != null && now > then) {
                val seconds = (now - then) / 1_000_000.0
                val prevSent = totalBytes(previous, "bytesSent", prevTransport, prevPair)
                val prevReceived = totalBytes(previous, "bytesReceived", prevTransport, prevPair)
                sendKbps = kbps(sent - prevSent, seconds)
                receiveKbps = kbps(received - prevReceived, seconds)
            }
        }

        val rtt = pair?.num("currentRoundTripTime")
            ?: current.filter { it.type == "remote-inbound-rtp" }.mapNotNull { it.num("roundTripTime") }.maxOrNull()

        val inbound = current.filter { it.type == "inbound-rtp" }
        val outbound = current.filter { it.type == "outbound-rtp" }
        val audioIn = inbound.firstOrNull { it.kind() == "audio" }
        val videoIn = inbound.firstOrNull { it.kind() == "video" }
        val videoOut = outbound.filter { it.kind() == "video" }.maxByOrNull { it.num("frameWidth") ?: 0.0 }
        val audioOut = outbound.firstOrNull { it.kind() == "audio" }

        val incomingLoss = incomingLoss(inbound, previous?.filter { it.type == "inbound-rtp" })
        val outgoingLoss = current.filter { it.type == "remote-inbound-rtp" }.mapNotNull { it.num("fractionLost") }
            .maxOrNull()?.let { (it * 100.0).coerceIn(0.0, 100.0) }
        val jitter = audioIn?.num("jitter") ?: videoIn?.num("jitter")

        val local = pair?.str("localCandidateId")?.let { byId[it] }
        val remote = pair?.str("remoteCandidateId")?.let { byId[it] }
        val path = when {
            local == null && remote == null -> CallMediaPath.unknown
            local?.str("candidateType") == "relay" || remote?.str("candidateType") == "relay" -> CallMediaPath.relayed
            else -> CallMediaPath.direct
        }

        return CallConnectionHealth(
            sendKbps = sendKbps,
            receiveKbps = receiveKbps,
            sentBytes = sent,
            receivedBytes = received,
            roundTripMs = rtt?.let { (it * 1000.0).toInt() },
            incomingLossPercent = incomingLoss,
            outgoingLossPercent = outgoingLoss,
            jitterMs = jitter?.let { (it * 1000.0).toInt() },
            audioCodec = codecName(byId, audioIn ?: audioOut),
            videoCodec = codecName(byId, videoIn ?: videoOut),
            sentVideo = videoOut?.let(::videoFormat),
            receivedVideo = videoIn?.let(::videoFormat),
            path = path,
            protocol = (local?.str("relayProtocol") ?: local?.str("protocol"))?.uppercase(Locale.US),
        )
    }

    private fun totalBytes(stats: List<CallRtcStat>, key: String, transport: CallRtcStat?, pair: CallRtcStat?): Long {
        transport?.num(key)?.let { return it.toLong() }
        pair?.num(key)?.let { return it.toLong() }
        val sending = key == "bytesSent"
        val rtpType = if (sending) "outbound-rtp" else "inbound-rtp"
        val header = if (sending) "headerBytesSent" else "headerBytesReceived"
        return stats.filter { it.type == rtpType }.sumOf { (it.num(key) ?: 0.0) + (it.num(header) ?: 0.0) }.toLong()
    }

    private fun kbps(bytes: Long, seconds: Double): Int =
        if (seconds <= 0.0) 0 else (bytes.coerceAtLeast(0L) * 8.0 / seconds / 1000.0).toInt()

    /** Over the last second when an earlier report exists, otherwise over the whole call. */
    private fun incomingLoss(now: List<CallRtcStat>, before: List<CallRtcStat>?): Double? {
        fun counts(list: List<CallRtcStat>) =
            list.associate { it.id to ((it.num("packetsLost") ?: 0.0).coerceAtLeast(0.0) to (it.num("packetsReceived") ?: 0.0)) }
        val current = counts(now)
        if (current.isEmpty()) return null
        val earlier = before?.let(::counts).orEmpty()
        var lost = 0.0
        var got = 0.0
        for ((id, value) in current) {
            val (l0, r0) = earlier[id] ?: (0.0 to 0.0)
            lost += (value.first - l0).coerceAtLeast(0.0)
            got += (value.second - r0).coerceAtLeast(0.0)
        }
        if (lost + got <= 0.0) {
            // Nothing new arrived in the last second: fall back to the whole call so far.
            lost = current.values.sumOf { it.first }
            got = current.values.sumOf { it.second }
            if (lost + got <= 0.0) return null
        }
        return lost * 100.0 / (lost + got)
    }

    private fun codecName(byId: Map<String, CallRtcStat>, rtp: CallRtcStat?): String? {
        val mime = rtp?.str("codecId")?.let { byId[it] }?.str("mimeType") ?: return null
        val name = mime.substringAfter('/')
        return when (name.lowercase(Locale.US)) {
            "opus" -> "Opus"
            "h264" -> "H.264"
            "h265" -> "H.265"
            else -> name.uppercase(Locale.US)
        }
    }

    private fun videoFormat(rtp: CallRtcStat): CallVideoFormat? {
        val w = rtp.num("frameWidth")?.toInt() ?: return null
        val h = rtp.num("frameHeight")?.toInt() ?: return null
        if (w <= 0 || h <= 0) return null
        return CallVideoFormat(w, h, rtp.num("framesPerSecond")?.let { Math.round(it).toInt() })
    }

    private fun CallRtcStat.kind(): String? = str("kind") ?: str("mediaType")
    private fun CallRtcStat.str(key: String): String? = members[key]?.toString()?.takeIf { it.isNotEmpty() }
    private fun CallRtcStat.bool(key: String): Boolean? = when (val v = members[key]) {
        is Boolean -> v
        is String -> v.toBooleanStrictOrNull()
        else -> null
    }
    private fun CallRtcStat.num(key: String): Double? = when (val v = members[key]) {
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull()
        else -> null
    }?.takeIf { !it.isNaN() && !it.isInfinite() }
}

/** Words and units for the Connection health sheet. */
object CallConnectionHealthText {
    fun rate(kbps: Int?): String = when {
        kbps == null -> "Measuring…"
        kbps >= 1000 -> String.format(Locale.US, "%.1f Mbps", kbps / 1000.0)
        else -> "$kbps kbps"
    }

    fun total(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return when {
            mb >= 1024.0 -> String.format(Locale.US, "%.2f GB", mb / 1024.0)
            mb >= 100.0 -> String.format(Locale.US, "%.0f MB", mb)
            mb >= 10.0 -> String.format(Locale.US, "%.1f MB", mb)
            else -> String.format(Locale.US, "%.2f MB", mb)
        }
    }

    fun loss(percent: Double?): String = when {
        percent == null -> "—"
        percent > 0.0 && percent < 0.1 -> "Under 0.1%"
        else -> String.format(Locale.US, "%.1f%%", percent)
    }

    fun millis(ms: Int?): String = ms?.let { "$it ms" } ?: "—"

    fun path(path: CallMediaPath): String = when (path) {
        CallMediaPath.direct -> "Direct, phone to phone"
        CallMediaPath.relayed -> "Relayed through the server"
        CallMediaPath.unknown -> "Checking…"
    }

    fun video(format: CallVideoFormat?): String =
        format?.let { f -> "${f.width} × ${f.height}" + (f.fps?.let { " · $it fps" } ?: "") } ?: "—"

    /** One word for the whole picture, from the numbers that hurt a call most. */
    fun verdict(health: CallConnectionHealth): String {
        val loss = maxOf(health.incomingLossPercent ?: 0.0, health.outgoingLossPercent ?: 0.0)
        val rtt = health.roundTripMs ?: 0
        return when {
            loss >= 10.0 || rtt >= 600 -> "Poor"
            loss >= 3.0 || rtt >= 300 -> "Fair"
            loss >= 1.0 || rtt >= 150 -> "Good"
            else -> "Excellent"
        }
    }
}
