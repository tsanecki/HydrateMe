package se.napisz.hydrateme

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HydrationUnitsTest {
    @Test
    fun usCustomaryUsesPoundsAndUsFluidOunces() {
        val us = HydrationUnits.IMPERIAL
        assertEquals(0.45359237, us.weightInKg(1.0), 0.00000001)
        assertEquals(29.5735295625, us.exactVolumeInMl(1.0), 0.00000001)
        assertEquals(3785.411784, us.exactVolumeInMl(128.0), 0.000001)
        assertEquals(237, us.volumeInMl(8.0))
        assertEquals(591, us.volumeInMl(20.0))
    }


    @Test
    fun defaultGlassMatchesTheSelectedUnitsAndKeepsImperialPrecisionInHistory() {
        val metric = HydrationSettings()
        val imperial = metric.copy(units = HydrationUnits.IMPERIAL)
        val locale = Locale.ENGLISH
        assertEquals(250.0, metric.glassMl, 0.0)
        assertEquals(236.5882365, imperial.glassMl, 0.000001)
        assertEquals("8", imperial.units.volumeInput(imperial.glassMl, locale))
        val glassMicroliters = imperial.glassMl.toMicroliters()
        assertEquals(0L, glassMicroliters + (-imperial.glassMl).toMicroliters())
        val fourGlasses = DayTotal(glassMicroliters * 4, imperial.goalMl)
        assertEquals("32", imperial.units.volumeInput(fourGlasses.ml, locale))
    }

    @Test
    fun customGlassKeepsItsVolumeAcrossUnitsAndIsExcludedFromQuickPortions() {
        val metric = HydrationSettings(customGlassMl = 330.0)
        val imperial = metric.copy(units = HydrationUnits.IMPERIAL)
        assertEquals(metric.glassMl, imperial.glassMl, 0.0)
        assertEquals(listOf(150.0, 500.0, 750.0), metric.units.quickPortionsMl(metric.glassMl))

        val units = HydrationUnits.IMPERIAL
        val portions = units.quickPortionsMl(units.exactVolumeInMl(12.0))
        assertEquals(listOf("4", "16", "24"), portions.map { units.volumeInput(it, Locale.ENGLISH) })
        assertEquals(
            listOf("4", "12", "16"),
            units.quickPortionsMl(units.defaultGlassMl).map { units.volumeInput(it, Locale.ENGLISH) }
        )
    }

    @Test
    fun everySupportedGoalSurvivesAnImperialDisplayRoundTrip() {
        val imperial = HydrationUnits.IMPERIAL
        for (locale in listOf(Locale.forLanguageTag("pl-PL"), Locale.ENGLISH)) {
            for (ml in MIN_GOAL..MAX_GOAL) {
                val amount = checkNotNull(parseMeasurement(imperial.volumeInput(ml, locale)))
                assertEquals(ml, imperial.volumeInMl(amount))
            }
        }
    }

    @Test
    fun localizedImperialWeightBoundsAreAccepted() {
        val imperial = HydrationUnits.IMPERIAL
        val polish = Locale.forLanguageTag("pl-PL")
        for (kg in listOf(MIN_WEIGHT_KG, 72.438, MAX_WEIGHT_KG)) {
            val value = checkNotNull(parseMeasurement(imperial.weightInput(kg, polish)))
            assertEquals(kg, checkNotNull(imperial.validatedWeightInKg(value)), 0.000001)
        }
        assertNull(imperial.validatedWeightInKg(30.0))
        assertNull(parseMeasurement("NaN"))
    }
}
