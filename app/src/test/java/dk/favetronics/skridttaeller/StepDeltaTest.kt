package dk.favetronics.skridttaeller

import org.junit.Assert.assertEquals
import org.junit.Test

class StepDeltaTest {

    private var state = StepDelta.State()

    private fun feed(value: Int, rebooted: Boolean = false, seconds: Long? = 10, uptimeSeconds: Long = 500_000): Int {
        val result = StepDelta.next(state, value.toFloat(), rebooted, seconds?.times(1000), uptimeSeconds * 1000)
        state = result.state
        return result.steps
    }

    @Test
    fun `foerste maaling taeller ikke, derefter taelles forskellen`() {
        assertEquals(0, feed(17_000))
        assertEquals(12, feed(17_012))
    }

    @Test
    fun `lidt lavere tal taeller ikke hele totalen med igen`() {
        feed(17_000)
        assertEquals(0, feed(16_998))
        assertEquals(5, feed(17_005))
    }

    @Test
    fun `kortvarigt nul taeller ikke hele totalen med igen, heller ikke efter en nat`() {
        feed(17_000)
        assertEquals(0, feed(0))
        assertEquals(10, feed(17_010, seconds = 36_000))
    }

    @Test
    fun `nul, faa skridt og saa den gamle total giver intet stort spring`() {
        feed(17_000)
        assertEquals(0, feed(0))
        assertEquals(3, feed(3))
        assertEquals(0, feed(17_003))
        assertEquals(4, feed(17_007))
    }

    @Test
    fun `reel nulstilling uden genstart taeller videre`() {
        feed(17_000)
        assertEquals(0, feed(1))
        assertEquals(9, feed(10))
        assertEquals(20, feed(30))
    }

    @Test
    fun `genstart taeller skridt siden opstart`() {
        feed(17_000)
        assertEquals(40, feed(40, rebooted = true, uptimeSeconds = 60))
        assertEquals(10, feed(50))
    }

    @Test
    fun `sensor der beholder tallet efter genstart taeller kun nye skridt`() {
        feed(17_000)
        assertEquals(20, feed(17_020, rebooted = true, uptimeSeconds = 60))
    }

    @Test
    fun `sensor der gendanner et lidt aeldre tal efter genstart taeller det ikke`() {
        feed(17_000)
        assertEquals(0, feed(16_900, rebooted = true, uptimeSeconds = 60))
        assertEquals(10, feed(16_910))
    }

    @Test
    fun `lang gaatur meldt samlet taelles med`() {
        feed(17_000)
        assertEquals(6_000, feed(23_000, seconds = 3_600))
    }

    @Test
    fun `ukendt tid efter opdatering af appen taelles med`() {
        feed(17_000)
        assertEquals(300, feed(17_300, seconds = null))
    }
}
