package it.pccalcio.manager.ui

import it.pccalcio.domain.Adjustment
import it.pccalcio.domain.CareerResults
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.LeagueStanding
import it.pccalcio.domain.ManagerFlow
import it.pccalcio.domain.StandingMovement

internal class ResultsPage(private val hub: CareerTurn.Hub, private val results: CareerResults = hub.results()) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game, hub)
        managerCard(game, hub, Box(21, 69, 200, 68))
        panel(Box(61, 156, 437, 262), "PARTITE DELLA GIORNATA")
        fill(Box(430, 159, 41, 20), BLUE)
        text(results.matchday.toString(), Box(430, 159, 41, 20), 16, YELLOW, Align.CENTER, face = Face.MATCHDAY)
        results.rows().forEachIndexed { index, row ->
            val y = 192 + index * 24
            val fill = if (row.managed) 0xFF95B830.toInt() else if (index % 2 == 0) PALE else SKY
            frame(Box(70, y, 418, 23), fill)
            text(game.club(row.fixture.homeId).name, Box(78, y, 151, 23), 15, BLACK, Align.RIGHT, bold = true)
            text(game.club(row.fixture.awayId).name, Box(332, y, 148, 23), 15, BLACK, bold = true)
            listOf(row.score?.home, row.score?.away).forEachIndexed { side, score ->
                val cell = Box(242 + side * 44, y + 1, 29, 21)
                frame(cell, BLUE)
                score?.let { text("$it", cell, 18, YELLOW, Align.CENTER, face = Face.SCORE) }
            }
        }
        button(Box(514, 165, 42, 27), "<", results.canGoBack) {
            game.show(ResultsPage(hub, results.move(Adjustment.DECREASE)))
        }
        button(Box(565, 165, 42, 27), ">", results.canGoForward) {
            game.show(ResultsPage(hub, results.move(Adjustment.INCREASE)))
        }
        returnButton { back(game) }
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

internal class StandingsPage(private val hub: CareerTurn.Hub) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        val standings = hub.standings()
        banner(game, hub)
        text("CLASSIFICA GENERALE", Box(36, 71, 339, 25), 23, bold = true, shadow = BLACK)
        managerCard(game, hub, Box(498, 124, 133, 68))
        table(game, standings.rows.map {
            LeagueRow(it.standing.rank, it.standing, it.standing.played, it.standing.points, it.managed, it.movement)
        })
        standings.leaderClubId?.let { leader ->
            fill(Box(531, 216, 73, 18), BLACK)
            text("CAPOLISTA", Box(531, 216, 73, 18), 11, align = Align.CENTER, bold = true)
            image(game.badge(leader), Box(542, 240, 48, 64))
        }
        returnButton { back(game) }
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

internal class FinalStandingsPage(private val standings: ManagerFlow.FinalStandings) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game)
        text("CLASSIFICA FINALE", Box(36, 71, 339, 25), 23, bold = true, shadow = BLACK)
        table(game, standings.rows.map { LeagueRow(it.rank, it.league, it.played, it.points, it.rank == 1) })
        returnButton { back(game) }
    }

    override fun back(game: ManagerGameView) = game.show(FinalePage(standings.returnToFinalMenu()))
}

private data class LeagueRow(
    val rank: Int, val standing: LeagueStanding, val played: Int, val points: Int,
    val highlighted: Boolean, val movement: StandingMovement? = null,
)

private fun RetroCanvas.table(game: ManagerGameView, rows: List<LeagueRow>) {
    bevel(Box(72, 123, 412, 312), WHITE)
    val columns = listOf(74, 101, 117, 245, 292, 321, 350, 379, 408, 445, 482).zipWithNext()
    val header = listOf("N.", "", "SQUADRA", "PUNTI", "G", "V", "N", "P", "GF", "GS")
    fill(Box(74, 125, 408, 18), BLACK)
    header.zip(columns).forEach { (label, span) ->
        text(label, Box(span.first, 125, span.second - span.first, 18), 12, align = Align.CENTER, bold = true)
    }
    rows.forEachIndexed { index, row ->
        val standing = row.standing
        val y = 145 + index * 16
        val movement = when (row.movement) {
            StandingMovement.UP -> "+"
            StandingMovement.DOWN -> "-"
            StandingMovement.UNCHANGED, null -> ""
        }
        val values = listOf(row.rank.toString(), movement, game.club(standing.clubId).name, row.points.toString(),
            row.played.toString(), standing.won.toString(), standing.drawn.toString(), standing.lost.toString(),
            standing.goalsFor.toString(), standing.goalsAgainst.toString())
        values.zip(columns).forEachIndexed { column, (value, span) ->
            val cell = Box(span.first, y, span.second - span.first, 16)
            frame(cell, if (row.highlighted) YELLOW else if (index % 2 == 0) SKY else PALE)
            text(value, cell.inset(1), if (column == 2) 13 else 12, BLACK, Align.CENTER, bold = true)
        }
    }
}

internal fun RetroCanvas.returnButton(close: () -> Unit) = button(Box(547, 438, 73, 28), "Ritorna", click = close)
