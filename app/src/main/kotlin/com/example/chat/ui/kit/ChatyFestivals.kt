package com.example.chat.ui.kit

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import java.time.LocalDate
import java.time.MonthDay
import kotlin.math.sin

/**
 * Festivals and how the app dresses for them: the island picks up the one that falls on today's date. Fixed-date
 * festivals are listed here; festivals whose date moves each year come from [FestivalCalendar].
 */
object ChatyFestivals {
    enum class Particles { Snow, Confetti, Hearts, Petals, Embers, Kites, Fireworks, Diyas, Colors, Lanterns, Stars, Candles }

    data class Festival(val id: String, val name: String, val greeting: String, val emoji: String,
        val from: MonthDay, val to: MonthDay, val colors: List<Color>, val particles: Particles)

    /** Every festival the app knows, fixed and movable, for settings and previews. */
    val all: List<Festival> get() = fixed + FestivalCalendar.movableFestivals

    val fixed = listOf(
        Festival("christmas", "Christmas", "Merry Christmas", "🎄", MonthDay.of(12, 24), MonthDay.of(12, 26),
            listOf(Color(0xFFFFFFFF), Color(0xFFE53935), Color(0xFF2E7D32)), Particles.Snow),
        Festival("epiphany", "Epiphany", "Blessed Epiphany", "✨", MonthDay.of(1, 6), MonthDay.of(1, 6),
            listOf(Color(0xFFFFD54F), Color(0xFF5C6BC0), Color(0xFFFFFFFF)), Particles.Stars),
        Festival("all_saints", "All Saints' Day", "Peace on All Saints' Day", "🕯️", MonthDay.of(11, 1), MonthDay.of(11, 1),
            listOf(Color(0xFFFFE082), Color(0xFFFFFFFF)), Particles.Candles),
        Festival("new_year", "New Year", "Happy New Year", "🎆", MonthDay.of(12, 31), MonthDay.of(1, 1),
            listOf(Color(0xFFFFD54F), Color(0xFFFF7043), Color(0xFF4FC3F7), Color(0xFFBA68C8)), Particles.Fireworks),
        // Makar Sankranti follows the sun (the ingress into Makara), so its date is nearly fixed: Jan 14 or 15.
        Festival("sankranti", "Sankranti", "Happy Sankranti", "🪁", MonthDay.of(1, 13), MonthDay.of(1, 16),
            listOf(Color(0xFFFFB300), Color(0xFFE65100), Color(0xFF43A047), Color(0xFF29B6F6)), Particles.Kites),
        Festival("vishu", "Vishu, Baisakhi and Bihu", "Happy Vishu, Baisakhi and Bihu", "🌼", MonthDay.of(4, 14), MonthDay.of(4, 14),
            listOf(Color(0xFFFFD600), Color(0xFFFF9100), Color(0xFF66BB6A)), Particles.Petals),
        Festival("republic_day", "Republic Day", "Happy Republic Day", "🇮🇳", MonthDay.of(1, 26), MonthDay.of(1, 26),
            listOf(Color(0xFFFF9933), Color(0xFFFFFFFF), Color(0xFF138808)), Particles.Confetti),
        Festival("valentines", "Valentine's Day", "Happy Valentine's Day", "💝", MonthDay.of(2, 14), MonthDay.of(2, 14),
            listOf(Color(0xFFE91E63), Color(0xFFFF80AB), Color(0xFFF8BBD0)), Particles.Hearts),
        Festival("independence_day", "Independence Day", "Happy Independence Day", "🇮🇳", MonthDay.of(8, 15), MonthDay.of(8, 15),
            listOf(Color(0xFFFF9933), Color(0xFFFFFFFF), Color(0xFF138808)), Particles.Confetti),
        Festival("halloween", "Halloween", "Happy Halloween", "🎃", MonthDay.of(10, 31), MonthDay.of(10, 31),
            listOf(Color(0xFFFF6D00), Color(0xFF7E57C2), Color(0xFFFFAB40)), Particles.Embers),
        Festival("new_years_eve", "New Year's Eve", "See you in the new year", "🎆", MonthDay.of(12, 30), MonthDay.of(12, 30),
            listOf(Color(0xFFFFD54F), Color(0xFF4FC3F7)), Particles.Fireworks),
    )

    fun on(date: LocalDate = LocalDate.now()): Festival? {
        // Festivals whose date moves each year come first, from the calendar engine below.
        FestivalCalendar.movable(date).let { if (it != null) return it }
        val md = MonthDay.from(date)
        return fixed.firstOrNull { f ->
            if (!f.from.isAfter(f.to)) !md.isBefore(f.from) && !md.isAfter(f.to)
            else !md.isBefore(f.from) || !md.isAfter(f.to) // spans the new year
        }
    }
}

/** Light festive particles drifting across a surface such as the dock. Holds still with reduced motion. */
@Composable
fun ChatyFestivalParticles(festival: ChatyFestivals.Festival, modifier: Modifier = Modifier, count: Int = 18) {
    val still = rememberChatyReduceMotion()
    val motion = rememberInfiniteTransition(label = "festival")
    val t by motion.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "festivalTime")
    val seeds = remember(festival.id, count) { List(count) { i -> Triple((i * 0.6180339f) % 1f, ((i * 7 + 3) % 11) / 11f, i % festival.colors.size) } }
    Canvas(modifier) {
        val time = if (still) 0.35f else t
        seeds.forEachIndexed { i, (sx, speed, ci) ->
            val p = (time * (0.6f + speed) + sx) % 1f
            val x = size.width * ((sx + 0.04f * sin((p * 6f + i) * 1.3f)) % 1f)
            val y = size.height * p
            val color = festival.colors[ci].copy(alpha = 0.55f)
            val s = 2.2f + 2.2f * speed
            when (festival.particles) {
                ChatyFestivals.Particles.Snow -> drawCircle(Color.White.copy(alpha = 0.75f), s * density / 1.6f, Offset(x, y))
                ChatyFestivals.Particles.Confetti, ChatyFestivals.Particles.Petals ->
                    rotate(p * 720f + i * 40f, Offset(x, y)) { drawRect(color, Offset(x - s, y - s / 2f), Size(s * 2.2f, s)) }
                ChatyFestivals.Particles.Hearts -> drawCircle(color, s * 1.2f, Offset(x, y))
                ChatyFestivals.Particles.Embers -> drawCircle(color.copy(alpha = 0.7f * (1f - p)), s, Offset(x, y))
                else -> drawCircle(color, s, Offset(x, y))
            }
        }
    }
}

/** Festival decorations are on unless the person turns them off. */
fun festivalDecorationsOn(context: android.content.Context): Boolean =
    context.getSharedPreferences("chaty_festivals", android.content.Context.MODE_PRIVATE).getBoolean("decorations", true)

/** Greets the festival once a day in the island, if the island is running. */
fun greetFestivalInIsland(context: android.content.Context) {
    if (!festivalDecorationsOn(context)) return
    val f = ChatyFestivals.on() ?: return
    val prefs = context.getSharedPreferences("chaty_festivals", android.content.Context.MODE_PRIVATE)
    val key = f.id + ":" + LocalDate.now()
    if (prefs.getString("greeted", null) == key) return
    prefs.edit().putString("greeted", key).apply()
    runCatching {
        com.example.chat.island.engine.IslandController.onMain {
            flash(com.example.chat.island.engine.IslandMode.Notification(app = "Chaty", title = "${f.emoji} ${f.greeting}",
                text = "From everyone at Chaty", brief = true), durationMs = 6000)
        }
    }
}


/**
 * Festivals whose date moves each year (owner, 2026-12-25):
 *  - Christian dates from Easter, computed for any year (the Gregorian computus).
 *  - Islamic dates from the Umm al-Qura Hijri calendar, computed for any year, with an optional -1/0/+1 day
 *    offset ("hijri_offset") for local moon sighting.
 *  - Hindu lunisolar dates from a table of published dates. The table covers 2027 (the dates the owner sent);
 *    a year missing from the table simply shows no decoration for those festivals rather than a guessed date.
 */
object FestivalCalendar {
    private fun f(id: String, name: String, greeting: String, emoji: String, colors: List<Color>, p: ChatyFestivals.Particles) =
        ChatyFestivals.Festival(id, name, greeting, emoji, MonthDay.of(1, 1), MonthDay.of(1, 1), colors, p)

    private val diwali = f("diwali", "Diwali", "Happy Diwali", "🪔", listOf(Color(0xFFFFB300), Color(0xFFFF6F00), Color(0xFFFFF59D)), ChatyFestivals.Particles.Diyas)
    private val holi = f("holi", "Holi", "Happy Holi", "🎨", listOf(Color(0xFFE91E63), Color(0xFF00BCD4), Color(0xFFFFEB3B), Color(0xFF8BC34A), Color(0xFF9C27B0)), ChatyFestivals.Particles.Colors)
    private val shivaratri = f("shivaratri", "Maha Shivaratri", "Om Namah Shivaya", "🔱", listOf(Color(0xFF90CAF9), Color(0xFFFFFFFF)), ChatyFestivals.Particles.Stars)
    private val ugadi = f("ugadi", "Ugadi and Gudi Padwa", "Happy Ugadi", "🌿", listOf(Color(0xFF66BB6A), Color(0xFFFFCA28)), ChatyFestivals.Particles.Petals)
    private val ramNavami = f("ram_navami", "Ram Navami", "Happy Ram Navami", "🏹", listOf(Color(0xFFFF9800), Color(0xFFFFE082)), ChatyFestivals.Particles.Petals)
    private val hanuman = f("hanuman_jayanti", "Hanuman Jayanti", "Happy Hanuman Jayanti", "🚩", listOf(Color(0xFFFF7043), Color(0xFFFFCC80)), ChatyFestivals.Particles.Petals)
    private val rakhi = f("raksha_bandhan", "Raksha Bandhan", "Happy Raksha Bandhan", "🧵", listOf(Color(0xFFFFC107), Color(0xFFE91E63)), ChatyFestivals.Particles.Petals)
    private val janmashtami = f("janmashtami", "Krishna Janmashtami", "Happy Janmashtami", "🪈", listOf(Color(0xFF42A5F5), Color(0xFFFFD54F)), ChatyFestivals.Particles.Stars)
    private val ganesh = f("ganesh_chaturthi", "Ganesh Chaturthi", "Ganpati Bappa Morya", "🐘", listOf(Color(0xFFFF8F00), Color(0xFFD81B60)), ChatyFestivals.Particles.Petals)
    private val onam = f("onam", "Onam", "Happy Onam", "🌸", listOf(Color(0xFFFFEB3B), Color(0xFFFF5722), Color(0xFF8BC34A)), ChatyFestivals.Particles.Petals)
    private val navratri = f("navratri", "Navratri", "Happy Navratri", "💃", listOf(Color(0xFFE53935), Color(0xFFFFB300), Color(0xFF8E24AA)), ChatyFestivals.Particles.Colors)
    private val dussehra = f("dussehra", "Dussehra", "Happy Dussehra", "🏹", listOf(Color(0xFFFF6F00), Color(0xFFFFD54F)), ChatyFestivals.Particles.Embers)
    private val pongal = f("pongal", "Pongal", "Happy Pongal", "🌾", listOf(Color(0xFFFFB300), Color(0xFF43A047)), ChatyFestivals.Particles.Kites)
    private val chhath = f("chhath", "Chhath Puja", "Happy Chhath Puja", "🌅", listOf(Color(0xFFFF7043), Color(0xFFFFD54F)), ChatyFestivals.Particles.Diyas)
    private val karwa = f("karwa_chauth", "Karwa Chauth", "Happy Karwa Chauth", "🌕", listOf(Color(0xFFFFE082), Color(0xFFE53935)), ChatyFestivals.Particles.Stars)
    private val vasant = f("vasant_panchami", "Vasant Panchami", "Happy Vasant Panchami", "🌼", listOf(Color(0xFFFFEB3B), Color(0xFFFFFFFF)), ChatyFestivals.Particles.Petals)

    private val ramadan = f("ramadan", "Ramadan", "Ramadan Kareem", "🌙", listOf(Color(0xFFFFE082), Color(0xFF26A69A), Color(0xFFFFFFFF)), ChatyFestivals.Particles.Lanterns)
    private val eidFitr = f("eid_al_fitr", "Eid al-Fitr", "Eid Mubarak", "🌙", listOf(Color(0xFFFFD54F), Color(0xFF26A69A), Color(0xFFFFFFFF)), ChatyFestivals.Particles.Lanterns)
    private val eidAdha = f("eid_al_adha", "Eid al-Adha", "Eid al-Adha Mubarak", "🌙", listOf(Color(0xFFFFD54F), Color(0xFF00897B)), ChatyFestivals.Particles.Lanterns)
    private val hijriNewYear = f("hijri_new_year", "Islamic New Year", "Happy Islamic New Year", "🌙", listOf(Color(0xFFB2DFDB), Color(0xFFFFFFFF)), ChatyFestivals.Particles.Stars)
    private val mawlid = f("mawlid", "Milad-un-Nabi", "Blessed Mawlid", "🕌", listOf(Color(0xFF66BB6A), Color(0xFFFFFFFF)), ChatyFestivals.Particles.Lanterns)
    private val shabeBarat = f("shab_e_barat", "Shab-e-Barat", "Blessed Shab-e-Barat", "✨", listOf(Color(0xFFFFE082), Color(0xFF9FA8DA)), ChatyFestivals.Particles.Candles)

    private val ashWednesday = f("ash_wednesday", "Ash Wednesday", "A blessed Lent", "✝️", listOf(Color(0xFFB0BEC5), Color(0xFF8D6E63)), ChatyFestivals.Particles.Candles)
    private val goodFriday = f("good_friday", "Good Friday", "A peaceful Good Friday", "✝️", listOf(Color(0xFFB0BEC5), Color(0xFF7E57C2)), ChatyFestivals.Particles.Candles)
    private val easter = f("easter", "Easter", "Happy Easter", "🐣", listOf(Color(0xFFFFF59D), Color(0xFFCE93D8), Color(0xFFA5D6A7), Color(0xFF81D4FA)), ChatyFestivals.Particles.Petals)
    private val pentecost = f("pentecost", "Pentecost", "Blessed Pentecost", "🕊️", listOf(Color(0xFFFF7043), Color(0xFFFFFFFF)), ChatyFestivals.Particles.Embers)

    val movableFestivals: List<ChatyFestivals.Festival> = listOf(diwali, holi, shivaratri, ugadi, ramNavami, hanuman, rakhi, janmashtami,
        ganesh, onam, navratri, dussehra, pongal, chhath, karwa, vasant, ramadan, eidFitr, eidAdha, hijriNewYear, mawlid, shabeBarat,
        ashWednesday, goodFriday, easter, pentecost)

    /** Published dates for Hindu lunisolar festivals: festival id to (year to list of days). */
    private val hinduTable: Map<String, Map<Int, List<LocalDate>>> = mapOf(
        "pongal" to mapOf(2027 to listOf(LocalDate.of(2027, 1, 15))),
        "vasant_panchami" to mapOf(2027 to listOf(LocalDate.of(2027, 2, 11))),
        "shivaratri" to mapOf(2027 to listOf(LocalDate.of(2027, 3, 6))),
        "holi" to mapOf(2027 to listOf(LocalDate.of(2027, 3, 21), LocalDate.of(2027, 3, 22))),
        "ugadi" to mapOf(2027 to listOf(LocalDate.of(2027, 4, 7))),
        "ram_navami" to mapOf(2027 to listOf(LocalDate.of(2027, 4, 15))),
        "hanuman_jayanti" to mapOf(2027 to listOf(LocalDate.of(2027, 4, 20))),
        "raksha_bandhan" to mapOf(2027 to listOf(LocalDate.of(2027, 8, 17))),
        "janmashtami" to mapOf(2027 to listOf(LocalDate.of(2027, 8, 25))),
        "ganesh_chaturthi" to mapOf(2027 to listOf(LocalDate.of(2027, 9, 4))),
        "onam" to mapOf(2027 to listOf(LocalDate.of(2027, 9, 12))),
        "navratri" to mapOf(2027 to (0..8).map { LocalDate.of(2027, 9, 30).plusDays(it.toLong()) }),
        "dussehra" to mapOf(2027 to listOf(LocalDate.of(2027, 10, 9))),
        "karwa_chauth" to mapOf(2027 to listOf(LocalDate.of(2027, 10, 18))),
        "diwali" to mapOf(2027 to (0..4).map { LocalDate.of(2027, 10, 27).plusDays(it.toLong()) }),
        "chhath" to mapOf(2027 to listOf(LocalDate.of(2027, 11, 4))),
    )

    /** Western Easter Sunday for [year] (Anonymous Gregorian algorithm). */
    fun easterSunday(year: Int): LocalDate {
        val a = year % 19; val b = year / 100; val c = year % 100; val d = b / 4; val e = b % 4
        val f = (b + 8) / 25; val g = (b - f + 1) / 3; val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4; val k = c % 4; val l = (32 + 2 * e + 2 * i - h - k) % 7; val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31; val day = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(year, month, day)
    }

    /** Islamic (Umm al-Qura) month and day of [date], shifted by the person's moon-sighting offset. */
    private fun hijri(date: LocalDate, offsetDays: Int): Pair<Int, Int>? = runCatching {
        val cal = android.icu.util.IslamicCalendar()
        cal.calculationType = android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        val shifted = date.minusDays(offsetDays.toLong())
        val g = java.util.GregorianCalendar(shifted.year, shifted.monthValue - 1, shifted.dayOfMonth, 12, 0)
        cal.timeInMillis = g.timeInMillis
        (cal.get(android.icu.util.Calendar.MONTH) + 1) to cal.get(android.icu.util.Calendar.DAY_OF_MONTH)
    }.getOrNull()

    /** The person's Hijri offset (-1, 0 or +1), set in festival settings. */
    var hijriOffset: Int = 0

    fun movable(date: LocalDate): ChatyFestivals.Festival? {
        val e = easterSunday(date.year)
        when (date) {
            e.minusDays(46) -> return ashWednesday
            e.minusDays(2) -> return goodFriday
            e, e.plusDays(1) -> return easter
            e.plusDays(49) -> return pentecost
            else -> Unit
        }
        hijri(date, hijriOffset)?.let { (m, d) ->
            when {
                m == 10 && d in 1..3 -> return eidFitr
                m == 12 && d in 10..12 -> return eidAdha
                m == 1 && d == 1 -> return hijriNewYear
                m == 3 && d == 12 -> return mawlid
                m == 8 && d == 15 -> return shabeBarat
                m == 9 -> return ramadan
                else -> Unit
            }
        }
        for ((id, years) in hinduTable) {
            if (years[date.year]?.contains(date) == true) return movableFestivals.firstOrNull { it.id == id }
        }
        return null
    }
}
