package io.github.ito2takumi.lexiconquest.pronunciation

import java.time.LocalDate

/**
 * Monthly recording-time limit (SPEC 7.2). The month runs from Azure's billing reset day
 * (1..28, inclusive) to the day before the next reset day, in local dates.
 */
object Usage {
    const val LIMIT_SEC = 18_000.0
    const val WARN_RATIO = 0.8
    const val DEFAULT_RESET_DAY = 1

    fun clampResetDay(day: Int): Int = day.coerceIn(1, 28)

    /** First day of the period that contains [today] */
    fun periodStart(today: LocalDate, resetDay: Int): LocalDate {
        val d = clampResetDay(resetDay)
        val thisMonth = today.withDayOfMonth(d)
        return if (today >= thisMonth) thisMonth else thisMonth.minusMonths(1)
    }

    /** First day of the next period (the current period ends the day before) */
    fun nextPeriodStart(today: LocalDate, resetDay: Int): LocalDate = periodStart(today, resetDay).plusMonths(1)

    enum class Level { OK, WARN, STOP }

    fun level(usedSec: Double): Level = when {
        usedSec >= LIMIT_SEC -> Level.STOP
        usedSec >= LIMIT_SEC * WARN_RATIO -> Level.WARN
        else -> Level.OK
    }
}
