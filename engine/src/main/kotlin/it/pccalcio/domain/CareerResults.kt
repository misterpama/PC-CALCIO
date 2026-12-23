package it.pccalcio.domain

data class CareerResultRow(val fixture: LeagueFixture, val score: Score?, val managed: Boolean)

class CareerResults internal constructor(
    private val progress: SeasonProgress,
    private val managedClub: Int,
    val matchday: Int,
) {
    val canGoBack: Boolean get() = matchday > 1
    val canGoForward: Boolean get() = matchday < progress.season.matchdays

    fun rows(): List<CareerResultRow> = progress.results(matchday)
        .sortedBy { progress.season.clubNames.getValue(it.fixture.homeId) }
        .map { CareerResultRow(it.fixture, it.score, it.fixture.involves(managedClub)) }

    fun move(direction: Adjustment): CareerResults {
        val selected = (matchday + direction.delta).coerceIn(1, progress.season.matchdays)
        return CareerResults(progress, managedClub, selected)
    }
}
