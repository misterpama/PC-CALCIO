package it.pccalcio.domain

sealed interface RegularSeasonTurn {
    sealed interface Scheduled : RegularSeasonTurn {
        val progress: SeasonProgress
        val seed: UInt
        val fixture: LeagueFixture get() = checkNotNull(progress.nextFixture)
    }

    class Managed internal constructor(override val progress: SeasonProgress, override val seed: UInt) : Scheduled
    class Computer internal constructor(override val progress: SeasonProgress, override val seed: UInt) : Scheduled
    class Complete internal constructor(val progress: SeasonProgress, val seed: UInt) : RegularSeasonTurn
}

class PlayedLeagueMatch internal constructor(
    val fixture: LeagueFixture,
    val outcome: MatchOutcome,
    val progress: SeasonProgress,
)

class ManagedMatchReport internal constructor(val match: PlayedLeagueMatch)
class ComputerMatchStep internal constructor(val match: PlayedLeagueMatch, val next: RegularSeasonTurn)

class RegularSeasonTurns(
    managedClubIds: Set<Int>,
    private val matchRules: MatchRules = OriginalMatchRules,
) {
    private val managedClubIds = managedClubIds.toSet()

    constructor(managedClubId: Int, matchRules: MatchRules = OriginalMatchRules) : this(setOf(managedClubId), matchRules)

    init {
        require(this.managedClubIds.isNotEmpty())
    }

    fun resume(progress: SeasonProgress, seed: UInt): RegularSeasonTurn {
        require(progress.season.clubNames.keys.containsAll(managedClubIds)) { "Unknown managed club" }
        return when (progress.nextFixture?.let(::isManaged)) {
            true -> RegularSeasonTurn.Managed(progress, seed)
            false -> RegularSeasonTurn.Computer(progress, seed)
            null -> RegularSeasonTurn.Complete(progress, seed)
        }
    }

    fun play(turn: RegularSeasonTurn.Managed, lineups: MatchInput): ManagedMatchReport {
        require(isManaged(turn.fixture))
        return ManagedMatchReport(simulate(turn, lineups))
    }

    fun continueAfter(report: ManagedMatchReport): RegularSeasonTurn {
        val match = report.match
        require(isManaged(match.fixture))
        return resume(match.progress, match.outcome.nextSeed)
    }

    fun simulateComputer(turn: RegularSeasonTurn.Computer, lineups: MatchInput): ComputerMatchStep {
        require(!isManaged(turn.fixture))
        val match = simulate(turn, lineups)
        return ComputerMatchStep(match, resume(match.progress, match.outcome.nextSeed))
    }

    private fun isManaged(fixture: LeagueFixture): Boolean = fixture.homeId in managedClubIds || fixture.awayId in managedClubIds

    private fun simulate(turn: RegularSeasonTurn.Scheduled, lineups: MatchInput): PlayedLeagueMatch {
        val fixture = turn.fixture
        require(fixture.accepts(lineups)) { "Lineups do not belong to the scheduled fixture" }
        val outcome = matchRules.simulate(lineups, turn.seed)
        return PlayedLeagueMatch(fixture, outcome, turn.progress.record(outcome.score))
    }
}
