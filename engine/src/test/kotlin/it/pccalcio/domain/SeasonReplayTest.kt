package it.pccalcio.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SeasonReplayTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `original Manager replay matches all remaining fixtures and finishes the regular season`() {
        val fixture = System.getProperty("pcCalcio.seasonReferenceFixture")
        assumeTrue("Set -PseasonReferenceFixture to the output of the season verifier", fixture != null)
        val rows = File(requireNotNull(fixture)).readLines().map { it.split('\t') }
        val (_, championId, finalSeed) = rows.single { it[0] == "finish" }
        val cases = referenceMatches(rows)
        assertEquals(305, cases.size)

        val initial = referenceSeason(rows)
        val rules = ReplayRules(cases)
        val career = ManagerCareer(initial.season, "manager-reference", ComputerFormation { _, _, _ -> emptyMap() }, rules)
        val manager = CareerManager("REF", 1)
        val tactic = Tactic("Reference", TacticMatrix(List(TacticMatrix.WORD_COUNT) { 0 }))
        var turn: CareerTurn = career.restore(manager, cases.first().seed, initial.playedScores,
            referenceSquads(rows, "initial-player"), tactic)
        val directory = folder.newFolder().toPath()
        var managedFixtures = 0
        while (turn is CareerTurn.Hub) {
            val hub = turn
            assertTrue(hub.progress.results(hub.fixture.matchday).all { it.score == null })
            val callsBefore = rules.calls
            val report = when (val play = career.play(hub)) {
                is CareerPlay.Report -> play
                is CareerPlay.ConfirmDefections -> {
                    assertEquals(callsBefore, rules.calls)
                    career.confirmDefections(play) as CareerPlay.Report
                }
                is CareerPlay.Invalid -> error("Invalid formation on ${hub.fixture}: ${play.issue}")
                is CareerPlay.Handoff -> error("Unexpected handoff in a one-manager replay")
            }
            assertEquals(callsBefore + 1, rules.calls)
            assertEquals(hub.fixture, report.fixture)
            turn = career.continueAfter(report)
            managedFixtures++
            if (managedFixtures == 1) {
                val next = turn as CareerTurn.Hub
                assertEquals(LeagueFixture(2, 1, 15), next.fixture)
                assertEquals(CareerArchiveWrite.SAVED, CareerArchive(directory, career).save(3, next))
                turn = (CareerArchive(directory, career).load(3) as CareerArchiveLoad.Loaded).hub
                assertEquals(next.progress.playedScores, turn.progress.playedScores)
                assertEquals(tactic, turn.tactic)
            }
        }

        val completed = turn as CareerTurn.Finished
        assertEquals(305, rules.calls)
        assertEquals(34, managedFixtures)
        val progress = completed.progress
        assertEquals(306, progress.playedScores.size)
        assertEquals(34, progress.completedMatchdays)
        assertEquals(referenceStandings(rows), progress.standings())
        val title = completed.finale() as SeasonFinale.Champion
        assertEquals(championId.toInt(), title.clubId)
        assertEquals(finalSeed.toUInt(), title.nextSeed)
        assertNull(title.playoff)

        val expected = referenceSquads(rows, "final-player")
        val restart = title.startNextSeason(completed.squads)
        for (club in initial.season.clubNames.keys) {
            assertEquals("Final roster for team $club", expected.roster(club), completed.squads.roster(club))
            assertEquals(completed.squads.roster(club).map { it.copy(absence = null, accumulatedYellows = 0) },
                restart.squads.roster(club))
        }
        assertTrue(restart.progress.playedScores.isEmpty())
        assertEquals(initial.season.fixtures.first(), restart.progress.nextFixture)
        assertEquals(title.nextSeed, restart.seed)
        val nextSeason = career.startNextSeason(completed, title) as CareerTurn.Hub
        assertEquals(tactic, nextSeason.tactic)
        assertEquals(manager, nextSeason.manager)
        assertEquals(LeagueFixture(1, 16, 1), nextSeason.fixture)
        assertEquals(1, nextSeason.progress.playedScores.size)
        assertEquals(306, rules.calls)
    }

    @Test
    fun `two leaders tied on points play for the title and a draw uses the original penalty result`() {
        val clubs = mapOf(0 to "A", 1 to "B", 2 to "C", 3 to "D")
        val fixtures = listOf(LeagueFixture(1, 1, 0), LeagueFixture(1, 2, 3),
            LeagueFixture(2, 0, 2), LeagueFixture(2, 1, 3),
            LeagueFixture(3, 0, 3), LeagueFixture(3, 1, 2)) +
            (4..34).flatMap { day -> listOf(LeagueFixture(day, 0, 2), LeagueFixture(day, 1, 3)) }
        val season = RegularSeason(clubs, fixtures)
        val scores = listOf(Score(1, 0), Score(0, 0), Score(5, 0), Score(0, 1), Score(1, 0), Score(1, 0)) +
            List(62) { Score(0, 0) }
        val completed = RegularSeasonTurns(1).resume(
            season.progress(scores), 42u,
        ) as RegularSeasonTurn.Complete
        assertEquals(listOf(0, 1), completed.progress.standings().take(2).map(LeagueStanding::clubId))
        val squads = SeasonSquads(clubs.keys.associateWith { listOf(SeasonPlayer(0, 1, 50)) })
        val participant = CareerParticipant(CareerManager("REF", 0), Tactic("Reference", TacticMatrix(List(88) { 0 })))
        val preparedClubs = mutableListOf<Int>()
        val coach = ComputerFormation { _, fixture, club ->
            assertEquals(LeagueFixture(35, 1, 0), fixture)
            preparedClubs.add(club)
            mapOf(0 to 11)
        }
        val career = ManagerCareer(season, "playoff-reference", coach, object : MatchRules {
            override val version = "drawn-playoff"
            override fun simulate(match: MatchInput, seed: UInt): MatchOutcome {
                assertEquals(1, match.home.teamId)
                assertEquals(0, match.away.teamId)
                assertEquals(34, match.roundIndex)
                assertEquals(42u, seed)
                assertEquals(11, match.home.players.single().position)
                assertEquals(1, match.away.players.single().position)
                return MatchOutcome(Score(1, 1), emptyList(), emptyList(), emptyList(), 43u)
            }
        })
        val finished = CareerTurn.Finished(CareerState(listOf(participant), squads, null), completed, career)
        val result = career.playPlayoff(finished)

        assertEquals(listOf(1), preparedClubs)
        assertEquals(1, result.clubId)
        assertEquals(Score(5, 4), requireNotNull(result.playoff).penalties)
        assertEquals(Score(1, 1), result.playoff.outcome.score)
        assertEquals(43u, result.nextSeed)
        assertEquals(completed.progress.standings(), result.regularSeason.standings())
    }

    @Test
    fun `three title contenders are reduced to two by the results between the tied clubs`() {
        val clubs = mapOf(0 to "A", 1 to "B", 2 to "C", 3 to "D")
        val fixtures = (1..34).flatMap { day ->
            when (day % 3) {
                1 -> listOf(LeagueFixture(day, 0, 1), LeagueFixture(day, 2, 3))
                2 -> listOf(LeagueFixture(day, 2, 0), LeagueFixture(day, 1, 3))
                else -> listOf(LeagueFixture(day, 1, 2), LeagueFixture(day, 0, 3))
            }
        }
        val scores = listOf(Score(2, 0), Score(9, 0), Score(1, 0), Score(1, 0), Score(4, 0), Score(10, 0)) +
            List(62) { Score(0, 0) }
        val progress = RegularSeason(clubs, fixtures).progress(scores)
        assertEquals(listOf(0, 2, 1), progress.standings().take(3).map(LeagueStanding::clubId))
        val complete = RegularSeasonTurns(0).resume(progress, 22u) as RegularSeasonTurn.Complete
        assertEquals(LeagueFixture(35, 1, 0), (complete.finale() as SeasonFinale.Playoff).fixture)
    }

    private class ReplayRules(private val cases: List<ReferenceMatch>) : MatchRules {
        override val version = OriginalMatchRules.version
        var calls = 0
            private set

        override fun simulate(match: MatchInput, seed: UInt): MatchOutcome {
            val reference = cases.getOrNull(calls++)
            if (reference != null) {
                assertEquals(reference.seed, seed)
                assertEquals("Prepared starters and availability for $match", reference.input, match)
            }
            return OriginalMatchRules.simulate(match, seed).also { reference?.assertOutcome(it) }
        }
    }
}
