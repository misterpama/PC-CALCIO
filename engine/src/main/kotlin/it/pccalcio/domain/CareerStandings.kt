package it.pccalcio.domain

enum class StandingMovement { UP, UNCHANGED, DOWN }

data class CareerStandingRow(val standing: LeagueStanding, val movement: StandingMovement?, val managed: Boolean)

class CareerStandings internal constructor(
    progress: SeasonProgress,
    managedClub: Int,
    openingRanks: Map<Int, Int>,
) {
    val rows: List<CareerStandingRow>
    val leaderClubId: Int? get() = rows.firstOrNull()?.standing?.clubId

    init {
        val previousRanks = if (progress.completedMatchdays == 1) {
            openingRanks.mapValues { it.value + 1 }
        } else {
            progress.previousStandings().associate { it.clubId to it.rank }
        }
        rows = progress.standings().map { standing ->
            val movement = previousRanks[standing.clubId]?.let { previous ->
                when {
                    standing.rank < previous -> StandingMovement.UP
                    standing.rank > previous -> StandingMovement.DOWN
                    else -> StandingMovement.UNCHANGED
                }
            }
            CareerStandingRow(standing, movement, standing.clubId == managedClub)
        }
    }
}
