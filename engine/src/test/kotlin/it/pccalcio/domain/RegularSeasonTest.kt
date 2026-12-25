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
        val captured = referenceSeason(rows)
        val scores = captured.playedScores
        val fixtures = captured.season.fixtures
        val saved = captured.season.progress(scores.take(firstTurn.toInt()))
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
        assertEquals(referenceStandings(rows), next.progress.standings())
        assertNull(next.progress.results(3).first().score)

        val ranks = rows.filter { it.first() == "standing-ranks" }.associate { (_, club, rank, previous) ->
            club.toInt() to (rank.toInt() to previous.toInt())
        }
        assertEquals(18, ranks.size)
        val table = CareerStandings(next.progress, 1, ranks.mapValues { it.value.second })
        assertEquals(0, table.leaderClubId)
        assertEquals(1, table.rows.single { it.managed }.standing.clubId)
        assertEquals(
            listOf(
                StandingMovement.UNCHANGED, StandingMovement.UP, StandingMovement.UP, StandingMovement.UNCHANGED,
                StandingMovement.UP, StandingMovement.UP, StandingMovement.DOWN, StandingMovement.UP, StandingMovement.UP,
                StandingMovement.UP, StandingMovement.DOWN, StandingMovement.UP, StandingMovement.DOWN, StandingMovement.UP,
                StandingMovement.DOWN, StandingMovement.DOWN, StandingMovement.UP, StandingMovement.DOWN,
            ),
            table.rows.map { it.movement },
        )
        assertEquals(ranks.mapValues { it.value.first }, table.rows.associate { it.standing.clubId to it.standing.rank - 1 })

        val results = CareerResults(next.progress, 1, next.fixture.matchday)
        assertEquals(2, results.matchday)
        assertEquals(next.fixture, results.rows().single { it.managed }.fixture)
        val previous = results.move(Adjustment.DECREASE)
        assertEquals(false, previous.canGoBack)
        assertEquals(1, previous.move(Adjustment.DECREASE).matchday)
        assertEquals(listOf(15, 16, 14, 0, 5, 4, 6, 2, 7), previous.rows().map { it.fixture.homeId })
        assertEquals(CareerResultRow(LeagueFixture(1, 16, 1), Score(3, 3), true), previous.rows().single { it.managed })
        val future = results.move(Adjustment.INCREASE)
        assertEquals(3, future.matchday)
        assertEquals(List<Score?>(9) { null }, future.rows().map { it.score })
        val last = (4..34).fold(future) { page, _ -> page.move(Adjustment.INCREASE) }
        assertEquals(34, last.matchday)
        assertEquals(false, last.canGoForward)
        assertEquals(34, last.move(Adjustment.INCREASE).matchday)
    }

    @Test
    fun `standings movement compares the two most recent published tables, never the active round`() {
        val season = RegularSeason(mapOf(0 to "A", 1 to "B", 2 to "C", 3 to "D"),
            (1..3).flatMap { day -> listOf(LeagueFixture(day, 0, 1), LeagueFixture(day, 2, 3)) })
        val scores = listOf(Score(1, 0), Score(0, 0), Score(0, 3), Score(0, 0), Score(9, 0))
        val opening = mapOf(0 to 3, 1 to 0, 2 to 1, 3 to 2)
        val unpublished = CareerStandings(season.progress(scores.take(1)), 0, opening)
        assertEquals(emptyList<CareerStandingRow>(), unpublished.rows)
        val published = CareerStandings(season.progress(scores), 0, opening)
        assertEquals(1, published.leaderClubId)
        assertEquals(listOf(1, 0, 2, 3), published.rows.map { it.standing.clubId })
        assertEquals(listOf(StandingMovement.UP, StandingMovement.DOWN, StandingMovement.DOWN, StandingMovement.DOWN),
            published.rows.map { it.movement })
    }

    @Test
    fun `stock manager formation and match gate agree with the recorded save and report`() {
        val fixture = System.getProperty("pcCalcio.referenceFixture")
        assumeTrue("Set -PreferenceFixture to the output of the reference verifier", fixture != null)
        val rows = File(requireNotNull(fixture)).readLines().map { it.split('\t') }
        val before = referenceSquads(rows, "before-swap")
        val expected = referenceSquads(rows, "after-swap")
        val afterMatch = referenceSquads(rows, "next-turn-rosters")
        val swap = before.swapPositions(1, 15, 17) as FormationSwap.Accepted
        assertEquals(expected.roster(1), swap.squads.roster(1))
        assertEquals(FormationReadiness.Ready, swap.squads.formation(1))
        assertEquals(FormationReadiness.Defections(listOf(4)), afterMatch.formation(1))
        val suspended = afterMatch.roster(1).single { it.id == 4 }
        val replaced = (afterMatch.swapPositions(1, 4, 17) as FormationSwap.Accepted).squads
        val reserveFirst = (afterMatch.swapPositions(1, 17, 4) as FormationSwap.Accepted).squads
        assertEquals(FormationReadiness.Ready, replaced.formation(1))
        assertEquals(replaced.roster(1), reserveFirst.roster(1))
        assertEquals(suspended.copy(position = 14), replaced.roster(1).single { it.id == 4 })
        assertEquals(FormationSwap.Rejected(FormationIssue.UNAVAILABLE_SELECTION), replaced.swapPositions(1, 4, 17))

        val (_, rank, capacity, ticketPrice, advertisingPrice) = rows.single { it[0] == "gate-input" }
        val (spectators, ticketPercentage, tickets, advertisingPercentage, advertising) =
            rows.single { it[0] == "gate-report" }.drop(1)
        val opening = LeagueFixture(1, 16, 1)
        val gate = MatchGateRules.calculate(opening, rank.toInt(),
            VenuePrices(capacity.toInt(), ticketPrice.toInt(), advertisingPrice.toInt()))
        assertEquals(MatchGate(spectators.toInt(), ticketPercentage.toInt(), tickets.toLong(),
            advertisingPercentage.toInt(), advertising.toLong()), gate)
    }

    @Test
    fun `formation swaps reject an outfield goalkeeper or a fourth foreign starter`() {
        val players = (1..13).map { slot ->
            SeasonPlayer(slot, slot, 60, goalkeeper = slot == 1, foreign = slot in 2..4 || slot == 12)
        }
        val squads = SeasonSquads(mapOf(0 to players))
        assertEquals(FormationSwap.Rejected(FormationIssue.GOALKEEPER_REQUIRED), squads.swapPositions(0, 1, 13))
        assertEquals(FormationSwap.Rejected(FormationIssue.FOREIGN_LIMIT), squads.swapPositions(0, 5, 12))
        val replacement = squads.swapPositions(0, 2, 12) as FormationSwap.Accepted
        assertEquals(FormationReadiness.Ready, replacement.squads.formation(0))
    }

    @Test
    fun `a benched injured starter keeps the countdown until he recovers`() {
        val injury = PlayerAbsence(AbsenceCause.INJURY, startRound = 4, duration = 3)
        val players = (1..12).map { slot ->
            SeasonPlayer(slot, slot, 60, absence = injury.takeIf { slot == 8 }, goalkeeper = slot == 1)
        }
        val squads = SeasonSquads(mapOf(0 to players))
        val changed = (squads.swapPositions(0, 12, 8) as FormationSwap.Accepted).squads
        for ((day, remaining) in listOf(5 to 3, 6 to 2, 7 to 1)) {
            val player = changed.recoverAfterMatchday(day).roster(0).single { it.id == 8 }
            assertEquals(12, player.position)
            assertEquals(remaining, player.absence?.remainingMatchdays(day))
        }
        val recovered = changed.recoverAfterMatchday(8)
        assertEquals(null, recovered.roster(0).single { it.id == 8 }.absence)
        assertEquals(FormationReadiness.Ready, recovered.formation(0))
    }

    private fun LeagueFixture.matchInput(): MatchInput =
        MatchInput(MatchLineup(homeId, emptyList()), MatchLineup(awayId, emptyList()), matchday - 1)

    private class RecordedScores(private val scores: List<Score>, private val firstSeed: UInt) : MatchRules {
        override val version = "recorded-scores"

        override fun simulate(match: MatchInput, seed: UInt): MatchOutcome =
            MatchOutcome(scores[(seed - firstSeed).toInt()], emptyList(), emptyList(), emptyList(), seed + 1u)
    }
}
