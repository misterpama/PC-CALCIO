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
    private val managedClubId: Int,
    private val matchRules: MatchRules = OriginalMatchRules,
) {
    fun resume(progress: SeasonProgress, seed: UInt): RegularSeasonTurn {
        require(managedClubId in progress.season.clubNames) { "Unknown managed club: $managedClubId" }
        return when (progress.nextFixture?.involves(managedClubId)) {
            true -> RegularSeasonTurn.Managed(progress, seed)
            false -> RegularSeasonTurn.Computer(progress, seed)
            null -> RegularSeasonTurn.Complete(progress, seed)
        }
    }

    fun play(turn: RegularSeasonTurn.Managed, lineups: MatchInput): ManagedMatchReport {
        require(turn.fixture.involves(managedClubId))
        return ManagedMatchReport(simulate(turn, lineups))
    }

    fun continueAfter(report: ManagedMatchReport): RegularSeasonTurn {
        val match = report.match
        require(match.fixture.involves(managedClubId))
        return resume(match.progress, match.outcome.nextSeed)
    }

    fun simulateComputer(turn: RegularSeasonTurn.Computer, lineups: MatchInput): ComputerMatchStep {
        require(!turn.fixture.involves(managedClubId))
        val match = simulate(turn, lineups)
        return ComputerMatchStep(match, resume(match.progress, match.outcome.nextSeed))
    }

    private fun simulate(turn: RegularSeasonTurn.Scheduled, lineups: MatchInput): PlayedLeagueMatch {
        val fixture = turn.fixture
        require(lineups.home.teamId == fixture.homeId && lineups.away.teamId == fixture.awayId &&
            lineups.roundIndex == fixture.matchday - 1
        ) { "Lineups do not belong to the scheduled fixture" }
        val outcome = matchRules.simulate(lineups, turn.seed)
        return PlayedLeagueMatch(fixture, outcome, turn.progress.record(outcome.score))
    }
}
