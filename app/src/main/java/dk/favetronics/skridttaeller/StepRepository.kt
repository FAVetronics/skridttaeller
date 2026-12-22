package dk.favetronics.skridttaeller

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import java.time.LocalDate
import java.util.Locale

/**
 * Gemmer skridt pr. døgn i SharedPreferences.
 *
 * Telefonens TYPE_STEP_COUNTER-sensor giver det samlede antal skridt siden sidste genstart.
 * Vi husker den sidste værdi og lægger forskellen til det døgn, hvor den kommer ind (se [StepDelta]).
 */
object StepRepository {

    private const val PREFS = "steps"
    private const val KEY_LAST_SENSOR = "last_sensor"
    private const val KEY_PENDING_LOW = "pending_low"
    private const val KEY_LAST_ARRIVAL_MS = "last_arrival_ms"
    private const val KEY_LAST_EVENT_MS = "last_event_ms"
    private const val KEY_BOOT_COUNT = "boot_count"
    const val KEY_STRIDE_CM = "stride_cm"
    private const val DAY_PREFIX = "d:"

    /** Antagelse: 75 cm er en almindelig skridtlængde for en voksen. Kan ændres i appen. */
    const val DEFAULT_STRIDE_CM = 75

    /** Hvor mange døgn historikken gemmer. */
    private const val HISTORY_DAYS = 365L

    
    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * Kaldes for hver måling fra sensoren.
     * [eventMs] er målingens eget tidsstempel. Målinger kan komme samlet efter dvale,
     * så ankomsttiden alene siger ikke, hvor længe der er gået mellem dem.
     */
    @Synchronized
    fun onSensorValue(context: Context, sensorTotal: Float, eventMs: Long, today: LocalDate = LocalDate.now()) {
        val prefs = prefs(context)
        val storedBoot = prefs.getInt(KEY_BOOT_COUNT, -1)
        val currentBoot = bootCount(context)
        val now = SystemClock.elapsedRealtime()
        val lastArrival = prefs.getLong(KEY_LAST_ARRIVAL_MS, -1L)
        val lastEvent = prefs.getLong(KEY_LAST_EVENT_MS, -1L)

        val result = StepDelta.next(
            state = StepDelta.State(
                last = prefs.getFloat(KEY_LAST_SENSOR, StepDelta.NONE),
                pendingLow = prefs.getFloat(KEY_PENDING_LOW, StepDelta.NONE),
            ),
            value = sensorTotal,
            rebooted = (currentBoot != -1 && storedBoot != -1 && currentBoot != storedBoot) || now < lastArrival,
            elapsedMs = if (lastArrival < 0) null else maxOf(now - lastArrival, eventMs - lastEvent),
            uptimeMs = now,
        )
        val delta = result.steps

        val editor = prefs.edit()
            .putFloat(KEY_LAST_SENSOR, result.state.last)
            .putFloat(KEY_PENDING_LOW, result.state.pendingLow)
            .putLong(KEY_LAST_ARRIVAL_MS, now)
            .putLong(KEY_LAST_EVENT_MS, eventMs)
            .putInt(KEY_BOOT_COUNT, currentBoot)
        if (delta > 0) {
            val key = DAY_PREFIX + today
            editor.putInt(key, prefs.getInt(key, 0) + delta)
        }
        editor.apply()

        if (delta > 0) pruneOldDays(prefs, today)
    }

    fun stepsFor(context: Context, day: LocalDate): Int =
        prefs(context).getInt(DAY_PREFIX + day, 0)

    fun todaySteps(context: Context): Int = stepsFor(context, LocalDate.now())

    /** Tidligere døgn med skridt, nyeste først (dagen i dag er ikke med). */
    fun history(context: Context): List<Pair<LocalDate, Int>> {
        val today = LocalDate.now()
        return prefs(context).all
            .filterKeys { it.startsWith(DAY_PREFIX) }
            .mapNotNull { (key, value) ->
                val day = runCatching { LocalDate.parse(key.removePrefix(DAY_PREFIX)) }.getOrNull()
                if (day == null || !day.isBefore(today) || value !is Int) null else day to value
            }
            .sortedByDescending { it.first }
    }

    /** Alle gemte døgn inkl. i dag. */
    fun allDays(context: Context): Map<LocalDate, Int> =
        prefs(context).all
            .filterKeys { it.startsWith(DAY_PREFIX) }
            .mapNotNull { (key, value) ->
                val day = runCatching { LocalDate.parse(key.removePrefix(DAY_PREFIX)) }.getOrNull()
                if (day == null || value !is Int) null else day to value
            }
            .toMap()

    /** Fletter importerede døgn ind; det højeste tal pr. døgn vinder, så intet går tabt. */
    @Synchronized
    fun mergeDays(context: Context, days: Map<LocalDate, Int>) {
        val prefs = prefs(context)
        val editor = prefs.edit()
        days.forEach { (day, steps) ->
            val key = DAY_PREFIX + day
            if (steps > prefs.getInt(key, 0)) editor.putInt(key, steps)
        }
        editor.apply()
    }

    fun strideCm(context: Context): Int = prefs(context).getInt(KEY_STRIDE_CM, DEFAULT_STRIDE_CM)

    fun setStrideCm(context: Context, cm: Int) {
        prefs(context).edit().putInt(KEY_STRIDE_CM, cm).apply()
    }

    /** Skøn: skridt × skridtlængde. */
    fun km(context: Context, steps: Int): Double = steps * strideCm(context) / 100_000.0

    fun formatSteps(steps: Int): String = String.format(Locale.getDefault(), "%,d", steps)

    fun formatKm(km: Double): String = String.format(Locale.getDefault(), "%.2f km", km)

    private fun bootCount(context: Context): Int =
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)

    private fun pruneOldDays(prefs: SharedPreferences, today: LocalDate) {
        val cutoff = today.minusDays(HISTORY_DAYS)
        val old = prefs.all.keys.filter { key ->
            key.startsWith(DAY_PREFIX) &&
                runCatching { LocalDate.parse(key.removePrefix(DAY_PREFIX)).isBefore(cutoff) }.getOrDefault(false)
        }
        if (old.isNotEmpty()) {
            val editor = prefs.edit()
            old.forEach { editor.remove(it) }
            editor.apply()
        }
    }
}
