package it.pccalcio.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
                is CareerPlay.Invalid -> {
                    // This oracle calls the DOS result routine directly, without UI preflight.
                    assertEquals(FormationIssue.GOALKEEPER_UNAVAILABLE, play.issue)
                    career.playRegular(hub, (hub.turn as HubMatch.Regular).scheduled, gate = null)
                }
                is CareerPlay.Handoff -> error("Unexpected handoff in a one-manager replay")
                is CareerPlay.PlayoffResult -> error("Unexpected playoff in the regular-season replay")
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
        val finalMenu = flow(career, completed.squads).showFinale(completed) as ManagerFlow.FinalMenu
        val nextSeason = (finalMenu.startNextSeason() as ManagerFlow.Hub).turn
        assertEquals(tactic, nextSeason.tactic)
        assertEquals(manager, nextSeason.manager)
        assertEquals(LeagueFixture(1, 16, 1), nextSeason.fixture)
        assertEquals(1, nextSeason.progress.playedScores.size)
        assertEquals(306, rules.calls)
    }

    @Test
    fun `direct result awards a level playoff to the first finalist without inventing an event or RNG draw`() {
        val completed = tiedSeason()
        val season = completed.progress.season
        assertEquals(listOf(0, 1), completed.progress.standings().take(2).map(LeagueStanding::clubId))
        val squads = playoffSquads(season).addInjury(0, 1, PlayerAbsence(AbsenceCause.INJURY, 33, 3))
        val participants = listOf(0, 1).map { club -> CareerParticipant(CareerManager("Manager $club", club), tactic) }
        val preparedClubs = mutableListOf<Int>()
        val coach = ComputerFormation { _, fixture, club ->
            assertEquals(LeagueFixture(35, 1, 0), fixture)
            preparedClubs.add(club)
            emptyMap()
        }
        var matches = 0
        val career = ManagerCareer(season, "playoff-reference", coach, object : MatchRules {
            override val version = "drawn-playoff"
            override fun simulate(match: MatchInput, seed: UInt): MatchOutcome {
                matches++
                assertEquals(1, match.home.teamId)
                assertEquals(0, match.away.teamId)
                assertEquals(34, match.roundIndex)
                assertEquals(42u, seed)
                assertEquals(12, match.away.players.single { it.id == 11 }.position)
                return MatchOutcome(Score(1, 1), emptyList(), emptyList(), emptyList(), 43u)
            }
        })
        val finished = CareerTurn.Finished(CareerState(participants, squads, null), completed, career)
        val flow = flow(career, squads)
        val away = (flow.showFinale(finished) as ManagerFlow.DefectionsNotice).acknowledge()
        assertTrue(away.turn.isPlayoff)
        assertEquals(0, away.turn.manager.clubId)
        assertEquals(34, away.turn.results().matchday)
        assertEquals(FormationIssue.GOALKEEPER_UNAVAILABLE, (career.play(away.turn) as CareerPlay.Invalid).issue)
        assertEquals(0, matches)
        val fitKeeper = (career.swapPositions(away.turn, 13, 1) as CareerSwap.Accepted).hub
        assertEquals(1, fitKeeper.squads.roster(0).single { it.id == 13 }.position)
        assertEquals(13, fitKeeper.squads.roster(0).single { it.id == 1 }.position)
        val swapped = career.swapPositions(fitKeeper, 11, 12) as CareerSwap.Accepted
        val save = flow.showHub(swapped.hub).openSaveArchive().requestSave(1).confirm() as ManagerFlow.SaveArchive
        assertEquals(CareerArchiveEntry.Saved(participants.first().manager, 35), save.entries()[1])
        val restored = flow.mainMenu().enterManager().openLoadArchive().select(1).requestLoad().confirm()
            as ManagerFlow.LoadAcknowledgement
        val handoff = career.play(restored.acknowledge().turn) as CareerPlay.Handoff
        val home = flow.continueAfter(handoff) as ManagerFlow.Hub
        assertEquals(1, home.turn.manager.clubId)
        assertFalse(home.turn.canPassToOpponent)
        assertEquals(0, matches)

        val play = career.play(home.turn) as CareerPlay.PlayoffResult
        val notice = flow.showPlayoffResult(play)
        assertEquals(1, notice.championClub)
        val report = notice.acknowledge()
        assertEquals(MatchOutcome(Score(2, 1), emptyList(), emptyList(), emptyList(), 43u), report.report.outcome)
        val menu = report.continueToFinalMenu()
        val finalTable = menu.openFinalStandings()
        assertEquals(1, finalTable.rows.first().league.clubId)
        assertEquals(35, finalTable.rows.first().played)
        assertEquals(33, finalTable.rows[1].played)
        assertEquals(completed.progress.standings()[1].points + 3, finalTable.rows.first().points)
        assertEquals(menu, finalTable.returnToFinalMenu())
        assertEquals(completed.progress.standings(), menu.champion.regularSeason.standings())
        assertEquals(1, matches)
        assertTrue(preparedClubs.isEmpty())
        val resumed = menu.startNextSeason() as ManagerFlow.Hub
        assertEquals(43u, resumed.turn.turn.seed)
        assertEquals(12, resumed.turn.squads.roster(0).single { it.id == 11 }.position)
    }

    @Test
    fun `computer-only playoff prepares both finalists and opens the final menu without a report`() {
        val completed = tiedSeason()
        val season = completed.progress.season
        val squads = playoffSquads(season)
        val preparedClubs = mutableListOf<Int>()
        val coach = ComputerFormation { _, _, club ->
            preparedClubs.add(club)
            mapOf(11 to 12, 12 to 11)
        }
        val career = ManagerCareer(season, "playoff-reference", coach, object : MatchRules {
            override val version = "computer-playoff"
            override fun simulate(match: MatchInput, seed: UInt): MatchOutcome {
                assertEquals(12, match.home.players.single { it.id == 11 }.position)
                assertEquals(12, match.away.players.single { it.id == 11 }.position)
                assertEquals(42u, seed)
                return MatchOutcome(Score(0, 2), emptyList(), emptyList(), emptyList(), 43u)
            }
        })
        val participants = listOf(CareerParticipant(CareerManager("Manager", 2), tactic))
        val completedCareer = CareerTurn.Finished(CareerState(participants, squads, null), completed, career)
        val menu = flow(career, squads).showFinale(completedCareer) as ManagerFlow.FinalMenu
        assertEquals(listOf(1, 0), preparedClubs)
        assertEquals(0, menu.champion.clubId)
        assertEquals(Score(0, 2), requireNotNull(menu.champion.playoff).outcome.score)
        assertEquals(43u, menu.champion.nextSeed)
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

    private val tactic = Tactic("Reference", TacticMatrix(List(TacticMatrix.WORD_COUNT) { 0 }))

    private fun tiedSeason(): RegularSeasonTurn.Complete {
        val clubs = mapOf(0 to "A", 1 to "B", 2 to "C", 3 to "D")
        val fixtures = listOf(LeagueFixture(1, 1, 0), LeagueFixture(1, 2, 3),
            LeagueFixture(2, 0, 2), LeagueFixture(2, 1, 3),
            LeagueFixture(3, 0, 3), LeagueFixture(3, 1, 2)) +
            (4..34).flatMap { day -> listOf(LeagueFixture(day, 0, 2), LeagueFixture(day, 1, 3)) }
        val scores = listOf(Score(1, 0), Score(0, 0), Score(5, 0), Score(0, 1), Score(1, 0), Score(1, 0)) +
            List(62) { Score(0, 0) }
        return RegularSeasonTurns(1).resume(RegularSeason(clubs, fixtures).progress(scores), 42u) as RegularSeasonTurn.Complete
    }

    private fun playoffSquads(season: RegularSeason) = SeasonSquads(season.clubNames.keys.associateWith {
        (1..13).map { SeasonPlayer(it, it, 50, goalkeeper = it == 1 || it == 13) }
    })

    private fun flow(career: ManagerCareer, squads: SeasonSquads): ManagerFlow {
        val account = ClubFinance(100_000.0, 100_000.0, 0.0, 1, VenuePrices(10_000, 25_000, 1_000_000),
            openingRankIndex = 0)
        val opening = CareerOpening(career, squads, career.season.clubNames.mapValues {
            OpeningClub(tactic, TrainingFocus(), account)
        })
        return ManagerFlow(opening, folder.newFolder().toPath())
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
