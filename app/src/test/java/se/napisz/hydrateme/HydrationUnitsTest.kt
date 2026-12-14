package se.napisz.hydrateme

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HydrationUnitsTest {
    @Test
    fun imperialUsesPoundsAndUkFluidOunces() {
        val imperial = HydrationUnits.IMPERIAL
        assertEquals(0.45359237, imperial.weightInKg(1.0), 0.00000001)
        assertEquals(160.0, imperial.volumeFromMl(4546), 0.01)
        assertEquals(568, imperial.volumeInMl(20.0))
        assertEquals(250, imperial.volumeInMl(8.8))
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
