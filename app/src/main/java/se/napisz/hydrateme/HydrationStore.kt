package se.napisz.hydrateme

import android.content.Context
import java.time.LocalDate

internal class HydrationStore(context: Context) {
    val preferences = context.getSharedPreferences("hydration", Context.MODE_PRIVATE)

    fun settings(): HydrationSettings? {
        if (!preferences.contains("goal")) return null
        return HydrationSettings(
            sex = ProfileSex.entries.firstOrNull { it.name == preferences.getString("sex", null) }
                ?: ProfileSex.UNSPECIFIED,
            weight = preferences.getString("weight", "").orEmpty(),
            age = preferences.getString("age", "").orEmpty(),
            physicalWork = preferences.getBoolean("physical_work", false),
            goalMl = preferences.getInt("goal", 2000),
            wakeMinute = preferences.getInt("wake", 420),
            sleepMinute = preferences.getInt("sleep", 1320),
            reminders = preferences.getBoolean("reminders", true),
            units = HydrationUnits.entries.firstOrNull { it.name == preferences.getString("units", null) }
                ?: HydrationUnits.METRIC,
            customGlassMl = preferences.getString("glass_ml", null)?.toDoubleOrNull()
                ?.takeIf(::isValidGlassMl)
        )
    }

    fun save(settings: HydrationSettings, day: LocalDate) {
        val editor = preferences.edit()
            .putString("sex", settings.sex.name)
            .putString("weight", settings.weight)
            .putString("age", settings.age)
            .putBoolean("physical_work", settings.physicalWork)
            .putInt("goal", settings.goalMl)
            .putInt("wake", settings.wakeMinute)
            .putInt("sleep", settings.sleepMinute)
            .putBoolean("reminders", settings.reminders)
            .putString("units", settings.units.name)
            .putString("glass_ml", settings.customGlassMl?.toString())
        if (!preferences.contains("started")) editor.putLong("started", day.toEpochDay())
        val total = day(day)
        if (total != null) editor.putString(dayKey(day), encode(total.copy(goalMl = settings.goalMl)))
        editor.apply()
    }

    fun day(date: LocalDate): DayTotal? = decode(preferences.getString(dayKey(date), null))

    fun add(date: LocalDate, differenceMl: Double, goalMl: Int) {
        val previous = day(date)?.microliters ?: 0L
        val total = (previous + differenceMl.toMicroliters()).coerceAtLeast(0L)
        preferences.edit().putString(dayKey(date), encode(DayTotal(total, goalMl))).apply()
    }

    fun history(): HydrationHistory {
        val start = preferences.getLong("started", Long.MIN_VALUE).takeUnless { it == Long.MIN_VALUE }
            ?.let(LocalDate::ofEpochDay)
        val days = preferences.all.mapNotNull { (key, value) ->
            if (!key.startsWith(DAY_PREFIX)) return@mapNotNull null
            val epoch = key.removePrefix(DAY_PREFIX).toLongOrNull() ?: return@mapNotNull null
            val day = decode(value as? String) ?: return@mapNotNull null
            LocalDate.ofEpochDay(epoch) to day
        }.toMap()
        return HydrationHistory(start, days)
    }

    private fun dayKey(date: LocalDate) = DAY_PREFIX + date.toEpochDay()

    private fun encode(day: DayTotal): String {
        val ml = if (day.microliters % 1000L == 0L) (day.microliters / 1000L).toString() else day.ml.toString()
        return "$ml:${day.goalMl}"
    }

    private fun decode(value: String?): DayTotal? {
        val parts = value?.split(':', limit = 2) ?: return null
        val ml = parts.firstOrNull()?.toDoubleOrNull()?.takeIf(Double::isFinite) ?: return null
        val goal = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return DayTotal(ml.toMicroliters(), goal)
    }

    private companion object {
        const val DAY_PREFIX = "day_"
    }
}
