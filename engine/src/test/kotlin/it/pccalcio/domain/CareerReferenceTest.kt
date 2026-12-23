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
    fun `original turns, credit, purchase and installment survive an explicit save and reload`() {
        val path = System.getProperty("pcCalcio.careerReferenceFixture")
        assumeTrue("Set -PcareerReferenceFixture to the output of the career verifier", path != null)
        val evidence = Evidence(File(requireNotNull(path)).readLines().map { it.split('\t') })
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
            career.setMatchFinanceDecisions(interTurn, MatchFinanceDecisions(venue = VenuePrices(85_847, 30_000, 1_500_000)))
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
        val bonusDraft = MatchFinanceDecisions(winBonus = expectedNext.winBonus, drawBonus = expectedNext.drawBonus)
        val edited = career.setMatchFinanceDecisions(purchased, bonusDraft)
        archive.save(0, edited)
        val loaded = (archive.load(0) as CareerArchiveLoad.Loaded).hub
        assertEquals(participants, loaded.participants)
        assertEquals(purchased.finance, loaded.finance)
        assertEquals(MatchFinanceDecisions(), loaded.financeDecisions)
        assertEquals(purchased.squads.roster(12), loaded.squads.roster(12))
        assertEquals(listOf(buyerNews), loaded.news(NewsCategory.MARKET))
        val refused = career.purchase(loaded, MarketListing(3, 5, price), price) as CareerTransfer.Rejected
        assertEquals(TransferIssue.ALREADY_PURCHASED, refused.issue)

        val interReport = career.play(career.setMatchFinanceDecisions(loaded, bonusDraft)) as CareerPlay.Report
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

        val homeDraft = career.setMatchFinanceDecisions(next,
            MatchFinanceDecisions(venue = VenuePrices(85_847, 30_000, 1_500_000)))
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
            val capacity = when (club) {
                12 -> 85_847
                16 -> 23_270
                else -> 80_000
            }
            return ClubFinance(fields[0].toDouble(), fields[1].toDouble(), fields[3].toDouble(),
                fields[4].toInt(), VenuePrices(capacity, fields[6].toInt(), fields[7].toInt()),
                fields[8].toDouble(), fields[9].toDouble(), fields[11].toLong(), fields[10].toLong(),
                fields[12].toInt(), fields[2].toDouble())
        }

        fun squads(label: String): SeasonSquads = SeasonSquads(rows.filter { it[0] == "player" && it[1] == label }
            .groupBy { it[2].toInt() }.mapValues { (club, players) ->
                players.map { row ->
                    val (id, origin, base, position, keeper) = row.drop(3).map(String::toInt)
                    SeasonPlayer(id, position, 65, goalkeeper = keeper == 1, name = "Player $club-$id",
                        originClubId = origin, basePosition = base)
                }
            })
    }
}

private fun SeasonPlayer.numericIdentity() = listOf(id, originClubId, basePosition, position)
