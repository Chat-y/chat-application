package com.example.chat.ui.chats

import com.example.chat.ui.chats.home.HomeFormatters
import java.time.Instant
import java.time.ZoneId

/** Chat-header presence line (research 5.2): the server decides what a
 *  viewer may see - online, an exact last-seen instant, or a Telegram-style
 *  approximation bucket when the target hides presence. Fail-closed: an
 *  unknown bucket or no data yields no line at all. Typing already replaces
 *  this text in the header, so it is not handled here. */
object PresenceLineLogic {

    /** WhatsApp/Telegram-style wording for the server's approximation
     *  buckets (report 5.2). Unknown buckets hide the line. */
    fun approxBucketText(bucket: String?): String? = when (bucket) {
        "recently" -> "last seen recently"
        "within_week" -> "last seen within a week"
        "within_month" -> "last seen within a month"
        "long_ago" -> "last seen a long time ago"
        else -> null
    }

    /** The server's last_seen_at as an instant. Newer servers send UTC with a
     *  trailing Z; older ones sent naive UTC ("2026-12-29T03:29:05.123456"),
     *  which Instant.parse rejected, so the header lost the time. Accept both,
     *  plus an explicit offset. Null for anything unreadable (fail-closed). */
    fun parseServerInstant(value: String?): Instant? {
        if (value.isNullOrBlank()) return null
        return runCatching { Instant.parse(value) }.getOrNull()
            ?: runCatching { java.time.OffsetDateTime.parse(value).toInstant() }.getOrNull()
            ?: runCatching { java.time.LocalDateTime.parse(value).toInstant(java.time.ZoneOffset.UTC) }.getOrNull()
    }

    /** Precedence mirrors the server's: an online target is simply "online";
     *  an approximation beats a stale exact instant (the server only sends
     *  one of them, but live events and the one-shot fetch can race). */
    fun headerText(
        online: Boolean,
        lastSeen: Instant?,
        approxBucket: String?,
        now: Instant = Instant.now(),
        zone: ZoneId = ZoneId.systemDefault(),
        is24Hour: Boolean? = null,
    ): String? {
        if (online) return "online"
        approxBucketText(approxBucket)?.let { return it }
        if (lastSeen != null) {
            return HomeFormatters.formatLastSeen(lastSeen, now, zone, is24Hour = is24Hour).ifEmpty { null }
        }
        return null
    }
}
