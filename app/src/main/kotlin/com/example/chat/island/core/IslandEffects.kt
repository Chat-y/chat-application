package com.example.chat.island.core

/**
 * Pure behavior cores observed in the Omni Island v1.5 capture (2026-12-09,
 * see docs/dynamic-island-omni/OMNI_CAPTURE_OBSERVATIONS.md). Independent
 * Chaty implementations - behavior parity only, no Omni code. Visual wiring
 * into IslandUi follows after the first CI compile; these classes are the
 * JVM-testable seams.
 */

/** Headphone icon choice for the compact headphone island (Omni "Headphone
 *  icon" chooser: Automatic / In-ear / Headband / Over-ear / Neckband). */
enum class HeadphoneIcon(val key: Int) {
    Automatic(0),
    InEar(1),
    Headband(2),
    OverEar(3),
    Neckband(4);

    companion object {
        fun from(key: Int): HeadphoneIcon = entries.firstOrNull { it.key == key } ?: Automatic

        /** Omni rule: automatic picks in-ear for wireless, headband for wired. */
        fun resolve(choice: HeadphoneIcon, wired: Boolean): HeadphoneIcon =
            if (choice != Automatic) choice else if (wired) Headband else InEar
    }
}

/** Omni "Gets full as it eats": the island swells one step per notification it
 *  eats, up to [maxSteps]; a tap or [resetAfterMs] idle returns it to normal. */
class NotificationSwell(
    private val clock: () -> Long,
    val maxSteps: Int = 4,
    private val resetAfterMs: Long = 20 * 60_000L,
) {
    private var steps = 0
    private var lastEatAt = 0L

    /** Record an eaten notification; returns the new swell step count. */
    fun eat(): Int {
        val now = clock()
        if (now - lastEatAt >= resetAfterMs) steps = 0
        lastEatAt = now
        if (steps < maxSteps) steps++
        return steps
    }

    /** Current swell steps, honouring the idle reset. */
    fun current(): Int {
        if (steps > 0 && clock() - lastEatAt >= resetAfterMs) steps = 0
        return steps
    }

    /** Tapping the island returns it to normal. */
    fun tap() {
        steps = 0
    }

    /** Width multiplier for the capsule: +6% per step, matching the observed
     *  "swells a bit" behaviour (subtle, capped). */
    fun widthFactor(): Float = 1f + 0.06f * current()
}

/** Omni sleep timer: music fades out and stops after the chosen minutes;
 *  volume returns to normal afterwards. Pure time math; the player glue
 *  applies [volumeAt] and stops at [expiredAt]. */
class SleepTimer(
    private val clock: () -> Long,
    private val fadeMs: Long = 30_000L,
) {
    private var endAt = 0L

    /** Start the timer for [minutes]; returns the expiry timestamp. */
    fun start(minutes: Int): Long {
        require(minutes > 0) { "minutes must be positive" }
        endAt = clock() + minutes * 60_000L
        return endAt
    }

    fun cancel() {
        endAt = 0L
    }

    val active: Boolean get() = endAt > 0L && clock() < endAt

    /** True once the timer expired and the player should stop. */
    fun expiredAt(now: Long = clock()): Boolean = endAt > 0L && now >= endAt

    /** Volume multiplier: full until the final [fadeMs], then linear to zero. */
    fun volumeAt(now: Long = clock()): Float {
        if (endAt <= 0L) return 1f
        val remaining = endAt - now
        return when {
            remaining <= 0L -> 0f
            remaining >= fadeMs -> 1f
            else -> remaining.toFloat() / fadeMs
        }
    }
}

/** Omni "Weather": an effect drawn over the capsule (rain, lightning, snow,
 *  sun). None keeps the capsule clean. */
enum class WeatherEffect(val key: Int) {
    None(0),
    Rain(1),
    Lightning(2),
    Snow(3),
    Sun(4);

    companion object {
        fun from(key: Int): WeatherEffect = entries.firstOrNull { it.key == key } ?: None
    }
}

/** Omni island face: the eyes blink on a fixed period with a short close at
 *  the end of each cycle. Pure time math so the renderer stays trivial and
 *  the cadence is unit-tested. */
object Blink {
    const val PERIOD_MS = 4200L
    const val CLOSE_MS = 160L

    /** Eyelid openness in [0,1]: fully open except for a short triangular
     *  close (down then up) at the end of each period. */
    fun openFraction(cycleMs: Long, periodMs: Long = PERIOD_MS, closeMs: Long = CLOSE_MS): Float {
        val t = ((cycleMs % periodMs) + periodMs) % periodMs
        val fromEnd = periodMs - t
        if (fromEnd >= closeMs) return 1f
        val half = closeMs / 2f
        return (kotlin.math.abs(fromEnd - half) / half).coerceIn(0f, 1f)
    }
}

/** Omni "Sound" rows: one tone per island event; "" uses the system default
 *  notification sound. */
enum class SoundEvent(val key: String) {
    Notification("notification"),
    Charging("charging"),
    Unplugged("unplugged"),
    Call("call"),
    Timer("timer"),
    LowBattery("lowbattery");

    companion object {
        fun from(key: String?): SoundEvent = entries.firstOrNull { it.key == key } ?: Notification
    }
}

/** Omni "Time capsule": scroll back through recently eaten notifications.
 *  Pure ring buffer (capacity-bounded, newest retrievable first) so the
 *  retention policy is unit-tested; the engine records, the UI renders. */
class TimeCapsule<T>(val capacity: Int = 50) {
    private val entries = ArrayDeque<T>()

    val size: Int get() = entries.size

    /** Record an entry, evicting the oldest once at capacity. */
    fun record(item: T) {
        if (capacity <= 0) return
        if (entries.size >= capacity) entries.removeFirst()
        entries.addLast(item)
    }

    /** Newest-first, at most [count] entries. */
    fun recent(count: Int = capacity): List<T> = entries.takeLast(count.coerceAtMost(capacity)).reversed()

    fun clear() = entries.clear()
}
