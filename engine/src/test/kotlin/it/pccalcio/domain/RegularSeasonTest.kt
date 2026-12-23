package it.pccalcio.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeTrue
import org.junit.Test

class RegularSeasonTest {
    @Test
    fun `computer results and seed feed the managed fixture before the final report`() {
        val first = LeagueFixture(1, 0, 1)
        val second = LeagueFixture(1, 2, 3)
        val season = RegularSeason(mapOf(0 to "A", 1 to "B", 2 to "C", 3 to "D"), listOf(first, second))
        val rules = RecordedScores(listOf(Score(0, 0), Score(2, 1)), 40u)
        val turns = RegularSeasonTurns(3, rules)
        val turn = turns.resume(season.progress(), 40u) as RegularSeasonTurn.Computer
        val cpu = turns.simulateComputer(turn, first.matchInput())
        val human = cpu.next as RegularSeasonTurn.Managed

        assertEquals(first, cpu.match.fixture)
        assertEquals(Score(0, 0), cpu.match.outcome.score)
        assertEquals(second, human.fixture)
        assertEquals(listOf(null, null), human.progress.results(1).map { it.score })
        assertEquals(emptyList<LeagueStanding>(), human.progress.standings())
        assertThrows(IllegalArgumentException::class.java) { turns.play(human, first.matchInput()) }
        assertThrows(IllegalArgumentException::class.java) { turns.play(human, second.matchInput().copy(roundIndex = 1)) }

        val report = turns.play(human, second.matchInput())
        assertEquals(second, report.match.fixture)
        assertEquals(Score(2, 1), report.match.outcome.score)
        val complete = turns.continueAfter(report) as RegularSeasonTurn.Complete
        assertEquals(42u, complete.seed)
        assertEquals(listOf(Score(0, 0), Score(2, 1)), complete.progress.results(1).map { it.score })
        assertEquals(listOf(2, 0, 1, 3), complete.progress.standings().map { it.clubId })
        assertThrows(IllegalStateException::class.java) { complete.progress.record(Score(1, 0)) }
    }

    @Test
    fun `stock manager turn resumes without publishing the partial round`() {
        val fixture = System.getProperty("pcCalcio.referenceFixture")
        assumeTrue("Set -PreferenceFixture to the output of the reference verifier", fixture != null)
        val rows = File(requireNotNull(fixture)).readLines().map { it.split('\t') }
        val (_, firstTurn, nextTurn) = rows.single { it[0] == "league" }
        val clubs = rows.filter { it[0] == "club" }.associate { it[1].toInt() to it[2] }
        val fixtures = rows.filter { it[0] == "fixture" }.map { (_, matchday, home, away) ->
            LeagueFixture(matchday.toInt(), home.toInt(), away.toInt())
        }
        val scores = rows.filter { it[0] == "recorded-score" }.map { (_, home, away) ->
            Score(home.toInt(), away.toInt())
        }
        val standings = rows.filter { it[0] == "standing" }.map {
            val (rank, club, won, drawn, lost) = it.drop(1).map(String::toInt)
            LeagueStanding(rank, club, won, drawn, lost, it[6].toInt(), it[7].toInt())
        }
        val season = RegularSeason(clubs, fixtures)
        val saved = season.progress(scores.take(firstTurn.toInt()))
        val rules = RecordedScores(scores.drop(firstTurn.toInt()), 1234u)
        val turns = RegularSeasonTurns(1, rules)
        val opening = turns.resume(saved, 1234u) as RegularSeasonTurn.Managed

        assertEquals(LeagueFixture(1, 16, 1), opening.fixture)
        assertEquals(1, opening.progress.playedScores.size)
        assertEquals(0, opening.progress.completedMatchdays)

        val report = turns.play(opening, opening.fixture.matchInput())
        assertEquals(Score(3, 3), report.match.outcome.score)
        assertEquals(2, report.match.progress.playedScores.size)
        assertEquals(List<Score?>(9) { null }, report.match.progress.results(1).map { it.score })

        var turn = turns.continueAfter(report)
        val computerFixtures = buildList {
            while (turn is RegularSeasonTurn.Computer) {
                val cpu = turn as RegularSeasonTurn.Computer
                val step = turns.simulateComputer(cpu, cpu.fixture.matchInput())
                add(step.match.fixture)
                turn = step.next
            }
        }
        val next = turn as RegularSeasonTurn.Managed
        assertEquals(fixtures.subList(firstTurn.toInt() + 1, nextTurn.toInt()), computerFixtures)
        assertEquals(LeagueFixture(2, 1, 15), next.fixture)
        assertEquals(scores, next.progress.playedScores)
        assertEquals(1, next.progress.completedMatchdays)
        assertEquals(scores.take(9), next.progress.results(1).map { it.score })
        assertEquals(List<Score?>(9) { null }, next.progress.results(2).map { it.score })
        assertEquals(standings, next.progress.standings())
        assertNull(next.progress.results(3).first().score)
    }

    private fun LeagueFixture.matchInput(): MatchInput =
        MatchInput(MatchLineup(homeId, emptyList()), MatchLineup(awayId, emptyList()), matchday - 1)

    private class RecordedScores(private val scores: List<Score>, private val firstSeed: UInt) : MatchRules {
        override val version = "recorded-scores"

        override fun simulate(match: MatchInput, seed: UInt): MatchOutcome =
            MatchOutcome(scores[(seed - firstSeed).toInt()], emptyList(), emptyList(), emptyList(), seed + 1u)
    }
}
