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
    if (leaders.size == 1) return SeasonFinale.Champion(leaders.single().clubId, progress, null, seed)
    val (first, second) = progress.headToHeadStandings(leaders.map(LeagueStanding::clubId).toSet())
    return SeasonFinale.Playoff(LeagueFixture(35, first.clubId, second.clubId), this)
}
