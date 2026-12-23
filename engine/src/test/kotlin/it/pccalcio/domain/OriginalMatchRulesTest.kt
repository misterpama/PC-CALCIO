package it.pccalcio.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class OriginalMatchRulesTest {
    @Test
    fun `missing available scorers fails instead of producing an invalid match`() {
        val players = (1..11).map { LineupPlayer(it, it, 70, true) }
        val home = MatchLineup(16, players)
        val away = MatchLineup(1, players.map { it.copy(available = it.position < 5) })

        val error = assertThrows(IllegalStateException::class.java) {
            OriginalMatchRules.simulate(MatchInput(home, away, 0), 1234u)
        }
        assertTrue(error.message.orEmpty().contains("5..11"))
    }

    @Test
    fun `reference replay matches original scores events and RNG draw for draw`() {
        val fixture = System.getProperty("pcCalcio.referenceFixture")
        assumeTrue("Set -PreferenceFixture to the output of the reference verifier", fixture != null)
        val rows = File(requireNotNull(fixture)).readLines().map { it.split('\t') }
        val cases = referenceMatches(rows)
        assertEquals(8, cases.size)
        cases.forEach {
            it.assertOutcome(OriginalMatchRules.simulate(it.input, it.seed))
        }
    }
}
