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
        val cases = rows.indices.filter { rows[it][0] == "match" }
        assertEquals(8, cases.size)
        cases.forEach { index ->
            val (_, round, homeId, awayId, seed) = rows[index]
            val players = rows.drop(index + 1).takeWhile { it[0] == "player" }
            val expected = rows.drop(index + 1 + players.size).takeWhile { it[0] != "end" }
            fun lineup(team: String, side: String) = MatchLineup(
                team.toInt(),
                players.filter { it[1] == side }.map { player ->
                    LineupPlayer(player[2].toInt(), player[3].toInt(), player[4].toInt(), player[5] == "1")
                },
            )
            val input = MatchInput(lineup(homeId, "0"), lineup(awayId, "1"), round.toInt())
            val actual = OriginalMatchRules.simulate(input, seed.toUInt())
            assertEquals("Fixture $homeId-$awayId at seed $seed", expected, outcomeRows(actual))
        }
    }

    private fun outcomeRows(outcome: MatchOutcome): List<List<String>> = buildList {
        fun row(vararg fields: Any) = add(fields.map { it.toString() })
        row("score", outcome.score.home, outcome.score.away, outcome.nextSeed)
        outcome.goals.forEach { row("goal", it.side.ordinal, it.playerId, it.minute) }
        outcome.bookings.forEach { row("card", it.teamId, it.playerId, it.card.originalCode, it.minute) }
        outcome.injuries.forEach { row("injury", it.teamId, it.playerId, it.roundIndex, it.duration) }
    }
}
