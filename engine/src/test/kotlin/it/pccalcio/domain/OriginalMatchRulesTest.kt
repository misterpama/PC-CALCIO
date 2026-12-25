package it.pccalcio.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class OriginalMatchRulesTest {
    @Test
    fun `an exhausted scoring band uses a fit outfield starter without changing the score`() {
        val players = (1..11).map { LineupPlayer(it, it, 70, true) }
        val home = MatchLineup(16, players)
        val away = MatchLineup(1, players.map { it.copy(available = it.position < 5) })

        val outcome = OriginalMatchRules.simulate(MatchInput(home, away, 0), 1234u)
        val scorers = outcome.goals.filter { it.side == Side.AWAY }
        assertTrue(outcome.score.away > 0)
        assertEquals(outcome.score.away, scorers.size)
        assertTrue(scorers.all { it.playerId in 2..4 })
    }

    @Test
    fun `a team without eligible players keeps the simulated score without invented incidents`() {
        val players = (1..11).map { LineupPlayer(it, it, 70, true) }
        val home = MatchLineup(16, players)
        val away = MatchLineup(1, players.map { it.copy(available = false) })

        val outcome = OriginalMatchRules.simulate(MatchInput(home, away, 0), 1234u)
        assertTrue(outcome.score.away > 0)
        assertTrue(outcome.goals.none { it.side == Side.AWAY })
        assertTrue(outcome.bookings.none { it.teamId == 1 })
        assertTrue(outcome.injuries.none { it.teamId == 1 })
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
