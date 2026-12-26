package com.panirsomoy.app

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime

class RoutineTest {
    private val day = Routine.times(420, 1380, 10)

    @Test fun defaultRoutine() =
        assertEquals(listOf(435, 530, 625, 720, 815, 910, 1005, 1100, 1195, 1290), day)

    @Test fun sleepAfterMidnight() {
        val t = Routine.times(600, 120, 5)
        assertEquals(615, t.first())
        assertEquals(30, t.last())
    }

    @Test fun invalidTimes() = assertTrue(Routine.times(420, 420, 10).isEmpty())

    @Test fun hourlyTotal() = assertEquals(600, Routine.maxPerHour(listOf(0, 20, 40, 60), 200))

    @Test fun nextRollsToTomorrow() = assertEquals(
        LocalDateTime.of(2026, 1, 2, 7, 15),
        Routine.nextAfter(day, LocalDateTime.of(2026, 1, 1, 22, 0)))

    @Test fun guideBlockedWithRisk() {
        assertNotNull(Config(risk = true, mode = Mode.GUIDE).problem())
        assertNull(Config(risk = false, mode = Mode.GUIDE).problem())
    }

    @Test fun guideStopsAtTenADay() {
        val eleven = Routine.times(420, 1380, 11)
        assertNotNull(Config(risk = false, mode = Mode.GUIDE, times = eleven).problem())
    }

    @Test fun guideBlockedInShortDay() {
        val short = Routine.times(420, 600, 10)
        assertNotNull(Config(risk = false, mode = Mode.GUIDE, times = short).problem())
        assertNull(Config(mode = Mode.TONE, times = short).problem())
    }

    @Test fun doctorAmount() {
        assertEquals(150, Config(mode = Mode.DOCTOR, dailyMl = 1500).mlEach)
        assertNotNull(Config(mode = Mode.DOCTOR, dailyMl = 20000).problem())
        assertNotNull(Config(mode = Mode.DOCTOR, dailyMl = 5).problem())
    }

    @Test fun doctorHourLimit() {
        val cfg = Config(mode = Mode.DOCTOR, dailyMl = 1500)
        assertNull(cfg.copy(hourLimit = 150).problem())
        assertNotNull(cfg.copy(hourLimit = 149).problem())
    }

    @Test fun missedToneIsDropped() {
        val due = 1_000_000_000L
        assertFalse(Routine.isDue(0, due))
        assertFalse(Routine.isDue(due, due - 1))
        assertTrue(Routine.isDue(due, due))
        assertTrue(Routine.isDue(due, due + Routine.LATE_LIMIT))
        assertFalse(Routine.isDue(due, due + Routine.LATE_LIMIT + 1))
    }

    /** Android delivers an inexact alarm late by up to 75% of the wait, at most one hour. */
    @Test fun toneSurvivesTheLatestDelivery() {
        for (minutes in 1..DAY) for (late in listOf(0.0, 0.3, 0.75)) {
            val due = minutes * 60_000L
            var now = 0L
            var wakes = 0
            while (now < due) {
                val at = Routine.checkAt(now, due)
                assertTrue(at > now)
                now = at + minOf((late * (at - now)).toLong(), 3_600_000L)
                wakes++
            }
            assertTrue("$minutes min, late $late", now - due <= 15 * 60_000L)
            assertTrue("$wakes wakes for $minutes min", wakes <= 14)
        }
    }

    @Test fun officeHours() {
        val day = Config(officeStart = 540, officeEnd = 1080)
        assertTrue(day.isOffice(540))
        assertFalse(day.isOffice(1080))
        val night = Config(officeStart = 1320, officeEnd = 360)
        assertTrue(night.isOffice(30))
        assertFalse(night.isOffice(720))
        assertFalse(Config().isOffice(720))
    }

    @Test fun banglaText() {
        val cfg = Config(mode = Mode.GUIDE)
        assertEquals("সকাল ৭:০৫", cfg.fullTime(425))
        assertEquals("রাত ১২:০০", cfg.fullTime(0))
        assertEquals("সর্বোচ্চ ২০০ মিলি", cfg.amount())
        assertEquals("12:30 PM", cfg.copy(english = true).fullTime(750))
    }

    private companion object { const val DAY = Routine.DAY }
}
