package it.pccalcio.domain

sealed interface SeasonFinale {
    class Champion internal constructor(
        val clubId: Int,
        val regularSeason: SeasonProgress,
        val playoff: PlayoffReport?,
        val nextSeed: UInt,
    ) : SeasonFinale {
        fun finalStandings(): List<FinalStanding> {
            val regular = regularSeason.standings()
            return if (playoff == null) regular.map { FinalStanding(it.rank, it, it.played, it.points) } else
                regular.sortedByDescending { it.clubId == clubId }.mapIndexed { index, row ->
                    // The DOS final screen adjusts P and PG without changing W/D/L or goals.
                    val delta = if (row.clubId == clubId) 1 else -1
                    FinalStanding(index + 1, row, row.played + delta, row.points + 3 * delta)
                }
        }

        fun startNextSeason(squads: SeasonSquads): NextSeason =
            NextSeason(regularSeason.season.progress(), squads.resetAbsences(), nextSeed)
    }

    class Playoff internal constructor(val fixture: LeagueFixture, private val completed: RegularSeasonTurn.Complete) :
        SeasonFinale {
        internal val progress: SeasonProgress get() = completed.progress
        internal val seed: UInt get() = completed.seed

        internal fun play(squads: SeasonSquads, matchRules: MatchRules): Champion {
            val simulated = matchRules.simulate(squads.matchInput(fixture), completed.seed)
            val score = simulated.score
            // Direct Risultato awards the first finalist a goal after simulation, with no scorer or RNG draw.
            val outcome = if (score.home == score.away) simulated.copy(score = score.copy(home = score.home + 1))
                else simulated
            val champion = if (outcome.score.home > outcome.score.away) fixture.homeId else fixture.awayId
            val report = PlayoffReport(fixture, outcome, squads.afterPlayoff(fixture, outcome))
            return Champion(champion, completed.progress, report, outcome.nextSeed)
        }
    }
}

data class FinalStanding(val rank: Int, val league: LeagueStanding, val played: Int, val points: Int)

class PlayoffReport internal constructor(
    val fixture: LeagueFixture,
    val outcome: MatchOutcome,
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
