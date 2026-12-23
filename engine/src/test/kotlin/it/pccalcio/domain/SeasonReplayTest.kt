package it.pccalcio.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class SeasonReplayTest {
    @Test
    fun `original Manager replay matches all remaining fixtures and finishes the regular season`() {
        val fixture = System.getProperty("pcCalcio.seasonReferenceFixture")
        assumeTrue("Set -PseasonReferenceFixture to the output of the season verifier", fixture != null)
        val rows = File(requireNotNull(fixture)).readLines().map { it.split('\t') }
        val (_, championId, finalSeed) = rows.single { it[0] == "finish" }
        val cases = referenceMatches(rows)
        assertEquals(305, cases.size)

        val initial = referenceSeason(rows)
        val turns = RegularSeasonTurns(1)
        var turn = turns.resume(initial, cases.first().seed)
        var squads = referenceSquads(rows, "initial-player")
        var managedFixtures = 0
        for (reference in cases) {
            val scheduled = turn as RegularSeasonTurn.Scheduled
            val input = squads.matchInput(scheduled.fixture)
            assertEquals(reference.seed, scheduled.seed)
            assertEquals("Prepared starters and availability for ${scheduled.fixture}", reference.input, input)
            assertTrue(scheduled.progress.results(scheduled.fixture.matchday).all { it.score == null })
            when (scheduled) {
                is RegularSeasonTurn.Managed -> {
                    val report = turns.play(scheduled, input)
                    reference.assertOutcome(report.match.outcome)
                    squads = squads.afterMatch(report.match)
                    turn = turns.continueAfter(report)
                    managedFixtures++
                }
                is RegularSeasonTurn.Computer -> {
                    val step = turns.simulateComputer(scheduled, input)
                    reference.assertOutcome(step.match.outcome)
                    squads = squads.afterMatch(step.match)
                    turn = step.next
                }
            }
        }

        val completed = turn as RegularSeasonTurn.Complete
        assertEquals(34, managedFixtures)
        assertEquals(306, completed.progress.playedScores.size)
        assertEquals(34, completed.progress.completedMatchdays)
        assertEquals(referenceStandings(rows), completed.progress.standings())
        val title = completed.finale() as SeasonFinale.Champion
        assertEquals(championId.toInt(), title.clubId)
        assertEquals(finalSeed.toUInt(), title.nextSeed)
        assertNull(title.playoff)

        val expected = referenceSquads(rows, "final-player")
        val restart = title.startNextSeason(squads)
        for (club in initial.season.clubNames.keys) {
            assertEquals("Final roster for team $club", expected.roster(club), squads.roster(club))
            assertEquals(squads.roster(club).map { it.copy(absence = null, accumulatedYellows = 0) },
                restart.squads.roster(club))
        }
        assertTrue(restart.progress.playedScores.isEmpty())
        assertEquals(initial.season.fixtures.first(), restart.progress.nextFixture)
        assertEquals(title.nextSeed, restart.seed)
        assertTrue(turns.resume(restart.progress, restart.seed) is RegularSeasonTurn.Computer)
    }

    @Test
    fun `two leaders tied on points play for the title and a draw uses the original penalty result`() {
        val clubs = mapOf(0 to "A", 1 to "B", 2 to "C", 3 to "D")
        val fixtures = (1..34).flatMap { day -> listOf(LeagueFixture(day, 0, 2), LeagueFixture(day, 1, 3)) }
        val season = RegularSeason(clubs, fixtures)
        val completed = RegularSeasonTurns(1).resume(
            season.progress(List(34) { listOf(Score(1, 0), Score(2, 0)) }.flatten()), 42u,
        ) as RegularSeasonTurn.Complete
        val playoff = completed.finale() as SeasonFinale.Playoff
        val squads = SeasonSquads(clubs.keys.associateWith { listOf(SeasonPlayer(0, 1, 50)) })
        val result = playoff.play(squads, object : MatchRules {
            override val version = "drawn-playoff"
            override fun simulate(match: MatchInput, seed: UInt): MatchOutcome {
                assertEquals(1, match.home.teamId)
                assertEquals(0, match.away.teamId)
                assertEquals(34, match.roundIndex)
                assertEquals(42u, seed)
                return MatchOutcome(Score(1, 1), emptyList(), emptyList(), emptyList(), 43u)
            }
        })

        assertEquals(1, result.clubId)
        assertEquals(Score(5, 4), requireNotNull(result.playoff).penalties)
        assertEquals(Score(1, 1), result.playoff.outcome.score)
        assertEquals(43u, result.nextSeed)
        assertEquals(completed.progress.standings(), result.regularSeason.standings())
    }
}
