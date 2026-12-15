package se.napisz.hydrateme

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.ceil
import kotlin.math.roundToInt

internal const val MIN_GOAL = 500
internal const val MAX_GOAL = 5000

internal enum class ProfileSex(val baseMl: Int) {
    FEMALE(1500),
    MALE(2000),
    UNSPECIFIED(1750)
}

internal fun suggestedGoal(sex: ProfileSex, weight: Double, age: Int, physicalWork: Boolean): Int {
    val mlPerKg = when {
        age < 55 -> 26.25
        age < 75 -> 22.5
        else -> 18.75
    }
    val activityMl = if (physicalWork) 300 else 0
    val estimate = (sex.baseMl + weight * mlPerKg) / 2 + activityMl
    val minimum = if (age >= 65) maxOf(1600, sex.baseMl) else 1200
    return ((estimate / 50).roundToInt() * 50).coerceIn(minimum, 3000)
}

internal data class HydrationSettings(
    val sex: ProfileSex = ProfileSex.UNSPECIFIED,
    val weight: String = "",
    val age: String = "",
    val physicalWork: Boolean = false,
    val goalMl: Int = 2000,
    val wakeMinute: Int = 7 * 60,
    val sleepMinute: Int = 22 * 60,
    val reminders: Boolean = true,
    val units: HydrationUnits = HydrationUnits.METRIC,
    val customGlassMl: Double? = null
) {
    val glassMl: Double get() = customGlassMl ?: units.defaultGlassMl
    val awakeMinutes: Int get() = Math.floorMod(sleepMinute - wakeMinute, 1440)
    val portions: Int get() = ((goalMl + 249) / 250).coerceIn(2, (awakeMinutes / 30).coerceAtLeast(2))

    fun dayAt(time: ZonedDateTime): LocalDate {
        val today = time.toLocalDate()
        val yesterday = today.minusDays(1)
        return if (sleepMinute < wakeMinute && time.toInstant() < endOfDay(yesterday, time.zone)) {
            yesterday
        } else {
            today
        }
    }

    fun plan(day: LocalDate, zone: ZoneId): List<DrinkSlot> {
        val wake = day.atStartOfDay().plusMinutes(wakeMinute.toLong())
        val sleep = endOfDay(day, zone)
        val times = (0 until portions).mapNotNull { index ->
            val offset = awakeMinutes.toLong() * (2 * index + 1) / (2 * portions)
            val localTime = wake.plusMinutes(offset)
            zone.rules.getValidOffsets(localTime).firstOrNull()?.let(localTime::toInstant)
        }.filter { it < sleep }
        return times.mapIndexed { index, at ->
            DrinkSlot(day, at, times.getOrElse(index + 1) { sleep }, times.size - index)
        }
    }

    fun slotForDelivery(scheduled: DrinkSlot, now: ZonedDateTime): DrinkSlot? {
        val time = now.toInstant()
        if (time < scheduled.at) return null
        if (time < scheduled.expiresAt) return scheduled

        // An inexact alarm can arrive after several slots have passed. Deliver only the current one.
        return plan(dayAt(now), now.zone).lastOrNull { slot ->
            slot.at >= scheduled.at && slot.at <= time && time < slot.expiresAt
        }
    }

    private fun endOfDay(day: LocalDate, zone: ZoneId): Instant {
        val sleepDate = if (sleepMinute < wakeMinute) day.plusDays(1) else day
        val sleep = sleepDate.atStartOfDay().plusMinutes(sleepMinute.toLong())
        val transition = zone.rules.getTransition(sleep)
        return if (transition?.isGap == true) transition.instant else sleep.atZone(zone).toInstant()
    }
}

internal data class DrinkSlot(
    val day: LocalDate,
    val at: Instant,
    val expiresAt: Instant,
    val remainingSlots: Int,
    val snoozed: Boolean = false
) {
    fun amount(goalMl: Int, totalMl: Double): Int {
        val remaining = ceil(goalMl - totalMl).toInt().coerceAtLeast(0)
        return ((remaining + remainingSlots - 1) / remainingSlots).coerceAtMost(500)
    }
}

internal fun Double.toMicroliters(): Long = kotlin.math.round(this * 1000).toLong()

internal data class DayTotal(val microliters: Long, val goalMl: Int) {
    val ml: Double get() = microliters / 1000.0
    val reached: Boolean get() = microliters >= goalMl * 1000L
}

internal data class HydrationHistory(val started: LocalDate?, val days: Map<LocalDate, DayTotal>) {
    fun recent(day: LocalDate, length: Int): List<LocalDate> =
        (length - 1 downTo 0).map { day.minusDays(it.toLong()) }
            .filter { started != null && it >= started }

    fun currentStreak(day: LocalDate): Int {
        var date = if (days[day]?.reached == true) day else day.minusDays(1)
        var count = 0
        while (days[date]?.reached == true) {
            count++
            date = date.minusDays(1)
        }
        return count
    }

    fun longestStreak(day: LocalDate): Int {
        var best = 0
        var count = 0
        var previous: LocalDate? = null
        for (date in days.keys.filter { it <= day && days[it]?.reached == true }.sorted()) {
            count = if (previous?.plusDays(1) == date) count + 1 else 1
            best = maxOf(best, count)
            previous = date
        }
        return best
    }
}

internal fun minuteLabel(minute: Int): String =
    (minute / 60).toString().padStart(2, '0') + ":" + (minute % 60).toString().padStart(2, '0')
