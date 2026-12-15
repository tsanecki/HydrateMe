package se.napisz.hydrateme

import android.content.res.Resources
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.round
import kotlin.math.roundToInt

internal const val MIN_WEIGHT_KG = 30.0
internal const val MAX_WEIGHT_KG = 300.0
private const val ML_PER_US_FL_OZ = 29.5735295625
private const val KG_PER_POUND = 0.45359237

internal enum class HydrationUnits {
    // IMPERIAL is the key used by existing installations for the non-metric option.
    METRIC, IMPERIAL;

    val isMetric: Boolean get() = this == METRIC

    fun weightFromKg(kg: Double): Double = if (isMetric) kg else kg / KG_PER_POUND

    fun weightInKg(weight: Double): Double = if (isMetric) weight else weight * KG_PER_POUND

    fun validatedWeightInKg(weight: Double): Double? {
        val kg = weightInKg(weight)
        val normalized = if (isMetric) kg else round(kg * 1000) / 1000
        return normalized.takeIf { it in MIN_WEIGHT_KG..MAX_WEIGHT_KG }
    }

    val defaultGlassMl: Double get() = exactVolumeInMl(if (isMetric) 250.0 else 8.0)

    fun quickPortionsMl(glassMl: Double): List<Double> {
        val portions = if (isMetric) listOf(330.0, 500.0, 750.0, 150.0) else listOf(4.0, 12.0, 16.0, 24.0)
        return portions.map(::exactVolumeInMl)
            .filter { it.roundToInt() != glassMl.roundToInt() }
            .take(3)
            .sorted()
    }

    fun volumeFromMl(ml: Int): Double = volumeFromMl(ml.toDouble())

    private fun volumeFromMl(ml: Double): Double = if (isMetric) ml else ml / ML_PER_US_FL_OZ

    fun exactVolumeInMl(volume: Double): Double = if (isMetric) volume else volume * ML_PER_US_FL_OZ

    fun volumeInMl(volume: Double): Int = exactVolumeInMl(volume).roundToInt()

    fun weightInput(kg: Double, locale: Locale): String = formatNumber(weightFromKg(kg), locale, 3)

    fun volumeInput(ml: Int, locale: Locale): String = volumeInput(ml.toDouble(), locale)

    fun volumeInput(ml: Double, locale: Locale): String =
        if (isMetric) formatNumber(ml.roundToInt().toDouble(), locale, 0)
        else formatNumber(volumeFromMl(ml), locale, 2)

    fun volume(resources: Resources, ml: Int, large: Boolean = false): String =
        volume(resources, ml.toDouble(), large)

    fun volume(resources: Resources, ml: Double, large: Boolean = false): String {
        val locale = activeLocale(resources.configuration.locales[0])
        return when {
            !isMetric -> resources.getString(R.string.imperial_volume, volumeInput(ml, locale))
            large -> resources.getString(R.string.liters_format, formatNumber(ml / 1000.0, locale, 3))
            else -> resources.getString(R.string.ml_amount, ml.roundToInt())
        }
    }
}

internal fun isValidGlassMl(ml: Double): Boolean = ml.isFinite() && ml.roundToInt() in 1..MAX_GOAL

internal fun activeLocale(configLocale: Locale): Locale = when (configLocale.language) {
    "pl", "en" -> configLocale
    else -> Locale.ENGLISH
}

internal fun parseMeasurement(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf(Double::isFinite)

private fun formatNumber(
    value: Double,
    locale: Locale,
    maxDecimals: Int
): String = NumberFormat.getNumberInstance(locale).apply {
    isGroupingUsed = false
    maximumFractionDigits = maxDecimals
}.format(value)
