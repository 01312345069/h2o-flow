package com.panirsomoy.app

import java.time.LocalDateTime

object Routine {
    const val DAY = 1440
    const val GUIDE_ML = 200
    const val GUIDE_MAX_COUNT = 10
    const val DEFAULT_HOUR_LIMIT = 750

    private const val MINUTE = 60_000L
    const val LATE_LIMIT = 30 * MINUTE

    fun sinceWake(minute: Int, wake: Int) = (minute - wake + DAY) % DAY

    fun times(wake: Int, sleep: Int, count: Int): List<Int> {
        val first = 15
        val last = sinceWake(sleep, wake) - 90
        if (count < 1 || last <= first) return emptyList()
        if (count == 1) return listOf((wake + first) % DAY)
        return List(count) { (wake + first + (last - first) * it / (count - 1)) % DAY }
    }

    fun maxPerHour(times: List<Int>, ml: Int): Int =
        (times.maxOfOrNull { s -> times.count { (it - s + DAY) % DAY < 60 } } ?: 0) * ml

    fun nextAfter(times: List<Int>, now: LocalDateTime): LocalDateTime? =
        times.map {
            val t = now.toLocalDate().atTime(it / 60, it % 60)
            if (t.isAfter(now)) t else t.plusDays(1)
        }.minOrNull()

    /** True while a tone may still play. Older ones are dropped, never carried over. */
    fun isDue(due: Long, now: Long) = due > 0 && now - due in 0..LATE_LIMIT

    /**
     * When to wake up next on the way to [due].
     *
     * Android may deliver an inexact alarm late by 75% of its waiting time (up to one hour),
     * which would be past [LATE_LIMIT]. So a long wait is split into steps that end at least
     * 8 minutes before [due] even when delivered late. The last step is 20 minutes or less,
     * so the tone itself is at most about 15 minutes late.
     */
    fun checkAt(now: Long, due: Long): Long {
        val left = due - now
        return if (left <= 20 * MINUTE) due else now + (left - 8 * MINUTE) * 4 / 7
    }
}
