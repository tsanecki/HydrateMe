package se.napisz.hydrateme

import android.content.res.Resources
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.round
import kotlin.math.roundToInt

internal const val MIN_WEIGHT_KG = 30.0
internal const val MAX_WEIGHT_KG = 300.0
private const val ML_PER_IMPERIAL_FL_OZ = 28.4130625
private const val KG_PER_POUND = 0.45359237

internal enum class HydrationUnits {
    METRIC, IMPERIAL;

    val isMetric: Boolean get() = this == METRIC

    fun weightFromKg(kg: Double): Double = if (isMetric) kg else kg / KG_PER_POUND

    fun weightInKg(weight: Double): Double = if (isMetric) weight else weight * KG_PER_POUND

    fun validatedWeightInKg(weight: Double): Double? {
        val kg = weightInKg(weight)
        val normalized = if (isMetric) kg else round(kg * 1000) / 1000
        return normalized.takeIf { it in MIN_WEIGHT_KG..MAX_WEIGHT_KG }
    }

    fun volumeFromMl(ml: Int): Double = if (isMetric) ml.toDouble() else ml / ML_PER_IMPERIAL_FL_OZ

    fun volumeInMl(volume: Double): Int =
        (if (isMetric) volume else volume * ML_PER_IMPERIAL_FL_OZ).roundToInt()

    fun weightInput(kg: Double, locale: Locale): String = formatNumber(weightFromKg(kg), locale, 3)

    fun volumeInput(ml: Int, locale: Locale): String = formatNumber(volumeFromMl(ml), locale, 2)

    fun volume(resources: Resources, ml: Int, large: Boolean = false): String {
        val locale = activeLocale(resources.configuration.locales[0])
        return when {
            !isMetric -> resources.getString(R.string.imperial_volume, volumeInput(ml, locale))
            large -> resources.getString(R.string.liters_format, formatNumber(ml / 1000.0, locale, 3))
            else -> resources.getString(R.string.ml_amount, ml)
        }
    }
}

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
