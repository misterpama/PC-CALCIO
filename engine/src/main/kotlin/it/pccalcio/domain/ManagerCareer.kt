package it.pccalcio.domain

data class CareerManager(val name: String, val clubId: Int) {
    init {
        require(name.isNotBlank()) { "A manager name is required" }
    }
}

fun interface ComputerFormation {
    fun positions(squads: SeasonSquads, fixture: LeagueFixture, clubId: Int): Map<Int, Int>
}

sealed interface CareerTurn {
    class Hub internal constructor(
        val manager: CareerManager,
        val tactic: Tactic,
        val squads: SeasonSquads,
        internal val turn: RegularSeasonTurn.Managed,
        internal val owner: ManagerCareer,
    ) : CareerTurn {
        val fixture: LeagueFixture get() = turn.fixture
        val progress: SeasonProgress get() = turn.progress
    }

    class Finished internal constructor(
        val manager: CareerManager,
        val tactic: Tactic,
        val squads: SeasonSquads,
        private val turn: RegularSeasonTurn.Complete,
        internal val owner: ManagerCareer,
    ) : CareerTurn {
        val progress: SeasonProgress get() = turn.progress
        fun finale(): SeasonFinale = turn.finale()
    }
}

sealed interface CareerPlay {
    class Invalid internal constructor(val issue: FormationIssue) : CareerPlay
    class ConfirmDefections internal constructor(
        val playerIds: List<Int>,
        internal val hub: CareerTurn.Hub,
        internal val gate: MatchGate?,
    ) : CareerPlay
    class Report internal constructor(
        internal val manager: CareerManager,
        internal val tactic: Tactic,
        internal val report: ManagedMatchReport,
        internal val squads: SeasonSquads,
        val lineups: MatchInput,
        val gate: MatchGate?,
        internal val owner: ManagerCareer,
    ) : CareerPlay {
        val fixture: LeagueFixture get() = report.match.fixture
        val outcome: MatchOutcome get() = report.match.outcome
    }
}

sealed interface CareerSwap {
    class Accepted internal constructor(val hub: CareerTurn.Hub) : CareerSwap
    class Rejected internal constructor(val issue: FormationIssue) : CareerSwap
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

    fun start(manager: CareerManager, seed: UInt, squads: SeasonSquads, tactic: Tactic): CareerTurn.Hub {
        require(squads.clubIds == season.clubNames.keys) { "Squads do not match the league" }
        val turns = turns(manager)
        val initial = turns.resume(season.progress(), seed)
        return advance(manager, tactic, squads, initial) as CareerTurn.Hub
    }

    internal fun restore(
        manager: CareerManager,
        seed: UInt,
        scores: List<Score>,
        squads: SeasonSquads,
        tactic: Tactic,
    ): CareerTurn.Hub {
        require(squads.clubIds == season.clubNames.keys) { "Squads do not match the league" }
        val turn = turns(manager).resume(season.progress(scores), seed)
        require(turn is RegularSeasonTurn.Managed) { "A career archive must resume at a managed fixture" }
        return CareerTurn.Hub(manager, tactic, squads, turn, this)
    }

    fun chooseTactic(hub: CareerTurn.Hub, tactic: Tactic): CareerTurn.Hub {
        require(hub.owner === this)
        return CareerTurn.Hub(hub.manager, tactic, hub.squads, hub.turn, this)
    }

    fun swapPositions(hub: CareerTurn.Hub, firstId: Int, secondId: Int): CareerSwap {
        require(hub.owner === this)
        return when (val swap = hub.squads.swapPositions(hub.manager.clubId, firstId, secondId)) {
            is FormationSwap.Accepted -> CareerSwap.Accepted(
                CareerTurn.Hub(hub.manager, hub.tactic, swap.squads, hub.turn, this)
            )
            is FormationSwap.Rejected -> CareerSwap.Rejected(swap.issue)
        }
    }

    fun play(hub: CareerTurn.Hub, venue: VenuePrices? = null, openingRankIndex: Int? = null): CareerPlay {
        require(hub.owner === this)
        return when (val check = hub.squads.formation(hub.manager.clubId)) {
            FormationReadiness.Ready -> playChecked(hub, gate(hub, venue, openingRankIndex))
            is FormationReadiness.Invalid -> CareerPlay.Invalid(check.issue)
            is FormationReadiness.Defections ->
                CareerPlay.ConfirmDefections(check.players, hub, gate(hub, venue, openingRankIndex))
        }
    }

    fun confirmDefections(warning: CareerPlay.ConfirmDefections): CareerPlay.Report = playChecked(warning.hub, warning.gate)

    fun continueAfter(report: CareerPlay.Report): CareerTurn {
        require(report.owner === this)
        return advance(report.manager, report.tactic, report.squads, turns(report.manager).continueAfter(report.report))
    }

    fun startNextSeason(finished: CareerTurn.Finished, champion: SeasonFinale.Champion): CareerTurn.Hub {
        require(finished.owner === this && finished.progress === champion.regularSeason)
        val next = champion.startNextSeason(champion.playoff?.squads ?: finished.squads)
        val turn = turns(finished.manager).resume(next.progress, next.seed)
        return advance(finished.manager, finished.tactic, next.squads, turn) as CareerTurn.Hub
    }

    private fun playChecked(hub: CareerTurn.Hub, gate: MatchGate?): CareerPlay.Report {
        require(hub.owner === this)
        val fixture = hub.fixture
        val prepared = prepare(hub.squads, fixture, hub.manager)
        val lineups = prepared.matchInput(fixture)
        val report = turns(hub.manager).play(hub.turn, lineups)
        return CareerPlay.Report(hub.manager, hub.tactic, report, prepared.afterMatch(report.match), lineups, gate, this)
    }

    private fun gate(hub: CareerTurn.Hub, venue: VenuePrices?, openingRankIndex: Int?): MatchGate? = venue?.let {
        val fixture = hub.fixture
        val rank = if (fixture.matchday == 1) {
            requireNotNull(openingRankIndex) { "An opening fixture requires the recorded home rank" }
        } else hub.progress.standings().first { row -> row.clubId == fixture.homeId }.rank - 1
        MatchGateRules.calculate(fixture, rank, it)
    }

    private fun advance(
        manager: CareerManager,
        tactic: Tactic,
        startingSquads: SeasonSquads,
        startingTurn: RegularSeasonTurn,
    ): CareerTurn {
        val turns = turns(manager)
        var squads = startingSquads
        var turn = startingTurn
        while (turn is RegularSeasonTurn.Computer) {
            squads = prepare(squads, turn.fixture, manager)
            val step = turns.simulateComputer(turn, squads.matchInput(turn.fixture))
            squads = squads.afterMatch(step.match)
            turn = step.next
        }
        return when (turn) {
            is RegularSeasonTurn.Managed -> CareerTurn.Hub(manager, tactic, squads, turn, this)
            is RegularSeasonTurn.Complete -> CareerTurn.Finished(manager, tactic, squads, turn, this)
            is RegularSeasonTurn.Computer -> error("Computer turn was not advanced")
        }
    }

    private fun prepare(squads: SeasonSquads, fixture: LeagueFixture, manager: CareerManager): SeasonSquads =
        listOf(fixture.homeId, fixture.awayId).filter { it != manager.clubId }.fold(squads) { state, clubId ->
            state.withPositions(clubId, computerFormation.positions(state, fixture, clubId))
        }

    private fun turns(manager: CareerManager) = RegularSeasonTurns(manager.clubId, matchRules)
}
