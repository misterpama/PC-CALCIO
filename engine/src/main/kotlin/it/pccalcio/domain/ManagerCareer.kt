package it.pccalcio.domain

data class CareerManager(val name: String, val clubId: Int) {
    init {
        require(name.isNotBlank()) { "A manager name is required" }
    }
}

data class CareerParticipant(val manager: CareerManager, val tactic: Tactic, val training: TrainingFocus = TrainingFocus())

fun interface ComputerFormation {
    fun positions(squads: SeasonSquads, fixture: LeagueFixture, clubId: Int): Map<Int, Int>

    fun tactic(clubId: Int): TacticMatrix? = null
}

internal data class CareerState(
    val participants: List<CareerParticipant>,
    val squads: SeasonSquads,
    val market: PlayerMarket?,
    val news: NewsFeed = NewsFeed(),
    val statements: Map<Int, WeeklyCash> = emptyMap(),
) {
    val managedClubs: Set<Int> get() = participants.map { it.manager.clubId }.toSet()
}

internal sealed interface HubMatch {
    val fixture: LeagueFixture
    val progress: SeasonProgress
    val seed: UInt

    class Regular(val scheduled: RegularSeasonTurn.Managed) : HubMatch {
        override val fixture get() = scheduled.fixture
        override val progress get() = scheduled.progress
        override val seed get() = scheduled.seed
    }

    class Playoff(val pairing: SeasonFinale.Playoff) : HubMatch {
        override val fixture get() = pairing.fixture
        override val progress get() = pairing.progress
        override val seed get() = pairing.seed
    }
}

sealed interface CareerTurn {
    class Hub internal constructor(
        private val participant: CareerParticipant,
        internal val state: CareerState,
        internal val turn: HubMatch,
        internal val owner: ManagerCareer,
        val financeDecisions: MatchFinanceDecisions = MatchFinanceDecisions(),
        val televisionNotice: Boolean = false,
    ) : CareerTurn {
        val manager: CareerManager get() = participant.manager
        val tactic: Tactic get() = participant.tactic
        val training: TrainingFocus get() = participant.training
        val participants: List<CareerParticipant> get() = state.participants
        val squads: SeasonSquads get() = state.squads
        val fixture: LeagueFixture get() = turn.fixture
        val progress: SeasonProgress get() = turn.progress
        val finance: ClubFinance? get() = state.market?.accounts?.get(manager.clubId)
        val weeklyCash: WeeklyCash? get() = state.statements[manager.clubId]?.takeUnless(WeeklyCash::previousSeason)
        val televisionRights: Long
            get() = if (finance?.lastTelevisedMatchday == fixture.matchday) TelevisionRights.REVENUE else 0
        val purchaseListings: List<MarketListing>
            get() = state.market?.listings.orEmpty().filterNot { it.sellingClub == manager.clubId }
        val saleListing: MarketListing? get() = state.market?.listing(manager.clubId)
        val standingsAvailable: Boolean get() = progress.completedMatchdays > 0
        val isPlayoff: Boolean get() = turn is HubMatch.Playoff
        val canPassToOpponent: Boolean
            get() = fixture.awayId == manager.clubId && fixture.homeId in state.managedClubs
        fun standings(): CareerStandings {
            val openingRanks = buildMap {
                state.market?.accounts?.forEach { (club, account) ->
                    account.openingRankIndex?.let { put(club, it) }
                }
            }
            return CareerStandings(progress, manager.clubId, openingRanks)
        }

        fun results(): CareerResults = CareerResults(progress, manager.clubId, fixture.matchday.coerceAtMost(progress.season.matchdays))
        fun news(category: NewsCategory): List<CareerNews> = state.news.view(category)
    }

    class Finished internal constructor(
        internal val state: CareerState,
        private val turn: RegularSeasonTurn.Complete,
        internal val owner: ManagerCareer,
    ) : CareerTurn {
        val squads: SeasonSquads get() = state.squads
        val progress: SeasonProgress get() = turn.progress
        fun finale(): SeasonFinale = turn.finale()
    }
}

sealed interface CareerPlay {
    class Invalid internal constructor(val issue: FormationIssue) : CareerPlay
    class Handoff internal constructor(val hub: CareerTurn.Hub) : CareerPlay
    class ConfirmDefections internal constructor(
        val playerIds: List<Int>,
        internal val hub: CareerTurn.Hub,
        internal val gate: MatchGate?,
    ) : CareerPlay
    class Report internal constructor(
        internal val report: ManagedMatchReport,
        internal val state: CareerState,
        val lineups: MatchInput,
        val gate: MatchGate?,
        internal val owner: ManagerCareer,
    ) : CareerPlay {
        val fixture: LeagueFixture get() = report.match.fixture
        val outcome: MatchOutcome get() = report.match.outcome
    }

    class PlayoffResult internal constructor(
        val champion: SeasonFinale.Champion,
        internal val state: CareerState,
        internal val owner: ManagerCareer,
    ) : CareerPlay {
        val report: PlayoffReport get() = checkNotNull(champion.playoff)
    }
}

internal sealed interface FinaleArrival {
    class Managed(val hub: CareerTurn.Hub) : FinaleArrival
    class Ended(val champion: SeasonFinale.Champion, val state: CareerState) : FinaleArrival
}

sealed interface CareerSwap {
    class Accepted internal constructor(val hub: CareerTurn.Hub) : CareerSwap
    class Rejected internal constructor(val issue: FormationIssue) : CareerSwap
}

sealed interface CareerTransfer {
    class Accepted internal constructor(val hub: CareerTurn.Hub, val record: TransferRecord) : CareerTransfer
    class Rejected internal constructor(val issue: TransferIssue) : CareerTransfer
    class Offered internal constructor(val hub: CareerTurn.Hub, val proposal: TransferRecord) : CareerTransfer
    class Declined internal constructor(val hub: CareerTurn.Hub) : CareerTransfer
}

class ManagerCareer(
    internal val season: RegularSeason,
    internal val leagueVersion: String,
    private val computerFormation: ComputerFormation,
    private val matchRules: MatchRules = OriginalMatchRules,
) {
    internal val matchRulesVersion: String get() = matchRules.version

    init {
        require(leagueVersion.isNotBlank() && matchRulesVersion.isNotBlank())
    }

    fun start(manager: CareerManager, seed: UInt, squads: SeasonSquads, tactic: Tactic): CareerTurn.Hub =
        start(listOf(CareerParticipant(manager, tactic)), seed, squads) as CareerTurn.Hub

    fun start(
        participants: List<CareerParticipant>,
        seed: UInt,
        squads: SeasonSquads,
        market: PlayerMarket? = null,
    ): CareerTurn = start(CareerState(participants.toList(), squads, market), seed)

    internal fun start(state: CareerState, seed: UInt): CareerTurn {
        validate(state)
        return advance(state, turns(state).resume(season.progress(), seed))
    }

    internal fun restore(
        manager: CareerManager,
        seed: UInt,
        scores: List<Score>,
        squads: SeasonSquads,
        tactic: Tactic,
    ): CareerTurn.Hub = restore(CareerState(listOf(CareerParticipant(manager, tactic)), squads, null), seed, scores)

    internal fun restore(state: CareerState, seed: UInt, scores: List<Score>): CareerTurn.Hub {
        validate(state)
        val progress = season.progress(scores)
        require(progress.completedMatchdays == 0 || state.statements.values.none(WeeklyCash::previousSeason))
        return when (val turn = turns(state).resume(progress, seed)) {
            is RegularSeasonTurn.Managed -> managedTurn(state, turn, evaluateTelevision = false)
            is RegularSeasonTurn.Complete -> {
                require(season.matchdays == 34)
                val pairing = requireNotNull(turn.finale() as? SeasonFinale.Playoff)
                requireNotNull(playoffHub(state, pairing))
            }
            is RegularSeasonTurn.Computer -> throw IllegalArgumentException("A career archive must resume at a managed fixture")
        }
    }

    fun openTactics(hub: CareerTurn.Hub): CareerTactics {
        require(hub.owner === this)
        return CareerTactics(hub, TacticEditor(hub.tactic, hub.training))
    }

    fun inspectOpponents(hub: CareerTurn.Hub): OpponentInspection {
        require(hub.owner === this)
        fun side(club: Int): OpponentSide {
            val participant = hub.participants.singleOrNull { it.manager.clubId == club }
            val matrix = participant?.tactic?.matrix ?: requireNotNull(computerFormation.tactic(club))
            val starters = hub.squads.roster(club).filter { it.position in 1..11 }.sortedBy(SeasonPlayer::position)
            return OpponentSide(club, participant?.manager, starters, matrix)
        }
        return OpponentInspection(side(hub.fixture.homeId), side(hub.fixture.awayId))
    }

    fun leaveTactics(session: CareerTactics): CareerTurn.Hub =
        updateTactics(session.hub, session.editor.current, session.editor.training)

    fun chooseTactic(hub: CareerTurn.Hub, tactic: Tactic): CareerTurn.Hub = updateTactics(hub, tactic, hub.training)

    private fun updateTactics(hub: CareerTurn.Hub, tactic: Tactic, training: TrainingFocus): CareerTurn.Hub {
        require(hub.owner === this)
        val participants = hub.participants.map {
            if (it.manager == hub.manager) it.copy(tactic = tactic, training = training) else it
        }
        return rebuild(hub, hub.state.copy(participants = participants))
    }

    fun swapPositions(hub: CareerTurn.Hub, firstId: Int, secondId: Int): CareerSwap {
        require(hub.owner === this)
        return when (val swap = hub.squads.swapPositions(hub.manager.clubId, firstId, secondId)) {
            is FormationSwap.Accepted -> CareerSwap.Accepted(rebuild(hub, hub.state.copy(squads = swap.squads)))
            is FormationSwap.Rejected -> CareerSwap.Rejected(swap.issue)
        }
    }

    fun borrowCredit(hub: CareerTurn.Hub, amount: Long): CareerTurn.Hub = changeAccount(hub) { it.borrow(amount) }

    fun repayCredit(hub: CareerTurn.Hub, amount: Long): CareerTurn.Hub = changeAccount(hub) { it.repay(amount) }

    fun changeRepaymentTerm(hub: CareerTurn.Hub, weeks: Int): CareerTurn.Hub =
        changeAccount(hub) { it.changeTerm(hub.fixture.matchday, weeks) }

    fun adjustVenuePrice(hub: CareerTurn.Hub, control: PriceControl, direction: Adjustment): CareerTurn.Hub {
        require(hub.owner === this && !hub.isPlayoff && hub.fixture.homeId == hub.manager.clubId)
        val finance = requireNotNull(hub.finance)
        return rebuild(hub, hub.state, hub.financeDecisions.adjustPrice(control, direction, finance.venue))
    }

    fun adjustMatchBonus(hub: CareerTurn.Hub, bonus: ResultBonus, direction: Adjustment): CareerTurn.Hub {
        require(hub.owner === this && !hub.isPlayoff)
        val finance = requireNotNull(hub.finance)
        return rebuild(hub, hub.state, hub.financeDecisions.adjustBonus(bonus, direction, finance.operatingBase))
    }

    fun toggleSaleListing(hub: CareerTurn.Hub, playerId: Int): CareerTurn.Hub {
        val updated = market(hub).toggleListing(hub.squads, hub.fixture.matchday, hub.manager.clubId, playerId)
        return rebuild(hub, hub.state.copy(market = updated))
    }

    fun adjustAskingPrice(hub: CareerTurn.Hub, direction: Adjustment): CareerTurn.Hub {
        val updated = market(hub).adjustAskingPrice(hub.squads, hub.manager.clubId, direction)
        return rebuild(hub, hub.state.copy(market = updated))
    }

    fun purchase(hub: CareerTurn.Hub, sellingClub: Int, offer: Long): CareerTransfer {
        val market = market(hub)
        return transfer(hub, market.purchase(hub.squads, hub.fixture.matchday, hub.manager.clubId, sellingClub, offer))
    }

    fun purchase(hub: CareerTurn.Hub, listing: MarketListing, offer: Long): CareerTransfer {
        val market = market(hub)
        return transfer(hub, market.purchase(hub.squads, hub.fixture.matchday, hub.manager.clubId,
            listing.sellingClub, offer, listing.playerId))
    }

    fun resolveSale(hub: CareerTurn.Hub, accepted: Boolean): CareerTransfer {
        val market = market(hub)
        return transfer(hub, market.resolveSale(hub.squads, hub.fixture.matchday, hub.manager.clubId, accepted),
            MarketNewsAction.BID_ACCEPTED)
    }

    fun play(hub: CareerTurn.Hub, venue: VenuePrices? = null, openingRankIndex: Int? = null): CareerPlay {
        require(hub.owner === this)
        fun gateIfNeeded() =
            if (hub.canPassToOpponent || hub.isPlayoff) null else gate(hub, venue, openingRankIndex)
        return when (val check = hub.squads.formation(hub.manager.clubId)) {
            FormationReadiness.Ready -> playChecked(hub, gateIfNeeded())
            is FormationReadiness.Invalid -> CareerPlay.Invalid(check.issue)
            is FormationReadiness.Defections -> {
                if (hub.squads.roster(hub.manager.clubId).any { it.position == 1 && it.absence != null }) {
                    CareerPlay.Invalid(FormationIssue.GOALKEEPER_UNAVAILABLE)
                } else CareerPlay.ConfirmDefections(check.players, hub, gateIfNeeded())
            }
        }
    }

    fun confirmDefections(warning: CareerPlay.ConfirmDefections): CareerPlay = playChecked(warning.hub, warning.gate)

    fun continueAfter(report: CareerPlay.Report): CareerTurn {
        require(report.owner === this)
        val turns = turns(report.state)
        val (state, nextSeed) = finishMatchday(report.state, report.report.match)
        return advance(state, turns.resume(report.report.match.progress, nextSeed))
    }

    internal fun beginFinale(finished: CareerTurn.Finished): FinaleArrival {
        require(finished.owner === this)
        return when (val finale = finished.finale()) {
            is SeasonFinale.Champion -> FinaleArrival.Ended(finale, finished.state)
            is SeasonFinale.Playoff -> {
                val hub = playoffHub(finished.state, finale)
                if (hub != null) FinaleArrival.Managed(hub)
                else FinaleArrival.Ended(finale.play(prepare(finished.state, finale.fixture), matchRules), finished.state)
            }
        }
    }

    internal fun startNextSeason(finished: CareerState, champion: SeasonFinale.Champion): CareerTurn {
        require(champion.regularSeason.season === season)
        val next = champion.startNextSeason(champion.playoff?.squads ?: finished.squads)
        val opening = finished.market?.let { OpeningMarket.generate(next.squads, finished.managedClubs, next.seed) }
        val state = finished.copy(
            squads = next.squads,
            market = opening?.let { checkNotNull(finished.market).nextSeason(champion.finalStandings(), it) },
            news = opening?.news(next.squads) ?: NewsFeed(),
            statements = finished.statements.mapValues { (_, cash) -> cash.copy(previousSeason = true) },
        )
        return advance(state, turns(state).resume(next.progress, opening?.nextSeed ?: next.seed))
    }

    private fun playoffHub(state: CareerState, pairing: SeasonFinale.Playoff): CareerTurn.Hub? {
        val fixture = pairing.fixture
        val participant = listOf(fixture.awayId, fixture.homeId).firstNotNullOfOrNull { club ->
            state.participants.singleOrNull { it.manager.clubId == club }
        } ?: return null
        val prepared = reconcileCash(state, participant.manager.clubId).copy(squads = prepare(state, fixture))
        return CareerTurn.Hub(participant, prepared, HubMatch.Playoff(pairing), this)
    }

    private fun playChecked(hub: CareerTurn.Hub, gate: MatchGate?): CareerPlay {
        require(hub.owner === this)
        val fixture = hub.fixture
        if (hub.canPassToOpponent) {
            val home = hub.participants.single { it.manager.clubId == fixture.homeId }
            val market = hub.state.market?.let {
                if (hub.isPlayoff) return@let it
                val away = it.accounts.getValue(fixture.awayId).applyDecisions(hub.financeDecisions, isHome = false)
                it.withAccounts(mapOf(fixture.awayId to away))
            }
            var state = reconcileCash(hub.state.copy(market = market), fixture.homeId)
            val televised = !hub.isPlayoff && market?.accounts?.get(fixture.awayId)?.lastTelevisedMatchday == fixture.matchday
            if (televised) state = awardTelevision(state, fixture.homeId, fixture.matchday)
            return CareerPlay.Handoff(CareerTurn.Hub(home, state, hub.turn, this, televisionNotice = televised))
        }
        return when (val turn = hub.turn) {
            is HubMatch.Regular -> playRegular(hub, turn.scheduled, gate)
            is HubMatch.Playoff -> CareerPlay.PlayoffResult(turn.pairing.play(hub.squads, matchRules), hub.state, this)
        }
    }

    internal fun playRegular(hub: CareerTurn.Hub, scheduled: RegularSeasonTurn.Managed, gate: MatchGate?): CareerPlay.Report {
        val fixture = scheduled.fixture
        val prepared = hub.squads
        val lineups = prepared.matchInput(fixture)
        val report = turns(hub.state).play(scheduled, lineups)
        var state = applyMatch(hub.state, prepared, report.match)
        hub.state.market?.let { market ->
            val statements = listOf(fixture.homeId, fixture.awayId).filter { it in hub.state.managedClubs }.associateWith { club ->
                val account = market.accounts.getValue(club)
                val terms = if (club == hub.manager.clubId)
                    account.applyDecisions(hub.financeDecisions, isHome = fixture.homeId == club) else account
                terms.settle(club, fixture, report.match.outcome.score, requireNotNull(gate))
                    .copy(previous = account)
            }
            state = state.copy(market = market.withAccounts(statements.mapValues { it.value.current }),
                statements = state.statements + statements)
        }
        return CareerPlay.Report(report, state, lineups, gate, this)
    }

    private fun gate(hub: CareerTurn.Hub, provided: VenuePrices?, openingRankIndex: Int?): MatchGate? {
        val fixture = hub.fixture
        val home = hub.state.market?.accounts?.get(fixture.homeId)
        val prices = hub.financeDecisions.venue ?: home?.venue ?: provided ?: return null
        val rank = if (fixture.matchday == 1) {
            requireNotNull(home?.openingRankIndex ?: openingRankIndex) { "An opening fixture requires the recorded home rank" }
        } else hub.progress.standings().first { row -> row.clubId == fixture.homeId }.rank - 1
        return MatchGateRules.calculate(fixture, rank, prices)
    }

    private fun advance(initial: CareerState, startingTurn: RegularSeasonTurn): CareerTurn {
        val turns = turns(initial)
        var state = initial
        var turn = startingTurn
        while (turn is RegularSeasonTurn.Computer) {
            val prepared = prepare(state, turn.fixture)
            val step = turns.simulateComputer(turn, prepared.matchInput(turn.fixture))
            val (settled, seed) = finishMatchday(applyMatch(state, prepared, step.match), step.match)
            state = settled
            turn = turns.resume(step.match.progress, seed)
        }
        return when (turn) {
            is RegularSeasonTurn.Managed -> managedTurn(state, turn)
            is RegularSeasonTurn.Complete -> CareerTurn.Finished(state, turn, this)
            is RegularSeasonTurn.Computer -> error("Computer turn was not advanced")
        }
    }

    private fun managedTurn(
        state: CareerState,
        turn: RegularSeasonTurn.Managed,
        evaluateTelevision: Boolean = true,
    ): CareerTurn.Hub {
        val fixture = turn.fixture
        val club = if (fixture.awayId in state.managedClubs) fixture.awayId else fixture.homeId
        val random = GameRandom(turn.seed)
        val home = state.market?.accounts?.get(fixture.homeId)
        val televised = evaluateTelevision && home != null && fixture.homeId in state.managedClubs &&
            TelevisionRights.applies(home, fixture.matchday, random) {
                turn.progress.standings().first { it.clubId == fixture.homeId }.rank - 1
            }
        val reconciled = reconcileCash(state, club)
        val updated = if (televised) awardTelevision(reconciled, club, fixture.matchday) else reconciled
        val prepared = updated.copy(squads = prepare(updated, fixture))
        return CareerTurn.Hub(state.participants.single { it.manager.clubId == club }, prepared,
            HubMatch.Regular(RegularSeasonTurn.Managed(turn.progress, random.seed)), this, televisionNotice = televised)
    }

    private fun awardTelevision(state: CareerState, club: Int, matchday: Int): CareerState {
        val market = checkNotNull(state.market)
        val account = market.accounts.getValue(club)
        return state.copy(market = market.withAccounts(mapOf(club to TelevisionRights.record(account, matchday))))
    }

    private fun reconcileCash(state: CareerState, club: Int): CareerState {
        val statement = state.statements[club] ?: return state
        if (!statement.previousSeason && !statement.reconcileTelevisionOnArrival) return state
        val market = checkNotNull(state.market)
        val account = market.accounts.getValue(club)
        if (statement.previousSeason) return state.copy(
            market = market.withAccounts(mapOf(club to statement.openSeason(account))),
            statements = state.statements - club,
        )
        val reconciled = statement.reconcile(account)
        return state.copy(market = market.withAccounts(mapOf(club to reconciled.current)),
            statements = state.statements + (club to reconciled))
    }

    private fun finishMatchday(state: CareerState, match: PlayedLeagueMatch): Pair<CareerState, UInt> {
        val seed = match.outcome.nextSeed
        val day = match.fixture.matchday
        if (match.progress.completedMatchdays != day) return state to seed
        val market = state.market ?: return state.copy(news = state.news.afterMatchday(day)) to seed
        val random = GameRandom(seed)
        val (squads, news) = WeeklyAvailability.apply(day, state.squads, state.news, random)
        val week = WeeklyMarket(day, random, market, squads, news)
        week.run()
        return state.copy(market = week.market, squads = week.squads, news = week.news.afterMatchday(day)) to random.seed
    }

    private fun applyMatch(state: CareerState, prepared: SeasonSquads, match: PlayedLeagueMatch): CareerState {
        val squads = prepared.afterMatch(match, recoverAtEnd = state.market == null)
        val news = state.news.afterMatch(match, prepared)
        return state.copy(squads = squads, news =
            if (state.market == null && match.progress.completedMatchdays == match.fixture.matchday)
                news.suspensions(match.fixture.matchday, squads) else news)
    }

    private fun prepare(state: CareerState, fixture: LeagueFixture): SeasonSquads {
        val managed = state.managedClubs
        return listOf(fixture.homeId, fixture.awayId).filterNot { it in managed }.fold(state.squads) { squads, clubId ->
            squads.withPositions(clubId, computerFormation.positions(squads, fixture, clubId))
        }
    }

    private fun rebuild(
        hub: CareerTurn.Hub,
        state: CareerState,
        decisions: MatchFinanceDecisions = hub.financeDecisions,
    ): CareerTurn.Hub {
        val participant = state.participants.single { it.manager == hub.manager }
        return CareerTurn.Hub(participant, state, hub.turn, this, decisions, hub.televisionNotice)
    }

    private fun changeAccount(hub: CareerTurn.Hub, change: (ClubFinance) -> ClubFinance): CareerTurn.Hub {
        val market = market(hub)
        val club = hub.manager.clubId
        return rebuild(hub, hub.state.copy(market = market.withAccounts(mapOf(club to change(market.accounts.getValue(club))))))
    }

    private fun market(hub: CareerTurn.Hub): PlayerMarket {
        require(hub.owner === this && !hub.isPlayoff)
        return requireNotNull(hub.state.market) { "Career has no verified finance or market inputs" }
    }

    private fun transfer(
        hub: CareerTurn.Hub,
        result: TransferResult,
        action: MarketNewsAction = MarketNewsAction.PURCHASED,
    ): CareerTransfer = when (result) {
        is TransferResult.Accepted -> CareerTransfer.Accepted(
            rebuild(hub, hub.state.copy(squads = result.squads, market = result.market,
                news = hub.state.news.transfer(result.transfer, action))),
            result.transfer,
        )
        is TransferResult.Rejected -> CareerTransfer.Rejected(result.issue)
        is TransferResult.Offered -> CareerTransfer.Offered(
            rebuild(hub, hub.state.copy(market = result.market,
                news = hub.state.news.transfer(result.proposal, MarketNewsAction.BID_PLACED))),
            result.proposal,
        )
        is TransferResult.Declined -> CareerTransfer.Declined(rebuild(hub, hub.state.copy(market = result.market)))
    }

    private fun validate(state: CareerState) {
        require(state.squads.clubIds == season.clubNames.keys) { "Squads do not match the league" }
        require(state.participants.isNotEmpty() && state.managedClubs.size == state.participants.size)
        require(season.clubNames.keys.containsAll(state.managedClubs))
        require(state.statements.isEmpty() || (state.market != null && state.managedClubs.containsAll(state.statements.keys)))
        state.market?.let { market ->
            require(market.accounts.keys == season.clubNames.keys && market.managedClubs == state.managedClubs)
            require(market.listings.all { listing -> state.squads.roster(listing.sellingClub).any { it.id == listing.playerId } })
        }
    }

    private fun turns(state: CareerState) = RegularSeasonTurns(state.managedClubs, matchRules)
}
