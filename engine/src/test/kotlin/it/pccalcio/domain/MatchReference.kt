package it.pccalcio.domain

import org.junit.Assert.assertEquals

internal data class ReferenceMatch(
    val input: MatchInput,
    val seed: UInt,
    private val outcome: List<List<String>>,
) {
    fun assertOutcome(actual: MatchOutcome) {
        val rows = buildList {
            fun row(vararg fields: Any) = add(fields.map { it.toString() })
            row("score", actual.score.home, actual.score.away, actual.nextSeed)
            actual.goals.forEach { row("goal", it.side.ordinal, it.playerId, it.minute) }
            actual.bookings.forEach { row("card", it.teamId, it.playerId, it.card.originalCode, it.minute) }
            actual.injuries.forEach { row("injury", it.teamId, it.playerId, it.roundIndex, it.duration) }
        }
        assertEquals("Fixture ${input.home.teamId}-${input.away.teamId} at seed $seed", outcome, rows)
    }
}

internal fun referenceMatches(rows: List<List<String>>): List<ReferenceMatch> = buildList {
    val records = rows.iterator()
    while (records.hasNext()) {
        val header = records.next()
        if (header[0] != "match") continue
        val (_, round, home, away, seed) = header
        val players = mutableListOf<List<String>>()
        var row = records.next()
        while (row[0] == "player") {
            players.add(row)
            row = records.next()
        }
        val outcome = mutableListOf<List<String>>()
        while (row[0] != "end") {
            outcome.add(row)
            row = records.next()
        }
        fun lineup(team: String, side: String) = MatchLineup(
            team.toInt(), players.filter { it[1] == side }.map {
                LineupPlayer(it[2].toInt(), it[3].toInt(), it[4].toInt(), it[5] == "1")
            },
        )
        add(ReferenceMatch(MatchInput(lineup(home, "0"), lineup(away, "1"), round.toInt()), seed.toUInt(), outcome))
    }
}

internal fun referenceSeason(rows: List<List<String>>): SeasonProgress {
    val clubs = rows.filter { it[0] == "club" }.associate { it[1].toInt() to it[2] }
    val fixtures = rows.filter { it[0] == "fixture" }.map { (_, matchday, home, away) ->
        LeagueFixture(matchday.toInt(), home.toInt(), away.toInt())
    }
    val scores = rows.filter { it[0] == "recorded-score" }.map { (_, home, away) -> Score(home.toInt(), away.toInt()) }
    return RegularSeason(clubs, fixtures).progress(scores)
}

internal fun referenceStandings(rows: List<List<String>>): List<LeagueStanding> =
    rows.filter { it[0] == "standing" }.map {
        val (rank, club, won, drawn, lost) = it.drop(1).map(String::toInt)
        LeagueStanding(rank, club, won, drawn, lost, it[6].toInt(), it[7].toInt())
    }

internal fun referenceSquads(rows: List<List<String>>, tag: String): SeasonSquads {
    val rosters = rows.filter { it[0] == tag }.groupBy({ it[1].toInt() }, { row ->
        val (id, position, rating, status) = row.drop(2).map(String::toInt)
        val absence = if (status == 0) null else PlayerAbsence(
            AbsenceCause.entries[status - 1], row[6].toInt(), row[7].toInt(),
        )
        SeasonPlayer(id, position, rating, absence, row[8].toInt(), row[9] == "1", row[10] == "1")
    })
    return SeasonSquads(rosters)
}
