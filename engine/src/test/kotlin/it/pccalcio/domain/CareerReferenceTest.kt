package it.pccalcio.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CareerReferenceTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun `fresh setup opens the seeded original market and explicit reload does not generate it again`() {
        val opening = CareerOpeningLoader.load(File(System.getProperty("pcCalcio.openingData")).readText())
        val flow = ManagerFlow(opening, folder.newFolder().toPath())
        fun register(setup: ManagerFlow.Setup) = setup
            .edit { enterName("Bari manager").selectClub(15) }
            .edit { enterName("Lazio manager").selectClub(3) }

        val fresh = flow.mainMenu().enterManager()
        val started = flow.showHub(register(fresh).continueCareer(2u) as CareerTurn.Hub)
        val hub = started.turn
        assertEquals(LeagueFixture(1, 15, 3), hub.fixture)
        assertEquals(3, hub.manager.clubId)
        assertEquals(emptyList<Score>(), hub.progress.playedScores)
        assertEquals(3944212119u, hub.turn.seed)
        assertEquals(listOf(
            MarketListing(0, 22, 10_588_000_000, 1),
            MarketListing(5, 16, 2_588_000_000, 1),
            MarketListing(7, 3, 1_294_000_000, 1),
            MarketListing(11, 8, 800_000_000, 1),
            MarketListing(13, 8, 705_000_000, 1),
            MarketListing(WORLD_XI_CLUB, 20, 7_058_000_000, 1),
        ), hub.purchaseListings)
        assertFalse(WORLD_XI_CLUB in fresh.registration.availableClubs)
        assertEquals(null, hub.saleListing)

        val saved = started.openSaveArchive().requestSave(0).confirm() as ManagerFlow.SaveArchive
        val setup = saved.returnToHub().requestExit().confirm().enterManager()
        assertFalse(setup.registration.canContinue)
        val restarted = register(setup).continueCareer(1234u) as CareerTurn.Hub
        assertEquals(3739196110u, restarted.turn.seed)
        assertEquals(listOf(
            MarketListing(0, 20, 3_529_000_000, 1),
            MarketListing(13, 8, 705_000_000, 1),
        ), restarted.purchaseListings)
        val load = setup.openLoadArchive().select(0).requestLoad().confirm() as ManagerFlow.LoadAcknowledgement
        val restored = load.acknowledge().turn
        assertEquals(hub.purchaseListings, restored.purchaseListings)
        assertEquals(hub.squads.worldXi, restored.squads.worldXi)
        assertEquals(hub.turn.seed, restored.turn.seed)
    }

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
    fun `CPU preparation at the first two managed hubs agrees with all original roster positions`() {
        val evidence = loadEvidence()
        val clubs = evidence.openingClubs()
        val opening = evidence.squads("opening-away")
        val scores = evidence.scores("second-manager")
        val rules = object : MatchRules {
            override val version = "recorded-cpu-preparation"
            override fun simulate(match: MatchInput, seed: UInt) =
                MatchOutcome(scores[seed.toInt()], emptyList(), emptyList(), emptyList(), seed + 1u)
        }
        val career = ManagerCareer(evidence.season, "cpu-preparation-reference",
            OriginalComputerFormation(clubs.mapValues { it.value.tactic.matrix }), rules)
        val managers = listOf(1, 12).map { club -> CareerParticipant(CareerManager("Manager $club", club),
            clubs.getValue(club).tactic) }
        val first = career.start(managers, 0u, opening) as CareerTurn.Hub
        val second = career.continueAfter(career.play(first) as CareerPlay.Report) as CareerTurn.Hub

        fun verifyHub(label: String, hub: CareerTurn.Hub) {
            val expected = evidence.squads(label)
            assertEquals(evidence.scores(label), hub.progress.playedScores)
            assertEquals(evidence.season.fixtures[hub.progress.playedScores.size], hub.fixture)
            for (club in expected.clubIds) {
                assertEquals("$label: club $club", expected.roster(club).map(SeasonPlayer::position),
                    hub.squads.roster(club).map(SeasonPlayer::position))
            }
        }

        verifyHub("first-manager", first)
        verifyHub("second-manager", second)
    }

    @Test
    fun `Formazione starts without player detail and groups the roster by the live lineup`() {
        val opening = CareerOpeningLoader.load(File(System.getProperty("pcCalcio.openingData")).readText())
        val start = opening.setup().enterName("REF").selectClub(1).continueCareer(1234u) as CareerTurn.Hub
        val formation = start.squads.inspectFormation(1)
        assertNull(formation.selected)
        assertEquals(79, formation.averageRating)
        assertEquals((1..11).toList(), formation.starters.map(SeasonPlayer::position))
        assertEquals((12..16).toList(), formation.reserves.map(SeasonPlayer::position))
        assertEquals((17..20).toList(), formation.notCalledUp.map(SeasonPlayer::position))
        val forward = formation.starters.last()
        val replacement = formation.reserves.single { it.position == 14 }
        val swapped = opening.career.swapPositions(start, forward.id, replacement.id) as CareerSwap.Accepted
        val selected = swapped.hub.squads.inspectFormation(1).select(forward.id)
        assertEquals(replacement.id, selected.starters.last().id)
        assertEquals(14, selected.selected?.position)
        assertEquals(PlayerSkills(82, 85, 86, 68), selected.selected?.skills)
    }

    @Test
    fun `a fresh one-manager career can play all 34 rounds with generated CPU lineups`() {
        val evidence = loadEvidence()
        val opening = CareerOpeningLoader.load(File(System.getProperty("pcCalcio.openingData")).readText())
        val career = opening.career
        assertEquals(evidence.season.fixtures, career.season.fixtures)
        val untouched = opening.setup().enterName("Bari manager").selectClub(15)
            .enterName("Lazio manager").selectClub(3).continueCareer(1234u) as CareerTurn.Hub
        val reference = evidence.squads("opening-away")
        for (club in reference.clubIds) {
            assertEquals(reference.roster(club).map { it.copy(name = null) },
                untouched.squads.roster(club).map { it.copy(name = null) })
            assertEquals(evidence.account("opening-away", club), untouched.state.market?.accounts?.get(club))
        }
        assertEquals(emptyList<Score>(), untouched.progress.playedScores)
        val archive = CareerArchive(folder.newFolder().toPath(), career)
        var turn = opening.setup().enterName("REF").selectClub(1).continueCareer(1234u)
        var played = 0
        while (turn is CareerTurn.Hub) {
            val roster = turn.squads.roster(turn.manager.clubId)
            val startingKeeper = roster.single { it.position == 1 }
            val ready = if (startingKeeper.absence == null) turn else {
                val replacement = roster.first { it.position > 11 && it.goalkeeper && it.absence == null }
                (career.swapPositions(turn, startingKeeper.id, replacement.id) as CareerSwap.Accepted).hub
            }
            val report = when (val play = career.play(ready)) {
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
    fun `next season reproduces the original rollover and can be reloaded before the second manager arrives`() {
        val evidence = loadEvidence()
        val season = evidence.season
        val squads = postPurchase(evidence).first.addInjury(1, 0, PlayerAbsence(AbsenceCause.INJURY, 33, 7))
        val endedSquads = SeasonSquads((squads.clubIds + WORLD_XI_CLUB).associateWith { club ->
            squads.roster(club).map { if (club in setOf(1, WORLD_XI_CLUB)) it.copy(accumulatedYellows = 4) else it }
        })
        val clubs = evidence.openingClubs()
        val participants = listOf(1, 12).map { club ->
            CareerParticipant(CareerManager("Manager $club", club), tactic("Custom $club"), TrainingFocus(12, 24, 39))
        }
        val managers = participants.map { it.manager.clubId }.toSet()
        val rules = object : MatchRules {
            override val version = "rollover-reference"
            override fun simulate(match: MatchInput, seed: UInt) =
                MatchOutcome(Score(0, 0), emptyList(), emptyList(), emptyList(), seed)
        }
        fun newCareer() = ManagerCareer(season, "rollover-reference", ComputerFormation { _, _, _ -> emptyMap() }, rules)
        val career = newCareer()
        val account = ClubFinance(8e9, 25_202_538_155.361614, 800e6, 4, VenuePrices(50_000, 30_000, 2_000_000),
            winBonus = 50e6, drawBonus = 25e6, purchased = 75_000_000, sold = 50_000_000,
            openingRankIndex = 3, priorCash = 6e9, televisionAwards = 3, lastTelevisedMatchday = 33)
        val statements = managers.associateWith {
            WeeklyCash(account.copy(credit = 1e9), account, 100L, 200L, 300.0, 400.0, 1e9 * 12 / 5200, 200e6)
        }
        val accounts = clubs.mapValues { (club, opening) -> if (club in managers) account else opening.finance }
        val oldListing = MarketListing(1, 0, 2_000_000_000, 34, MarketOffer(12, 1_000_000_000))
        val oldMarket = PlayerMarket(accounts, managers, mapOf(1 to 34), mapOf(19 to oldListing))
        val oldNews = NewsFeed(listOf(CareerNews(NewsCategory.INJURIES, 34, 1, "Previous season")))
        val state = CareerState(participants, endedSquads, oldMarket, oldNews, statements)
        val progress = season.progress(season.fixtures.map { fixture ->
            when (1) {
                fixture.homeId -> Score(1, 0)
                fixture.awayId -> Score(0, 1)
                else -> Score(0, 0)
            }
        })
        val complete = RegularSeasonTurn.Complete(progress, 2u)
        val directory = folder.newFolder().toPath()
        val flow = ManagerFlow(CareerOpening(career, squads, clubs), directory)
        val menu = flow.showFinale(CareerTurn.Finished(state, complete, career)) as ManagerFlow.FinalMenu
        assertEquals(1, menu.champion.clubId)
        assertEquals(102, menu.openFinalStandings().rows.first().points)
        val returned = menu.returnToMainMenu().enterManager()
        assertFalse(returned.registration.canContinue)
        assertEquals(List(10) { CareerArchiveEntry.Empty }, returned.openLoadArchive().entries())

        val next = (menu.startNextSeason() as ManagerFlow.Hub).turn
        assertEquals(LeagueFixture(1, 16, 1), next.fixture)
        assertEquals(listOf(Score(0, 0)), next.progress.playedScores)
        assertFalse(next.standingsAvailable)
        assertEquals(3944212119u, next.turn.seed)
        assertEquals(participants, next.participants)
        for (club in squads.clubIds + WORLD_XI_CLUB) {
            assertEquals(endedSquads.roster(club).map { it.copy(absence = null, accumulatedYellows = 0) },
                next.squads.roster(club))
        }
        val market = requireNotNull(next.state.market)
        assertEquals(emptyMap<Int, Int>(), market.negotiatedOn)
        assertEquals(mapOf(
            0 to MarketListing(0, 22, 10_588_000_000, 1),
            1 to MarketListing(5, 16, 2_588_000_000, 1),
            2 to MarketListing(7, 3, 1_294_000_000, 1),
            3 to MarketListing(11, 8, 800_000_000, 1),
            4 to MarketListing(14, 8, 1_411_000_000, 1),
            10 to MarketListing(WORLD_XI_CLUB, 20, 7_058_000_000, 1),
        ), market.slots)
        assertEquals(emptyList<CareerNews>(), next.news(NewsCategory.INJURIES))
        val news = next.news(NewsCategory.MARKET)
        assertEquals(listOf(0, 5, WORLD_XI_CLUB), news.map(CareerNews::clubId))
        assertEquals(listOf(10_588_000_000, 2_588_000_000, 7_058_000_000), news.map(CareerNews::amount))
        assertTrue(news.all { it.matchday == 1 && it.marketAction == MarketNewsAction.LISTED })
        val renewed = account.copy(openingRankIndex = 0, televisionAwards = 0, lastTelevisedMatchday = null)
        assertEquals(renewed, next.finance?.copy(cash = account.cash))
        assertEquals(5_772_692_307.692307, requireNotNull(next.finance).cash, 0.000002)
        assertEquals(account.cash, market.accounts.getValue(12).cash, 0.0)
        assertNull(next.weeklyCash)

        val save = flow.showHub(next).openSaveArchive().requestSave(8).confirm() as ManagerFlow.SaveArchive
        assertEquals(CareerArchiveEntry.Saved(participants.first().manager, 1), save.entries()[8])
        val restarted = newCareer()
        val freshFlow = ManagerFlow(CareerOpening(restarted, squads, clubs), directory)
        val load = freshFlow.mainMenu().enterManager().openLoadArchive().select(8).requestLoad().confirm()
            as ManagerFlow.LoadAcknowledgement
        val restored = load.acknowledge().turn
        assertEquals(next.progress.playedScores, restored.progress.playedScores)
        assertEquals(next.turn.seed, restored.turn.seed)
        assertEquals(next.participants, restored.participants)
        assertEquals(market.accounts, restored.state.market?.accounts)
        assertEquals(market.slots, restored.state.market?.slots)
        assertEquals(next.state.news.records, restored.state.news.records)
        assertEquals(next.squads.worldXi, restored.squads.worldXi)
        assertEquals(next.squads.roster(1), restored.squads.roster(1))

        val second = freshFlow.continueAfter(restarted.play(restored) as CareerPlay.Report) as ManagerFlow.Hub
        assertEquals(LeagueFixture(1, 7, 12), second.turn.fixture)
        assertEquals(5_772_692_307.692307, requireNotNull(second.turn.finance).cash, 0.000002)
        assertNull(second.turn.weeklyCash)
    }

    @Test
    fun `Vendere lists a single player at his valuation, replaces the listing and persists price edits`() {
        val evidence = loadEvidence()
        val opening = CareerOpening.original(evidence.season, "sale-reference",
            evidence.squads("opening-away"), evidence.openingClubs(), evidence.listings("opening-away"))
        val career = opening.career
        val archive = CareerArchive(folder.newFolder().toPath(), career)
        val hub = opening.setup().enterName("REF").selectClub(1).continueCareer(1234u) as CareerTurn.Hub
        val listed = career.toggleSaleListing(hub, 0)
        assertEquals(MarketListing(1, 0, 2_588_000_000, 1), listed.saleListing)
        assertEquals(hub.purchaseListings, listed.purchaseListings)
        val priced = career.adjustAskingPrice(listed, Adjustment.INCREASE)
        assertEquals(2_642_000_000, priced.saleListing?.askingPrice)
        archive.save(0, priced)
        val restored = (archive.load(0) as CareerArchiveLoad.Loaded).hub
        assertEquals(priced.saleListing, restored.saleListing)
        val replaced = career.toggleSaleListing(restored, 12)
        assertEquals(MarketListing(1, 12, 2_941_000_000, 1), replaced.saleListing)
        assertEquals(null, career.toggleSaleListing(replaced, 12).saleListing)
    }

    @Test
    fun `a bid below the asking price persists until the seller accepts or refuses it`() {
        val evidence = loadEvidence()
        val squads = evidence.squads("opening-away")
        val clubs = evidence.openingClubs()
        val career = CareerOpening.original(evidence.season, "bid-reference", squads, clubs).career
        val seller = 15
        val buyer = 3
        val price = requireNotNull(squads.roster(seller)[0].transferValue)
        val market = PlayerMarket(clubs.mapValues { it.value.finance }, setOf(seller, buyer),
            listings = listOf(MarketListing(seller, 0, price, 1)))
        val participants = listOf(seller, buyer).map { club ->
            CareerParticipant(CareerManager("Manager $club", club), clubs.getValue(club).tactic)
        }
        val away = career.start(participants, 100u, squads, market) as CareerTurn.Hub
        val offer = price - 54_000_000L
        val offered = career.purchase(away, seller, offer) as CareerTransfer.Offered
        assertEquals(away.squads.roster(seller), offered.hub.squads.roster(seller))
        assertEquals(away.finance, offered.hub.finance)
        assertEquals(MarketNewsAction.BID_PLACED, offered.hub.news(NewsCategory.MARKET).single().marketAction)

        val archive = CareerArchive(folder.newFolder().toPath(), career)
        archive.save(0, offered.hub)
        val restored = (archive.load(0) as CareerArchiveLoad.Loaded).hub
        val home = (career.play(restored) as CareerPlay.Handoff).hub
        assertEquals(MarketOffer(buyer, offer), home.saleListing?.bestOffer)
        val declined = (career.resolveSale(home, accepted = false) as CareerTransfer.Declined).hub
        assertEquals(home.saleListing?.copy(bestOffer = null), declined.saleListing)
        assertEquals(home.finance, declined.finance)
        assertEquals(home.squads.roster(seller), declined.squads.roster(seller))

        val sold = (career.resolveSale(home, accepted = true) as CareerTransfer.Accepted).hub
        assertEquals(null, sold.saleListing)
        assertEquals(requireNotNull(home.finance).cash + offer, requireNotNull(sold.finance).cash, 0.001)
        assertEquals(requireNotNull(away.finance).cash - offer, sold.state.market!!.accounts.getValue(buyer).cash, 0.001)
        assertEquals(away.squads.roster(seller).size - 1, sold.squads.roster(seller).size)
        assertEquals(away.squads.roster(buyer).size + 1, sold.squads.roster(buyer).size)
        assertEquals(listOf(MarketNewsAction.BID_PLACED, MarketNewsAction.BID_ACCEPTED),
            sold.news(NewsCategory.MARKET).map(CareerNews::marketAction))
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
        assertEquals(bari.clubId, opponents.marker?.clubId)
        assertEquals(1, opponents.marker?.player?.position)
        assertEquals(OpponentPitchCell(14, 4), opponents.marker?.pitchDefence)
        assertEquals(OpponentPitchCell(14, 4), opponents.marker?.pitchAttack)
        assertEquals(bari.clubId, homeSelection.marker?.clubId)
        assertEquals(OpponentPitchCell(12, 3), homeSelection.marker?.pitchDefence)
        assertEquals(OpponentPitchCell(8, 3), homeSelection.marker?.pitchAttack)
        assertEquals(awaySelection.away.starters[1], awaySelection.marker?.player)
        assertEquals(OpponentPitchCell(2, 7), awaySelection.marker?.pitchDefence)
        assertEquals(OpponentPitchCell(9, 7), awaySelection.marker?.pitchAttack)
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
        assertEquals(expectedHome.cash + 850_000_000, cash.current.cash, 0.001)
        assertEquals(expectedHome.venue, cash.current.venue)
        val awayCash = report.state.statements.getValue(lazio.clubId)
        assertEquals(expectedAway.drawBonus, awayCash.resultBonus, 0.001)
        val next = career.continueAfter(report) as CareerTurn.Hub
        assertEquals(bari, next.manager)
        assertEquals(LeagueFixture(2, 1, 15), next.fixture)
        assertEquals(originalScores, next.progress.playedScores)
        assertEquals(true, next.standingsAvailable)
        assertEquals(expectedHome.cash, requireNotNull(next.finance).cash, 0.001)
        assertEquals(evidence.account(finished, lazio.clubId).cash, next.state.market!!.accounts.getValue(lazio.clubId).cash, 0.001)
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
            PlayerMarket(initialAccounts, clubs, listings = evidence.listings("first-manager"))),
            20u, evidence.scores("first-manager"))
        assertEquals(juve.manager, start.manager)
        assertEquals(LeagueFixture(1, 16, 1), start.fixture)
        val firstReport = career.play(start) as CareerPlay.Report
        assertEquals(listOf(start.fixture), calls)
        val interTurn = career.continueAfter(firstReport) as CareerTurn.Hub
        assertEquals(evidence.scores("second-manager"), interTurn.progress.playedScores)
        assertEquals(LeagueFixture(1, 7, 12), interTurn.fixture)
        assertEquals(inter.manager, interTurn.manager)
        assertEquals(inter.tactic, interTurn.tactic)
        assertEquals(evidence.account("second-manager", 1), interTurn.state.market!!.accounts.getValue(1))
        assertEquals(evidence.account("second-manager", 12), interTurn.finance)
        assertThrows(IllegalArgumentException::class.java) {
            career.adjustVenuePrice(interTurn, PriceControl.TICKETS, Adjustment.INCREASE)
        }

        val expectedCredit = evidence.account("credit", 12)
        val credit = career.changeRepaymentTerm(career.borrowCredit(interTurn,
            (expectedCredit.credit - requireNotNull(interTurn.finance).credit).toLong()), expectedCredit.repaymentWeeks)
        assertEquals(expectedCredit, credit.finance)

        val price = evidence.account("purchase", 12).purchased
        assertEquals(evidence.listings("credit"), credit.purchaseListings)
        assertEquals(TransferIssue.NOT_LISTED, (career.purchase(credit, 0, price) as CareerTransfer.Rejected).issue)
        val accepted = career.purchase(credit, 3, price) as CareerTransfer.Accepted
        val purchased = accepted.hub
        assertEquals(evidence.listings("purchase"), purchased.purchaseListings)
        assertEquals(setOf(1, 2, 3, 4), purchased.state.market!!.slots.keys)
        assertEquals(evidence.account("purchase", 12), purchased.finance)
        assertEquals(evidence.account("purchase", 3), purchased.state.market?.accounts?.get(3))
        val expectedSquads = evidence.squads("purchase")
        for (club in listOf(3, 12)) {
            assertEquals(expectedSquads.roster(club).map(SeasonPlayer::numericIdentity),
                purchased.squads.roster(club).map(SeasonPlayer::numericIdentity))
        }
        val buyerNews = purchased.news(NewsCategory.MARKET).single()
        assertEquals(CareerNews(NewsCategory.MARKET, 1, 12, "Player 3-6", 3, price,
            marketAction = MarketNewsAction.PURCHASED), buyerNews)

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
        assertEquals(purchased.purchaseListings, loaded.purchaseListings)
        assertEquals(purchased.state.market?.slots, loaded.state.market?.slots)
        val refused = career.purchase(loaded, 3, price) as CareerTransfer.Rejected
        assertEquals(TransferIssue.ALREADY_NEGOTIATED, refused.issue)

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
        assertEquals(buyerNews, reopened.news(NewsCategory.MARKET).first())
        assertEquals(next.news(NewsCategory.MARKET), reopened.news(NewsCategory.MARKET))
    }

    @Test
    fun `original weekly market expires offers by slot and reports availability news before new listings`() {
        val evidence = loadEvidence()
        val (squads, market) = postPurchase(evidence)

        fun runWeek(day: Int, seed: UInt): Pair<WeeklyMarket, UInt> {
            val random = GameRandom(seed)
            val (available, news) = WeeklyAvailability.apply(day, squads, NewsFeed(), random)
            val week = WeeklyMarket(day, random, market, available, news)
            week.run()
            return week to random.seed
        }

        val (first, firstSeed) = runWeek(1, 1234u)
        assertEquals(546679868u, firstSeed)
        assertEquals(market.slots + mapOf(
            0 to MarketListing(3, 9, 14_117_000_000, 1),
            5 to MarketListing(4, 4, 705_000_000, 1),
            6 to MarketListing(14, 9, 1_058_000_000, 1),
        ), first.market.slots)
        assertEquals(PlayerAbsence(AbsenceCause.INJURY, 0, 2), first.squads.roster(0)[14].absence)
        assertEquals(listOf(
            CareerNews(NewsCategory.INJURIES, 1, 0, "Player 0-14", absence = AbsenceCause.INJURY, duration = 2,
                injuryContext = InjuryContext.TRAINING),
            CareerNews(NewsCategory.MARKET, 1, 3, "Player 3-9", amount = 14_117_000_000, marketAction = MarketNewsAction.LISTED),
        ), first.news.records)

        val (later, laterSeed) = runWeek(5, 2u)
        assertEquals(1756737338u, laterSeed)
        assertEquals(mapOf(
            0 to MarketListing(6, 15, 588_000_000, 5),
            1 to MarketListing(8, 1, 411_000_000, 5),
            2 to MarketListing(9, 15, 882_000_000, 5),
            19 to MarketListing(WORLD_XI_CLUB, 24, 8_235_000_000, 5),
        ), later.market.slots)
    }

    @Test
    fun `original weekly bids debit human buyers and pay human sellers in processing order`() {
        val evidence = loadEvidence()
        val (squads, afterPurchase) = postPurchase(evidence)
        val accounts = afterPurchase.accounts
        val market = PlayerMarket(accounts, setOf(1, 12), emptyMap(), mapOf(
            0 to MarketListing(1, 2, 550_000_000, 3),
            2 to MarketListing(12, 1, 3_900_000_000, 4),
            4 to MarketListing(3, 2, 2_000_000_000, 4, MarketOffer(12, 1_800_000_000)),
            7 to MarketListing(WORLD_XI_CLUB, 3, 2_000_000_000, 4, MarketOffer(1, 700_000_000)),
            8 to MarketListing(WORLD_XI_CLUB, 5, 2_000_000_000, 1),
        ))
        val random = GameRandom(4u)
        val week = WeeklyMarket(5, random, market, squads, NewsFeed())
        week.resolveComputerSales()
        week.makeComputerOffers()
        week.refreshWorldXi()

        assertEquals(3647662738u, random.seed)
        assertEquals(mapOf(2 to market.slots.getValue(2), 7 to market.slots.getValue(7).copy(bestOffer = null)),
            week.market.slots)
        assertEquals(listOf(
            CareerNews(NewsCategory.MARKET, 5, 3, "Player 3-2", 12, 1_800_000_000, marketAction = MarketNewsAction.BID_ACCEPTED),
            CareerNews(NewsCategory.MARKET, 5, WORLD_XI_CLUB, squads.worldXi[3].name, 1, 700_000_000,
                marketAction = MarketNewsAction.BID_REJECTED),
            CareerNews(NewsCategory.MARKET, 5, 16, "Player 1-2", 1, 440_000_000, marketAction = MarketNewsAction.BID_PLACED),
            CareerNews(NewsCategory.MARKET, 5, 14, "Player 1-2", 1, 550_000_000, marketAction = MarketNewsAction.PURCHASED),
        ), week.news.records)
        assertEquals(12_626_000_000.0, week.market.accounts.getValue(12).cash, 0.001)
        assertEquals(25_752_538_155.361614, week.market.accounts.getValue(1).cash, 0.001)
        assertEquals(accounts.getValue(14), week.market.accounts.getValue(14))
        assertEquals("Player 3-2", week.squads.roster(12).last().name)
        assertEquals("Player 1-2", week.squads.roster(14).last().name)
    }

    @Test
    fun `World XI purchase addresses the selected listing and keeps other listings in their slots`() {
        val opening = CareerOpeningLoader.load(File(System.getProperty("pcCalcio.openingData")).readText())
        val source = opening.setup().enterName("REF").selectClub(3).continueCareer(2u) as CareerTurn.Hub
        val first = MarketListing(WORLD_XI_CLUB, 2, 100_000_000, 1)
        val selected = MarketListing(WORLD_XI_CLUB, 4, 100_000_000, 1)
        val last = MarketListing(WORLD_XI_CLUB, 6, 100_000_000, 1)
        val market = PlayerMarket(source.state.market!!.accounts, setOf(3), emptyMap(), mapOf(1 to first, 3 to selected, 5 to last))
        val hub = opening.career.restore(source.state.copy(market = market), source.turn.seed, source.progress.playedScores)
        val accepted = opening.career.purchase(hub, selected, selected.askingPrice) as CareerTransfer.Accepted
        assertEquals(hub.squads.worldXi[4], accepted.record.player)
        assertEquals(mapOf(1 to first, 5 to last.copy(playerId = 5)), accepted.hub.state.market?.slots)
        assertEquals(hub.squads.worldXi[6].name, accepted.hub.squads.worldXi[5].name)
    }

    @Test
    fun `TV award arrives before the lineup notice and archive reload does not award it twice`() {
        val evidence = loadEvidence()
        val (squads, market) = postPurchase(evidence)
        val injury = Injury(12, 3, 0, 4)
        val rules = object : MatchRules {
            override val version = "recorded-television"
            override fun simulate(match: MatchInput, seed: UInt) = MatchOutcome(
                Score(0, 0), emptyList(), emptyList(), listOf(injury).filter { it.roundIndex == match.roundIndex },
                if (match.roundIndex == 0) 1u else seed,
            )
        }
        val career = ManagerCareer(evidence.season, "tv-reference", ComputerFormation { _, _, _ -> emptyMap() }, rules)
        val opening = CareerOpening(career, squads, evidence.openingClubs())
        val participants = listOf(1, 12).map { club ->
            CareerParticipant(CareerManager("Manager $club", club), tactic("Tactic $club"))
        }
        val before = career.restore(CareerState(participants, squads, market), 2u, evidence.scores("purchase"))
        val report = career.play(before) as CareerPlay.Report
        val directory = folder.newFolder().toPath()
        val flow = ManagerFlow(opening, directory)
        val notice = flow.continueAfter(report) as ManagerFlow.TelevisionNotice
        val lineup = notice.acknowledge() as ManagerFlow.DefectionsNotice
        assertEquals(LeagueFixture(2, 12, 6), notice.turn.fixture)
        assertEquals(116626349u, notice.turn.turn.seed)
        assertEquals(850_000_000L, notice.amount)
        assertEquals(2, notice.turn.finance?.lastTelevisedMatchday)
        assertEquals(1, notice.turn.finance?.televisionAwards)
        assertEquals(850_000_000L, notice.turn.televisionRights)
        assertEquals(listOf(3), lineup.players)

        val archive = CareerArchive(directory, career)
        archive.save(0, lineup.acknowledge().turn)
        val loaded = (archive.load(0) as CareerArchiveLoad.Loaded).hub
        assertFalse(loaded.televisionNotice)
        assertEquals(notice.turn.finance, loaded.finance)
        assertEquals(notice.turn.weeklyCash, loaded.weeklyCash)
        assertEquals(notice.turn.turn.seed, loaded.turn.seed)
        val played = career.confirmDefections(career.play(loaded) as CareerPlay.ConfirmDefections) as CareerPlay.Report
        val cash = played.state.statements.getValue(12)
        assertEquals(850_000_000L, cash.televisionRevenue)
        assertEquals(cash.previous.cash + cash.ticketRevenue + cash.advertisingRevenue + cash.televisionRevenue -
            cash.operatingExpense - cash.resultBonus - cash.interest - cash.installment, cash.current.cash, 0.001)
    }

    @Test
    fun `news keeps insertion order at capacity and admits new items after matchday pruning`() {
        val old = CareerNews(NewsCategory.MARKET, 1, 0, "Opening")
        val recent = old.copy(matchday = 3, playerName = "Recent")
        val fresh = recent.copy(matchday = 4, playerName = "New")
        val feed = NewsFeed(List(78) { old } + recent)
        assertEquals(feed.records, feed.append(listOf(fresh)).records)
        assertEquals(listOf(recent, fresh), feed.afterMatchday(3).append(listOf(fresh)).records)
    }

    private fun postPurchase(evidence: Evidence): Pair<SeasonSquads, PlayerMarket> {
        val before = evidence.squads("purchase")
        val opening = CareerOpeningLoader.load(File(System.getProperty("pcCalcio.openingData")).readText())
        val world = (opening.setup().enterName("REF").selectClub(1).continueCareer(2u) as CareerTurn.Hub).squads.worldXi
        val squads = SeasonSquads(before.clubIds.associateWith(before::roster) + (WORLD_XI_CLUB to world))
        val accounts = squads.clubIds.associateWith { evidence.account("purchase", it) }
        val market = PlayerMarket(accounts, setOf(1, 12), emptyMap(),
            evidence.listings("purchase").mapIndexed { index, listing -> index + 1 to listing }.toMap())
        return squads to market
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

        fun listings(label: String) = rows.filter { it[0] == "listing" && it[1] == label }
            .map { row ->
                val offer = row[6].toInt().takeUnless { it == 255 }?.let { MarketOffer(it, row[7].toLong()) }
                MarketListing(row[2].toInt(), row[3].toInt(), row[4].toLong(), row[5].toInt(), offer)
            }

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
                    val (id, origin, base, position, keeper) = row.subList(3, 8).map(String::toInt)
                    val status = row[12].toInt()
                    val absence = if (status == 0) null else
                        PlayerAbsence(AbsenceCause.entries[status - 1], row[13].toInt(), row[14].toInt())
                    SeasonPlayer(id, position, row[9].toInt(), absence, row[15].toInt(),
                        goalkeeper = keeper == 1, foreign = row[8] == "1", name = "Player $club-$id",
                        originClubId = origin, basePosition = base,
                        coaching = PlayerCoaching(PlayerRole.entries[row[10].toInt()], row[11].toInt()),
                        skills = PlayerSkills(row[16].toInt(), row[17].toInt(), row[18].toInt(), row[19].toInt()),
                        transferValue = row[20].toLong())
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
