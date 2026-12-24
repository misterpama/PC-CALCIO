package it.pccalcio.domain

data class LeagueFixture(val matchday: Int, val homeId: Int, val awayId: Int) {
    fun involves(clubId: Int): Boolean = homeId == clubId || awayId == clubId

    internal fun accepts(input: MatchInput): Boolean =
        input.home.teamId == homeId && input.away.teamId == awayId && input.roundIndex == matchday - 1
}

data class PublishedFixture(val fixture: LeagueFixture, val score: Score?)

data class LeagueStanding(
    val rank: Int,
    val clubId: Int,
    val won: Int,
    val drawn: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
) {
    val played: Int get() = won + drawn + lost
    val points: Int get() = 3 * won + drawn
    val goalDifference: Int get() = goalsFor - goalsAgainst
}

class RegularSeason(clubNames: Map<Int, String>, fixtures: List<LeagueFixture>) {
    internal val clubNames = clubNames.toMap()
    internal val fixtures = fixtures.toList()
    internal val fixturesPerDay = clubNames.size / 2
    val matchdays: Int

    init {
        require(clubNames.size >= 2 && clubNames.size % 2 == 0) { "Expected an even number of clubs" }
        require(this.fixtures.size % fixturesPerDay == 0) { "Expected a full fixture list for each matchday" }
        matchdays = this.fixtures.size / fixturesPerDay
        require(matchdays in 1..34) { "Expected a regular-season schedule" }
        this.fixtures.chunked(fixturesPerDay).forEachIndexed { day, matches ->
            require(matches.all { it.matchday == day + 1 }) { "Matchdays must be in chronological order" }
            val participants = matches.flatMap { listOf(it.homeId, it.awayId) }.toSet()
            require(participants == this.clubNames.keys) { "Each club must play exactly once per matchday" }
        }
    }

    fun progress(playedScores: List<Score> = emptyList()): SeasonProgress = SeasonProgress(this, playedScores)
}

class SeasonProgress internal constructor(internal val season: RegularSeason, scores: List<Score>) {
    val playedScores: List<Score> = scores.toList()
    val nextFixture: LeagueFixture? get() = season.fixtures.getOrNull(playedScores.size)
    val completedMatchdays: Int get() = playedScores.size / season.fixturesPerDay

    init {
        require(playedScores.size <= season.fixtures.size) { "More scores than regular-season fixtures" }
        require(playedScores.all { it.home >= 0 && it.away >= 0 }) { "Invalid score" }
    }

    fun record(score: Score): SeasonProgress {
        check(nextFixture != null) { "The regular season is complete" }
        return season.progress(playedScores + score)
    }

    fun results(matchday: Int): List<PublishedFixture> {
        require(matchday in 1..season.matchdays) { "Unknown matchday: $matchday" }
        val start = (matchday - 1) * season.fixturesPerDay
        return List(season.fixturesPerDay) { offset ->
            val index = start + offset
            PublishedFixture(season.fixtures[index], playedScores.getOrNull(index)?.takeIf { matchday <= completedMatchdays })
        }
    }

    fun standings(): List<LeagueStanding> = standingsFor(season.clubNames.keys)

    internal fun previousStandings(): List<LeagueStanding> =
        standingsFor(season.clubNames.keys, (completedMatchdays - 1).coerceAtLeast(0))

    internal fun headToHeadStandings(clubs: Set<Int>): List<LeagueStanding> = standingsFor(clubs)

    private fun standingsFor(clubs: Set<Int>, publishedDays: Int = completedMatchdays): List<LeagueStanding> {
        if (publishedDays == 0) return emptyList()
        val statistics = clubs.associateWith { StandingTotals(it) }
        val publishedCount = publishedDays * season.fixturesPerDay
        for (index in 0 until publishedCount) {
            val fixture = season.fixtures[index]
            if (fixture.homeId !in clubs || fixture.awayId !in clubs) continue
            val (home, away) = playedScores[index]
            statistics.getValue(fixture.homeId).record(home, away)
            statistics.getValue(fixture.awayId).record(away, home)
        }
        return statistics.values.map { it.standing() }.sortedWith(
            compareByDescending<LeagueStanding> { it.points }
                .thenByDescending { it.goalDifference }
                .thenByDescending { it.goalsFor }
                .thenBy { season.clubNames.getValue(it.clubId) },
        ).mapIndexed { index, row -> row.copy(rank = index + 1) }
    }

    private class StandingTotals(private val clubId: Int) {
        private var won = 0
        private var drawn = 0
        private var lost = 0
        private var goalsFor = 0
        private var goalsAgainst = 0

        fun record(scored: Int, conceded: Int) {
            goalsFor += scored
            goalsAgainst += conceded
            when {
                scored > conceded -> won++
                scored < conceded -> lost++
                else -> drawn++
            }
        }

        fun standing(): LeagueStanding = LeagueStanding(0, clubId, won, drawn, lost, goalsFor, goalsAgainst)
    }
}
