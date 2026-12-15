package se.napisz.hydrateme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class HydrationPlanTest {
    private val zone = ZoneId.of("Europe/Warsaw")

    @Test
    fun suggestedGoalAccountsForProfileAndPhysicalWork() {
        val female = ProfileSex.FEMALE
        val base = suggestedGoal(female, 70.0, 35, false)
        assertTrue(suggestedGoal(ProfileSex.MALE, 70.0, 35, false) > base)
        assertTrue(suggestedGoal(female, 85.0, 35, false) > base)
        assertTrue(suggestedGoal(female, 70.0, 70, false) != base)
        assertEquals(300, suggestedGoal(female, 70.0, 35, true) - base)
    }

    @Test
    fun delayedAlarmUsesOnlyTheCurrentSlotEvenWhenSeveralHaveElapsed() {
        val settings = HydrationSettings(wakeMinute = 420, sleepMinute = 540)
        val day = LocalDate.of(2026, 12, 14)
        val plan = settings.plan(day, zone)
        val now = plan[2].at.plusSeconds(5 * 60L).atZone(zone)

        assertEquals(plan[2], settings.slotForDelivery(plan.first(), now))
        assertEquals(plan[2], settings.slotForDelivery(plan[2], now))
        assertNull(settings.slotForDelivery(plan[3], now))
    }

    @Test
    fun delayedAlarmCanCatchUpAfterMidnightButStopsAtBedtime() {
        val settings = HydrationSettings(wakeMinute = 20 * 60, sleepMinute = 4 * 60)
        val day = LocalDate.of(2026, 12, 14)
        val plan = settings.plan(day, zone)
        val afterMidnight = day.plusDays(1).atTime(2, 0).atZone(zone)
        val bedtime = day.plusDays(1).atTime(4, 0).atZone(zone)

        assertEquals(plan[5], settings.slotForDelivery(plan.first(), afterMidnight))
        assertNull(settings.slotForDelivery(plan.first(), bedtime))
    }

    @Test
    fun snoozedReminderKeepsItsSlotUntilTheNextRegularReminderIsDue() {
        val settings = HydrationSettings()
        val day = LocalDate.of(2026, 12, 14)
        val plan = settings.plan(day, zone)
        val snoozed = plan.first().copy(at = plan.first().at.plusSeconds(15 * 60L), snoozed = true)

        assertEquals(snoozed, settings.slotForDelivery(snoozed, snoozed.at.atZone(zone)))
        assertEquals(plan[1], settings.slotForDelivery(snoozed, snoozed.expiresAt.atZone(zone)))
    }

    @Test
    fun planDistributesGoalWithinAwakeHoursAndAdaptsToLoggedWater() {
        val settings = HydrationSettings(goalMl = 2003)
        val day = LocalDate.of(2026, 12, 14)
        val plan = settings.plan(day, zone)
        assertEquals(9, plan.size)
        assertTrue(plan.first().at > day.atTime(7, 0).atZone(zone).toInstant())
        assertTrue(plan.last().at < day.atTime(22, 0).atZone(zone).toInstant())
        var total = 0
        plan.forEach { total += it.amount(settings.goalMl, total.toDouble()) }
        assertEquals(settings.goalMl, total)
        assertEquals(3, plan.first().amount(settings.goalMl, 1980.0))
        assertEquals(500, plan.last().amount(settings.goalMl, 0.0))
    }

    @Test
    fun afterMidnightSlotsBelongToDayTheUserWokeUp() {
        val settings = HydrationSettings(wakeMinute = 20 * 60, sleepMinute = 4 * 60)
        val day = LocalDate.of(2026, 12, 14)
        val plan = settings.plan(day, zone)
        assertEquals(day, plan.last().day)
        assertEquals(day.plusDays(1), plan.last().at.atZone(zone).toLocalDate())
        assertEquals(day, settings.dayAt(day.plusDays(1).atTime(3, 59).atZone(zone)))
        assertEquals(day.plusDays(1), settings.dayAt(day.plusDays(1).atTime(4, 0).atZone(zone)))
    }

    @Test
    fun springClockChangeSkipsNonexistentSlotsAndFallDoesNotRepeatSlots() {
        val settings = HydrationSettings(wakeMinute = 60, sleepMinute = 5 * 60)
        val spring = settings.plan(LocalDate.of(2026, 3, 29), zone)
        val fall = settings.plan(LocalDate.of(2026, 10, 25), zone)
        assertEquals(6, spring.size)
        assertEquals(8, fall.size)
        assertEquals(fall.size, fall.map { it.at.atZone(zone).toLocalTime() }.distinct().size)
        assertFalse(spring.any { it.at.atZone(zone).toLocalTime().hour == 2 })
        assertEquals(LocalTime.of(5, 0), spring.last().expiresAt.atZone(zone).toLocalTime())
    }

    @Test
    fun sleepInsideSpringGapEndsAtClockJump() {
        val settings = HydrationSettings(wakeMinute = 20 * 60, sleepMinute = 150)
        val day = LocalDate.of(2026, 3, 28)
        val nextDay = day.plusDays(1)
        val awake = ZonedDateTime.of(nextDay, LocalTime.of(1, 59), zone)
        val afterJump = awake.plusMinutes(1)
        assertEquals(day, settings.dayAt(awake))
        assertEquals(nextDay, settings.dayAt(afterJump))
        assertEquals(afterJump.toInstant(), settings.plan(day, zone).last().expiresAt)
    }

    @Test
    fun streaksUseEachDaysGoalAndKeepYesterdaysStreakWhileTodayIsInProgress() {
        val today = LocalDate.of(2026, 12, 14)
        val history = HydrationHistory(
            today.minusDays(3),
            mapOf(
                today.minusDays(3) to DayTotal(1_900_000L, 2000),
                today.minusDays(2) to DayTotal(1_550_000L, 1500),
                today.minusDays(1) to DayTotal(2_000_000L, 2000),
                today to DayTotal(500_000L, 2200)
            )
        )
        assertEquals(2, history.currentStreak(today))
        assertEquals(2, history.longestStreak(today))
        assertEquals(0, history.currentStreak(today.plusDays(1)))
        assertEquals(4, history.recent(today, 14).size)
    }
}
