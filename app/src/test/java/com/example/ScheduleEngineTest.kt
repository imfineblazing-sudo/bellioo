package com.example

import com.example.model.BellioConfig
import com.example.model.BellioI18n
import com.example.model.ReminderItem
import com.example.model.ScheduleEngine
import com.example.model.ScheduleMode
import com.example.notifications.ReminderScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ScheduleEngineTest {

    private fun calAt(year: Int, month: Int, day: Int, hour: Int, min: Int): Long {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, min)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    @Test
    fun mondayDuringFirstLesson_returnsLessonModeWithProgress() {
        // 2026-12-07 is a Monday
        val now = calAt(2026, Calendar.DECEMBER, 7, 8, 30)
        val dict = BellioI18n.of("uk")
        val plan = ScheduleEngine.plan(now, BellioConfig.DEFAULT, dict)
        assertEquals(ScheduleMode.LESSON, plan.mode)
        assertEquals(0, plan.current?.index)
        assertEquals("Укр. літ.", plan.current?.name)
        val hero = ScheduleEngine.heroData(plan, now, "🍊", dict)
        assertEquals(dict.now, hero.chip)
        assertTrue((hero.progress ?: 0f) in 0.3f..0.4f)
    }

    @Test
    fun mondayDuringBreak_returnsBreakModeAndNextLesson() {
        // Between 09:00 and 09:10
        val now = calAt(2026, Calendar.DECEMBER, 7, 9, 5)
        val dict = BellioI18n.of("en")
        val plan = ScheduleEngine.plan(now, BellioConfig.DEFAULT, dict)
        assertEquals(ScheduleMode.BREAK, plan.mode)
        assertEquals(1, plan.next?.index)
        assertEquals(0, plan.previous?.index)
        val hero = ScheduleEngine.heroData(plan, now, "🌲", dict)
        assertEquals(dict.brk, hero.chip)
        assertEquals("05:00", ScheduleEngine.formatCountdownMmSs(hero.targetTimeMs!!, now))
    }

    @Test
    fun fridayAfterClasses_rollsOverToMonday() {
        // 2026-12-04 is Friday 16:00 -> rolls to Monday Dec 7
        val now = calAt(2026, Calendar.DECEMBER, 4, 16, 0)
        val dict = BellioI18n.of("en")
        val plan = ScheduleEngine.plan(now, BellioConfig.DEFAULT, dict)
        assertEquals(ScheduleMode.OFF, plan.mode)
        assertTrue(plan.isSchoolOverToday)
        assertEquals(1, plan.targetDayOfWeek) // Monday
        val hero = ScheduleEngine.heroData(plan, now, "🍊", dict)
        assertEquals(3, hero.dayDiff)
    }

    @Test
    fun reminderNextTrigger_skipsDisabledOrMatchesActiveWeekday() {
        val mondayMorning = calAt(2026, Calendar.DECEMBER, 7, 7, 0)
        val active = ReminderItem(
            id = "bus",
            title = "Bus",
            emoji = "🚌",
            time = "07:45",
            days = listOf(1L, 2L, 3L, 4L, 5L),
            enabled = true
        )
        val trigger = ReminderScheduler.computeNextTriggerMillis(active, mondayMorning)
        assertNotNull(trigger)
        assertEquals(calAt(2026, Calendar.DECEMBER, 7, 7, 45), trigger)

        val disabled = active.copy(enabled = false)
        assertNull(ReminderScheduler.computeNextTriggerMillis(disabled, mondayMorning))
    }

    @Test
    fun reminderNextTrigger_skipsCurrentMinuteWhenReschedulingAfterEarlyFire() {
        // Simulates alarm firing 2 seconds early at 07:44:58 on Monday Dec 7 -> must schedule Tuesday Dec 8 07:45
        val earlyFireMs = calAt(2026, Calendar.DECEMBER, 7, 7, 45) - 2_000L
        val active = ReminderItem(
            id = "bus",
            title = "Bus",
            emoji = "🚌",
            time = "07:45",
            days = listOf(1L, 2L, 3L, 4L, 5L),
            enabled = true
        )
        val nextTrigger = ReminderScheduler.computeNextTriggerMillis(
            reminder = active,
            nowMs = earlyFireMs,
            minLeadMs = 65_000L
        )
        assertEquals(calAt(2026, Calendar.DECEMBER, 8, 7, 45), nextTrigger)
    }
}

