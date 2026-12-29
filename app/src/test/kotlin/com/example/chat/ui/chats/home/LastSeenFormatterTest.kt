package com.example.chat.ui.chats.home

import com.example.chat.ui.chats.PresenceLineLogic
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** WhatsApp/Telegram-style last seen: today, yesterday, weekday within the
 *  past week, then day and month, with the year only when it differs. */
class LastSeenFormatterTest {

    private val ist = ZoneId.of("Asia/Kolkata")
    // Tuesday 29 Dec 2026, 14:00 IST.
    private val now = Instant.parse("2026-12-29T08:30:00Z")

    private fun at(localIst: String) = java.time.LocalDateTime.parse(localIst).atZone(ist).toInstant()

    private fun fmt(seen: Instant, is24: Boolean, locale: Locale = Locale.US) =
        HomeFormatters.formatLastSeen(seen, now, ist, is24, locale)

    @Test fun todayTwelveAndTwentyFourHour() {
        assertEquals("last seen today at 8:59 AM", fmt(at("2026-12-29T08:59:00"), false))
        assertEquals("last seen today at 08:59", fmt(at("2026-12-29T08:59:00"), true))
        assertEquals("last seen today at 12:00 AM", fmt(at("2026-12-29T00:00:00"), false))
    }

    @Test fun yesterday() {
        assertEquals("last seen yesterday at 2:30 AM", fmt(at("2026-12-28T02:30:00"), false))
        assertEquals("last seen yesterday at 23:59", fmt(at("2026-12-28T23:59:00"), true))
    }

    @Test fun weekdayWithinThePastWeek() {
        // Two days back is Sunday, six days back is Wednesday.
        assertEquals("last seen Sunday at 6:10 PM", fmt(at("2026-12-27T18:10:00"), false))
        assertEquals("last seen Wednesday at 18:10", fmt(at("2026-12-23T18:10:00"), true))
    }

    @Test fun olderThisYearShowsDayAndMonth() {
        // Seven days back (Tuesday 22 Dec) is no longer a weekday.
        assertEquals("last seen 22 Dec at 9:04 PM", fmt(at("2026-12-22T21:04:00"), false))
        assertEquals("last seen 21 Dec at 21:04", fmt(at("2026-12-21T21:04:00"), true))
        assertEquals("last seen 3 Mar at 7:05 AM", fmt(at("2026-03-03T07:05:00"), false))
    }

    @Test fun earlierYearAddsTheYear() {
        assertEquals("last seen 21 Dec 2025 at 9:04 PM", fmt(at("2025-12-21T21:04:00"), false))
        // Within the week across New Year still uses the weekday.
        val jan2 = Instant.parse("2027-01-02T06:30:00Z")
        assertEquals("last seen Wednesday at 20:00",
            HomeFormatters.formatLastSeen(at("2026-12-30T20:00:00"), jan2, ist, true, Locale.US))
        assertEquals("last seen 20 Dec 2026 at 20:00",
            HomeFormatters.formatLastSeen(at("2026-12-20T20:00:00"), jan2, ist, true, Locale.US))
    }

    @Test fun dayBoundaryFollowsTheLocalZone() {
        // 23:50 IST yesterday is 18:20 UTC; still "yesterday" in India.
        assertEquals("last seen yesterday at 23:50", fmt(Instant.parse("2026-12-28T18:20:00Z"), true))
    }

    @Test fun futureTimeFromClockSkewCountsAsToday() {
        assertEquals("last seen today at 14:05", fmt(now.plusSeconds(300), true))
    }

    @Test fun otherLocalesUseTheirOwnNames() {
        assertEquals("last seen 21 déc. at 21:04", fmt(at("2026-12-21T21:04:00"), true, Locale.FRANCE))
        assertEquals("last seen dimanche at 18:10", fmt(at("2026-12-27T18:10:00"), true, Locale.FRANCE))
    }

    @Test fun nullIsEmpty() {
        assertEquals("", HomeFormatters.formatLastSeen(null, now, ist, true, Locale.US))
    }

    @Test fun headerUsesTheSharedFormatterAndTheServerTime() {
        assertEquals("last seen today at 8:59 AM",
            PresenceLineLogic.headerText(false, at("2026-12-29T08:59:00"), null, now, ist, is24Hour = false))
        assertEquals("online", PresenceLineLogic.headerText(true, null, null, now, ist))
        assertEquals("last seen recently", PresenceLineLogic.headerText(false, null, "recently", now, ist))
    }

    @Test fun serverTimesWithAndWithoutZoneParse() {
        val expected = Instant.parse("2026-12-29T03:29:05.123Z")
        assertEquals(expected, PresenceLineLogic.parseServerInstant("2026-12-29T03:29:05.123Z"))
        // Older servers sent naive UTC.
        assertEquals(expected, PresenceLineLogic.parseServerInstant("2026-12-29T03:29:05.123"))
        assertEquals(expected, PresenceLineLogic.parseServerInstant("2026-12-29T08:59:05.123+05:30"))
        assertNull(PresenceLineLogic.parseServerInstant(null))
        assertNull(PresenceLineLogic.parseServerInstant(""))
        assertNull(PresenceLineLogic.parseServerInstant("yesterday"))
    }
}
