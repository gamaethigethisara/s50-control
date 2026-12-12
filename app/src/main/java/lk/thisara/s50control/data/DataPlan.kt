package lk.thisara.s50control.data

import android.content.Context
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Tracks data used in the current billing period from the router's WAN byte counters.
 *
 * The router's counters start from zero at every boot. Each reading adds the growth since the
 * last reading; if a counter went down (the router restarted), the new value is added instead.
 * Usage is therefore counted even while the app is closed, as long as the router isn't
 * restarted more than once between two times the app is opened.
 */
class DataPlan(context: Context) {
    private val prefs = context.getSharedPreferences("s50_data_plan", Context.MODE_PRIVATE)

    /** Plan size in GB; 0 means no plan set. */
    var planGb: Float
        get() = prefs.getFloat("plan_gb", 0f)
        set(v) { prefs.edit().putFloat("plan_gb", v).apply() }

    /** Day of the month the plan renews (1–28). */
    var resetDay: Int
        get() = prefs.getInt("reset_day", 1)
        set(v) { prefs.edit().putInt("reset_day", v.coerceIn(1, 28)).apply(); ensurePeriod() }

    var periodRx: Long = prefs.getLong("period_rx", 0); private set
    var periodTx: Long = prefs.getLong("period_tx", 0); private set
    private var lastRx: Long = prefs.getLong("last_rx", -1)
    private var lastTx: Long = prefs.getLong("last_tx", -1)
    private var periodStartEpochDay: Long = prefs.getLong("period_start", -1)
    private var unsaved = 0

    val periodTotal: Long get() = periodRx + periodTx

    val periodStart: LocalDate get() = startFor(LocalDate.now())
    val periodEnd: LocalDate get() = periodStart.plusMonths(1)
    val daysElapsed: Long get() = ChronoUnit.DAYS.between(periodStart, LocalDate.now()) + 1
    val daysLeft: Long get() = ChronoUnit.DAYS.between(LocalDate.now(), periodEnd)
    val periodDays: Long get() = ChronoUnit.DAYS.between(periodStart, periodEnd)

    val planBytes: Long get() = (planGb.toDouble() * 1_000_000_000.0).toLong()

    /** Usage at the end of the period if it continues at today's daily average. */
    val projectedTotal: Long get() = if (daysElapsed <= 0) periodTotal else periodTotal / daysElapsed * periodDays

    private fun startFor(today: LocalDate): LocalDate {
        val day = resetDay
        val thisMonth = today.withDayOfMonth(day)
        return if (!today.isBefore(thisMonth)) thisMonth else thisMonth.minusMonths(1)
    }

    private fun ensurePeriod() {
        val start = periodStart.toEpochDay()
        if (periodStartEpochDay != start) {
            periodStartEpochDay = start
            periodRx = 0; periodTx = 0
            save()
        }
    }

    /** Feeds one reading of the router's since-boot counters. */
    fun addReading(rx: Long, tx: Long) {
        ensurePeriod()
        if (lastRx >= 0 && lastTx >= 0) {
            periodRx += if (rx >= lastRx) rx - lastRx else rx
            periodTx += if (tx >= lastTx) tx - lastTx else tx
        }
        lastRx = rx; lastTx = tx
        // Save every ~30 s rather than on every 2 s reading.
        if (++unsaved >= 15) save()
    }

    fun resetPeriod() {
        periodRx = 0; periodTx = 0
        save()
    }

    fun save() {
        unsaved = 0
        prefs.edit()
            .putLong("period_rx", periodRx).putLong("period_tx", periodTx)
            .putLong("last_rx", lastRx).putLong("last_tx", lastTx)
            .putLong("period_start", periodStartEpochDay)
            .apply()
    }
}
