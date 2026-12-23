package it.pccalcio.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CareerReferenceTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `original CPU preparation matches opening benches and later unavailable-starter replacements`() {
        val evidence = loadEvidence()
        val formation = OriginalComputerFormation(evidence.openingClubs().mapValues { it.value.tactic.matrix })
        val opening = evidence.squads("opening-away")
        val secondManager = evidence.squads("second-manager")
        val preparedClubs = evidence.season.fixtures.take(9).flatMap { listOf(it.homeId, it.awayId) }.toSet() - setOf(1, 12, 3, 15, 16)
        for (club in preparedClubs) {
            val fixture = evidence.season.fixtures.first { it.involves(club) }
            assertEquals("Opening CPU club $club", secondManager.roster(club).associate { it.id to it.position },
                formation.positions(opening, fixture, club))
        }
        val before = evidence.squads("purchase")
        val after = evidence.squads("next-round")
        val clubWithAbsences = 14
        val fixture = evidence.season.fixtures.first { it.matchday == 2 && it.involves(clubWithAbsences) }
        assertEquals(after.roster(clubWithAbsences).associate { it.id to it.position },
            formation.positions(before, fixture, clubWithAbsences))
    }

    @Test
    fun `a fresh one-manager career can play all 34 rounds with generated CPU lineups`() {
        val evidence = loadEvidence()
        val opening = CareerOpening.original(evidence.season, "fresh-replay",
            evidence.squads("opening-away"), evidence.openingClubs())
        val career = opening.career
        val archive = CareerArchive(folder.newFolder().toPath(), career)
        var turn = opening.setup().enterName("REF").selectClub(1).continueCareer(1234u)
        var played = 0
        while (turn is CareerTurn.Hub) {
            val report = when (val play = career.play(turn)) {
                is CareerPlay.Report -> play
                is CareerPlay.ConfirmDefections -> career.confirmDefections(play) as CareerPlay.Report
                else -> error("Invalid turn at ${turn.fixture}: $play")
            }
            turn = career.continueAfter(report)
            if (++played == 17) {
                val hub = turn as CareerTurn.Hub
                archive.save(5, hub)
                val restored = (archive.load(5) as CareerArchiveLoad.Loaded).hub
                assertEquals(hub.progress.playedScores, restored.progress.playedScores)
                assertEquals(hub.squads.matchInput(hub.fixture), restored.squads.matchInput(hub.fixture))
                turn = restored
            }
        }
        val finished = turn as CareerTurn.Finished
        assertEquals(34, played)
        assertEquals(306, finished.progress.playedScores.size)
        assertEquals(18, finished.progress.standings().size)
    }

    @Test
    fun `original fresh opening hands the same fixture from away to home and resumes away after load`() {
        val evidence = loadEvidence()
        val fixture = LeagueFixture(1, 15, 3)
        val bari = CareerManager("bar", fixture.homeId)
        val lazio = CareerManager("laz", fixture.awayId)
        val start = "opening-away"
        val submitted = "opening-submitted-away"
        val finished = "opening-variant-after"
        val originalScores = evidence.scores(finished)
        val calls = mutableListOf<LeagueFixture>()
        val rules = object : MatchRules {
            override val version = "recorded-opening"
            override fun simulate(match: MatchInput, seed: UInt): MatchOutcome {
                val next = LeagueFixture(match.roundIndex + 1, match.home.teamId, match.away.teamId)
                if (next == fixture) {
                    val opening = evidence.squads(start)
                    assertEquals(opening.matchInput(next), match)
                }
                calls.add(next)
                return MatchOutcome(originalScores[evidence.season.fixtures.indexOf(next)],
                    emptyList(), emptyList(), emptyList(), seed + 1u)
            }
        }
        val career = ManagerCareer(evidence.season, "opening-reference", ComputerFormation { _, _, club ->
            assertFalse("Both sides are human-managed and must keep their own formation", club in setOf(3, 15))
            emptyMap()
        }, rules)
        val opening = CareerOpening(career, evidence.squads(start), evidence.openingClubs())
        val directory = folder.newFolder().toPath()
        val archive = CareerArchive(directory, career)
        val setup = opening.setup()
        assertFalse(setup.canContinue)
        assertThrows(IllegalStateException::class.java) { setup.continueCareer(100u) }
        assertThrows(IllegalArgumentException::class.java) { setup.selectClub(bari.clubId) }
        val homeOnly = setup.enterName(bari.name).selectClub(bari.clubId)
        assertThrows(IllegalArgumentException::class.java) { homeOnly.enterName(lazio.name).selectClub(bari.clubId) }
        val both = homeOnly.enterName(lazio.name).selectClub(lazio.clubId)
        val away = both.continueCareer(100u) as CareerTurn.Hub
        assertEquals(listOf(bari, lazio), away.participants.map { it.manager })
        assertEquals(lazio, away.manager)
        assertEquals(fixture, away.fixture)
        assertEquals(evidence.scores(start), away.progress.playedScores)
        assertFalse(away.standingsAvailable)
        assertEquals(evidence.openingClubs().getValue(lazio.clubId).tactic, away.tactic)
        assertEquals(evidence.account(start, lazio.clubId), away.finance)
        val opponents = career.inspectOpponents(away)
        val homeSelection = opponents.select(bari.clubId, 2)
        val awaySelection = homeSelection.select(lazio.clubId, 2)
        assertEquals(bari, homeSelection.home.manager)
        assertEquals(lazio, awaySelection.away.manager)
        assertEquals(74, opponents.home.averageRating)
        assertEquals(80, opponents.away.averageRating)
        assertEquals(bari.clubId, homeSelection.marker?.clubId)
        assertEquals(awaySelection.away.starters[1], awaySelection.marker?.player)
        assertEquals(PlayerSkills(73, 76, 77, 77), awaySelection.marker?.player?.skills)
        assertEquals(99, awaySelection.marker?.player?.energy)
        assertEquals(PlayerRole.DEFENDER, awaySelection.marker?.player?.coaching?.role)
        assertEquals(away.tactic.matrix.position(2, TacticalPhase.ATTACK), awaySelection.marker?.attack)
        assertEquals(evidence.scores(start), away.progress.playedScores)
        val reversed = setup.enterName(lazio.name).selectClub(lazio.clubId).enterName(bari.name).selectClub(bari.clubId)
        assertEquals(lazio, (reversed.continueCareer(100u) as CareerTurn.Hub).manager)

        val expectedAway = evidence.account(submitted, lazio.clubId)
        fun enterBonuses(hub: CareerTurn.Hub) = career.adjustMatchBonus(
            career.adjustMatchBonus(hub, ResultBonus.WIN, Adjustment.INCREASE), ResultBonus.DRAW, Adjustment.INCREASE)
        val withBonus = enterBonuses(away)
        assertEquals(expectedAway.winBonus, withBonus.financeDecisions.winBonus, 0.000001)
        assertEquals(expectedAway.drawBonus, withBonus.financeDecisions.drawBonus, 0.000001)
        assertEquals(0.0, career.adjustMatchBonus(withBonus, ResultBonus.DRAW, Adjustment.DECREASE)
            .financeDecisions.drawBonus, 0.000001)
        assertEquals(away.finance, withBonus.finance)
        val home = (career.play(withBonus) as CareerPlay.Handoff).hub
        assertEquals(bari, home.manager)
        assertEquals(fixture, home.fixture)
        assertEquals(evidence.scores("opening-home"), home.progress.playedScores)
        assertEquals(100u, home.turn.seed)
        assertEquals(emptyList<LeagueFixture>(), calls)
        assertEquals(expectedAway, home.state.market?.accounts?.get(lazio.clubId))

        archive.save(0, home)
        assertEquals(CareerArchiveEntry.Saved(bari, 1), archive.entries()[0])
        assertFalse(opening.setup().canContinue)
        val reloaded = (archive.load(0) as CareerArchiveLoad.Loaded).hub
        assertEquals(lazio, reloaded.manager)
        assertEquals(expectedAway, reloaded.finance)
        assertEquals(MatchFinanceDecisions(), reloaded.financeDecisions)
        assertEquals(opponents.away.starters, career.inspectOpponents(reloaded).away.starters)
        val resumedHome = (career.play(enterBonuses(reloaded)) as CareerPlay.Handoff).hub

        val expectedHome = evidence.account(finished, bari.clubId)
        val venueDraft = career.adjustVenuePrice(
            career.adjustVenuePrice(resumedHome, PriceControl.TICKETS, Adjustment.INCREASE),
            PriceControl.ADVERTISING, Adjustment.INCREASE)
        assertEquals(expectedHome.venue, venueDraft.financeDecisions.venue)
        val maxTickets = (1..10).fold(venueDraft) { hub, _ ->
            career.adjustVenuePrice(hub, PriceControl.TICKETS, Adjustment.INCREASE)
        }
        assertEquals(expectedHome.venue.copy(ticketPrice = 45_000), maxTickets.financeDecisions.venue)
        val maxBonus = (1..100).fold(away) { hub, _ ->
            career.adjustMatchBonus(hub, ResultBonus.WIN, Adjustment.INCREASE)
        }
        assertEquals(22 * expectedAway.winBonus, maxBonus.financeDecisions.winBonus, 0.000001)
        assertEquals(0.0, maxBonus.financeDecisions.drawBonus, 0.000001)
        val report = career.play(venueDraft) as CareerPlay.Report
        assertEquals(listOf(fixture), calls)
        assertEquals(fixture, report.fixture)
        assertEquals(originalScores.first(), report.outcome.score)
        assertEquals(MatchGate(59_000, 100, 1_770_000_000, 100, 45_000_000), report.gate)
        val cash = report.state.statements.getValue(bari.clubId)
        assertEquals(expectedHome.cash, cash.current.cash, 0.001)
        assertEquals(expectedHome.venue, cash.current.venue)
        val awayCash = report.state.statements.getValue(lazio.clubId)
        assertEquals(expectedAway.drawBonus, awayCash.resultBonus, 0.001)
        val next = career.continueAfter(report) as CareerTurn.Hub
        assertEquals(bari, next.manager)
        assertEquals(LeagueFixture(2, 1, 15), next.fixture)
        assertEquals(originalScores, next.progress.playedScores)
        assertEquals(true, next.standingsAvailable)
    }

    @Test
    fun `original turns, credit, purchase and installment survive an explicit save and reload`() {
        val evidence = loadEvidence()
        val juve = CareerParticipant(CareerManager("One", 1), tactic("First"))
        val inter = CareerParticipant(CareerManager("Two", 12), tactic("Second"))
        val participants = listOf(juve, inter)
        val clubs = participants.map { it.manager.clubId }.toSet()
        val initialAccounts = evidence.season.clubNames.keys.associateWith { evidence.account("first-manager", it) }
        val recorded = evidence.scores("next-round")
        val calls = mutableListOf<LeagueFixture>()
        val rules = object : MatchRules {
            override val version = "recorded-career"
            override fun simulate(match: MatchInput, seed: UInt): MatchOutcome {
                val fixture = LeagueFixture(match.roundIndex + 1, match.home.teamId, match.away.teamId)
                calls.add(fixture)
                val index = evidence.season.fixtures.indexOf(fixture)
                return MatchOutcome(recorded[index], emptyList(), emptyList(), emptyList(), seed + 1u)
            }
        }
        val career = ManagerCareer(evidence.season, "career-reference", ComputerFormation { _, _, club ->
            assertFalse("Never prepare a managed lineup as CPU", club in clubs)
            emptyMap()
        }, rules)
        val start = career.restore(CareerState(participants, evidence.squads("first-manager"),
            PlayerMarket(initialAccounts, clubs)), 20u, evidence.scores("first-manager"))
        assertEquals(juve.manager, start.manager)
        assertEquals(LeagueFixture(1, 16, 1), start.fixture)
        val firstReport = career.play(start) as CareerPlay.Report
        assertEquals(listOf(start.fixture), calls)
        val interTurn = career.continueAfter(firstReport) as CareerTurn.Hub
        assertEquals(evidence.scores("second-manager"), interTurn.progress.playedScores)
        assertEquals(LeagueFixture(1, 7, 12), interTurn.fixture)
        assertEquals(inter.manager, interTurn.manager)
        assertEquals(inter.tactic, interTurn.tactic)
        assertEquals(evidence.account("second-manager", 12), interTurn.finance)
        assertThrows(IllegalArgumentException::class.java) {
            career.adjustVenuePrice(interTurn, PriceControl.TICKETS, Adjustment.INCREASE)
        }

        val expectedCredit = evidence.account("credit", 12)
        val credit = career.changeRepaymentTerm(career.borrowCredit(interTurn,
            (expectedCredit.credit - requireNotNull(interTurn.finance).credit).toLong()), expectedCredit.repaymentWeeks)
        assertEquals(expectedCredit, credit.finance)

        val price = evidence.account("purchase", 12).purchased
        val listing = MarketListing(3, 6, price)
        val accepted = career.purchase(credit, listing, price) as CareerTransfer.Accepted
        val purchased = accepted.hub
        assertEquals(evidence.account("purchase", 12), purchased.finance)
        assertEquals(evidence.account("purchase", 3), purchased.state.market?.accounts?.get(3))
        val expectedSquads = evidence.squads("purchase")
        for (club in listOf(3, 12)) {
            assertEquals(expectedSquads.roster(club).map(SeasonPlayer::numericIdentity),
                purchased.squads.roster(club).map(SeasonPlayer::numericIdentity))
        }
        val buyerNews = purchased.news(NewsCategory.MARKET).single()
        assertEquals(CareerNews(NewsCategory.MARKET, 1, 12, "Player 3-6", 3, price), buyerNews)

        val pathToSlots = folder.newFolder().toPath()
        val archive = CareerArchive(pathToSlots, career)
        val expectedNext = evidence.account("next-round", 12)
        fun offerBonuses(hub: CareerTurn.Hub) = career.adjustMatchBonus(
            career.adjustMatchBonus(hub, ResultBonus.WIN, Adjustment.INCREASE), ResultBonus.DRAW, Adjustment.INCREASE)
        val edited = offerBonuses(purchased)
        assertEquals(expectedNext.winBonus, edited.financeDecisions.winBonus, 0.000001)
        assertEquals(expectedNext.drawBonus, edited.financeDecisions.drawBonus, 0.000001)
        archive.save(0, edited)
        val loaded = (archive.load(0) as CareerArchiveLoad.Loaded).hub
        assertEquals(participants, loaded.participants)
        assertEquals(purchased.finance, loaded.finance)
        assertEquals(MatchFinanceDecisions(), loaded.financeDecisions)
        assertEquals(purchased.squads.roster(12), loaded.squads.roster(12))
        assertEquals(listOf(buyerNews), loaded.news(NewsCategory.MARKET))
        val refused = career.purchase(loaded, MarketListing(3, 5, price), price) as CareerTransfer.Rejected
        assertEquals(TransferIssue.ALREADY_PURCHASED, refused.issue)

        val interReport = career.play(offerBonuses(loaded)) as CareerPlay.Report
        assertEquals(recorded[8], interReport.outcome.score)
        val next = career.continueAfter(interReport) as CareerTurn.Hub
        assertEquals(LeagueFixture(2, 12, 6), next.fixture)
        assertEquals(inter.manager, next.manager)
        assertEquals(recorded, next.progress.playedScores)
        val cash = requireNotNull(next.weeklyCash)
        assertEquals(evidence.installment("next-round", 12), cash.installment, 0.001)
        assertEquals(expectedNext.cash, cash.current.cash, 0.001)
        assertEquals(expectedNext.copy(cash = cash.current.cash, openingRankIndex = cash.current.openingRankIndex),
            cash.current)
        assertEquals(purchased.finance, cash.previous)

        val homeDraft = career.adjustVenuePrice(
            career.adjustVenuePrice(next, PriceControl.TICKETS, Adjustment.INCREASE),
            PriceControl.ADVERTISING, Adjustment.INCREASE)
        archive.save(1, homeDraft)
        val reopenedCareer = ManagerCareer(evidence.season, "career-reference", ComputerFormation { _, _, _ -> emptyMap() }, rules)
        val reopened = (CareerArchive(pathToSlots, reopenedCareer).load(1) as CareerArchiveLoad.Loaded).hub
        assertEquals(next.fixture, reopened.fixture)
        assertEquals(evidence.account("unsaved-price-draft", 12).venue, reopened.finance?.venue)
        assertNull(reopened.financeDecisions.venue)
        assertEquals(cash, reopened.weeklyCash)
        assertEquals(listOf(buyerNews), reopened.news(NewsCategory.MARKET))
    }

    private fun tactic(name: String) = Tactic(name, TacticMatrix(List(TacticMatrix.WORD_COUNT) { 0 }))

    private fun loadEvidence(): Evidence {
        val path = System.getProperty("pcCalcio.careerReferenceFixture")
        assumeTrue("Set -PcareerReferenceFixture to the output of the career verifier", path != null)
        return Evidence(File(requireNotNull(path)).readLines().map { it.split('\t') })
    }

    private class Evidence(private val rows: List<List<String>>) {
        val season = RegularSeason((0..17).associateWith(Int::toString), rows.filter { it[0] == "fixture" }
            .map { (_, day, home, away) -> LeagueFixture(day.toInt(), home.toInt(), away.toInt()) })

        fun scores(label: String) = rows.filter { it[0] == "score" && it[1] == label }
            .map { (_, _, home, away) -> Score(home.toInt(), away.toInt()) }

        private fun finance(label: String, club: Int) = rows.single {
            it[0] == "account" && it[1] == label && it[2].toInt() == club
        }.drop(3)

        fun installment(label: String, club: Int) = finance(label, club)[5].toDouble()

        fun account(label: String, club: Int): ClubFinance {
            val fields = finance(label, club)
            val capacity = capacities[club]
            return ClubFinance(fields[0].toDouble(), fields[1].toDouble(), fields[3].toDouble(),
                fields[4].toInt(), VenuePrices(capacity, fields[6].toInt(), fields[7].toInt()),
                fields[8].toDouble(), fields[9].toDouble(), fields[11].toLong(), fields[10].toLong(),
                fields[12].toInt(), fields[2].toDouble())
        }

        fun squads(label: String): SeasonSquads = SeasonSquads(rows.filter { it[0] == "player" && it[1] == label }
            .groupBy { it[2].toInt() }.mapValues { (club, players) ->
                players.map { row ->
                    val (id, origin, base, position, keeper) = row.drop(3).map(String::toInt)
                    val status = row[12].toInt()
                    val absence = if (status == 0) null else
                        PlayerAbsence(AbsenceCause.entries[status - 1], row[13].toInt(), row[14].toInt())
                    SeasonPlayer(id, position, row[9].toInt(), absence, row[15].toInt(),
                        goalkeeper = keeper == 1, foreign = row[8] == "1", name = "Player $club-$id",
                        originClubId = origin, basePosition = base,
                        coaching = PlayerCoaching(PlayerRole.entries[row[10].toInt()], row[11].toInt()),
                        skills = PlayerSkills(row[16].toInt(), row[17].toInt(), row[18].toInt(), row[19].toInt()))
                }
            })

        fun openingClubs(): Map<Int, OpeningClub> = rows.filter { it[0] == "opening-club" }.associate { row ->
            val club = row[1].toInt()
            val (defence, midfield, attack) = row.drop(2).take(3).map(String::toInt)
            val matrix = TacticMatrix(row.drop(5).map(String::toInt))
            club to OpeningClub(Tactic("Club $club", matrix), TrainingFocus(defence, midfield, attack), account("opening-away", club))
        }

        private companion object {
            val capacities = listOf(85_847, 71_012, 43_868, 82_656, 29_048, 82_126, 82_656, 71_012, 26_000,
                20_024, 43_868, 43_177, 85_847, 15_455, 47_495, 59_000, 23_270, 29_500)
        }
    }
}

private fun SeasonPlayer.numericIdentity() = listOf(id, originClubId, basePosition, position)
