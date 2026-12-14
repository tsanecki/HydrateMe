package se.napisz.hydrateme

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.roundToInt

internal const val MIN_GOAL = 500
internal const val MAX_GOAL = 5000

internal enum class ProfileSex(val label: String, val baseMl: Int) {
    FEMALE("Kobieta", 1500),
    MALE("Mężczyzna", 2000),
    UNSPECIFIED("Bez wyboru", 1750)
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
    val reminders: Boolean = true
) {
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
    fun amount(goalMl: Int, totalMl: Int): Int {
        val remaining = (goalMl - totalMl).coerceAtLeast(0)
        return ((remaining + remainingSlots - 1) / remainingSlots).coerceAtMost(500)
    }
}

internal data class DayTotal(val ml: Int, val goalMl: Int) {
    val reached: Boolean get() = ml >= goalMl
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
