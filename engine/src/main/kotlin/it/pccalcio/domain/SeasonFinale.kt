package it.pccalcio.domain

sealed interface SeasonFinale {
    class Champion internal constructor(
        val clubId: Int,
        val regularSeason: SeasonProgress,
        val playoff: PlayoffReport?,
        val nextSeed: UInt,
    ) : SeasonFinale {
        fun startNextSeason(squads: SeasonSquads): NextSeason =
            NextSeason(regularSeason.season.progress(), squads.resetAbsences(), nextSeed)
    }

    class Playoff internal constructor(val fixture: LeagueFixture, private val completed: RegularSeasonTurn.Complete) :
        SeasonFinale {
        fun play(squads: SeasonSquads, matchRules: MatchRules = OriginalMatchRules): Champion {
            val outcome = matchRules.simulate(squads.matchInput(fixture), completed.seed)
            val penaltyScore = if (outcome.score.home == outcome.score.away) Score(5, 4) else null
            val champion = if (outcome.score.home >= outcome.score.away) fixture.homeId else fixture.awayId
            val report = PlayoffReport(fixture, outcome, penaltyScore, squads.afterPlayoff(fixture, outcome))
            return Champion(champion, completed.progress, report, outcome.nextSeed)
        }
    }

    class UnresolvedTie internal constructor(val clubs: List<Int>) : SeasonFinale
}

class PlayoffReport internal constructor(
    val fixture: LeagueFixture,
    val outcome: MatchOutcome,
    val penalties: Score?,
    val squads: SeasonSquads,
)

class NextSeason internal constructor(val progress: SeasonProgress, val squads: SeasonSquads, val seed: UInt)

fun RegularSeasonTurn.Complete.finale(): SeasonFinale {
    check(progress.completedMatchdays == 34) { "The championship requires 34 completed matchdays" }
    val standings = progress.standings()
    val leaders = standings.takeWhile { it.points == standings.first().points }
    val first = leaders.first().clubId
    return when (leaders.size) {
        1 -> SeasonFinale.Champion(first, progress, null, seed)
        2 -> SeasonFinale.Playoff(LeagueFixture(35, first, leaders[1].clubId), this)
        else -> SeasonFinale.UnresolvedTie(leaders.map { it.clubId })
    }
}
