package dk.favetronics.skridttaeller

/**
 * Afgør hvor mange nye skridt en måling fra TYPE_STEP_COUNTER svarer til.
 *
 * Sensoren burde kun stige og kun nulstilles ved genstart, men nogle telefoner melder kortvarigt
 * et for lavt tal eller beholder tallet efter en genstart. Det må aldrig få hele
 * totalen siden sidste genstart til at blive talt med én gang til.
 */
object StepDelta {

    /** Hurtigere end nogen løber. Større spring er fejlmålinger. */
    private const val MAX_STEPS_PER_SECOND = 5L

    /** Luft til skridt, som sensoren melder lidt forsinket. */
    private const val SLACK_STEPS = 100L

    const val NONE = -1f

    /**
     * @property last sidste godkendte sensorværdi, [NONE] før første måling
     * @property pendingLow lavere værdi end [last], som endnu ikke er bekræftet, ellers [NONE]
     */
    data class State(val last: Float = NONE, val pendingLow: Float = NONE)

    data class Result(val steps: Int, val state: State)

    /**
     * @param elapsedMs tid siden forrige måling, null hvis den er ukendt
     * @param uptimeMs tid siden telefonen startede
     */
    fun next(state: State, value: Float, rebooted: Boolean, elapsedMs: Long?, uptimeMs: Long): Result {
        val last = state.last
        val accepted = State(last = value)
        return when {
            // Allerførste måling: vi kender ikke udgangspunktet, så vi starter fra nul.
            last < 0f -> Result(0, accepted)

            // Genstart, og sensoren er begyndt forfra: alle skridt siden opstart er nye.
            rebooted && value < last -> Result(plausible(value, uptimeMs), accepted)

            // Sensoren er steget. Efter en genstart betyder det, at den har beholdt sit tal.
            value >= last -> Result(plausible(value - last, if (rebooted) null else elapsedMs), accepted)

            // Lavere tal uden genstart: vent på næste måling, før vi tror på det.
            state.pendingLow < 0f || value < state.pendingLow -> Result(0, state.copy(pendingLow = value))

            // Sensoren tæller videre fra det lave tal, så den er reelt nulstillet.
            else -> Result(plausible(value - state.pendingLow, elapsedMs), accepted)
        }
    }

    private fun plausible(steps: Float, periodMs: Long?): Int {
        if (periodMs == null) return steps.toInt()
        val max = periodMs.coerceAtLeast(0) / 1000 * MAX_STEPS_PER_SECOND + SLACK_STEPS
        return if (steps > max) 0 else steps.toInt()
    }
}
