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
        managerCard(game, hub, Box(401, 63, 199, 67))
        leagueWordmark(71, 85)
        fill(Box(63, 158, 437, 262), SHADOW)
        fill(Box(61, 156, 437, 262), BLACK)
        fill(Box(62, 157, 435, 26), DARK_GREEN)
        text("PARTITE DELLA GIORNATA", Box(87, 157, 318, 26), 18, face = Face.HEADING, scaleX = 1.12f)
        val day = Box(430, 161, 41, 18)
        checker(day, BLACK, 0xFF1071AA.toInt())
        text(results.matchday.toString(), day, 17, YELLOW, Align.CENTER, face = Face.MATCHDAY)
        resultsArrow(Box(409, 160, 19, 20), left = true, enabled = results.canGoBack) {
            game.show(ResultsPage(hub, results.move(Adjustment.DECREASE)))
        }
        resultsArrow(Box(473, 160, 19, 20), left = false, enabled = results.canGoForward) {
            game.show(ResultsPage(hub, results.move(Adjustment.INCREASE)))
        }
        results.rows().forEachIndexed { index, row ->
            val y = 184 + index * 26
            val blue = 0xFF1071AA.toInt()
            listOf(row.fixture.homeId, row.fixture.awayId).forEachIndexed { side, club ->
                val box = Box(62 + side * 218, y, 186, 25)
                if (row.managed) checker(box, blue, 0xFF0000FF.toInt())
                else fill(box, if (index % 2 == 0) 0xFF00559A.toInt() else blue)
                text(game.club(club).name, Box(box.x + 12, y, 158, 25), 16,
                    if (row.managed) YELLOW else PAPER, Align.RIGHT, bold = true, shadow = BLACK, scaleX = 1.12f)
            }
            listOf(row.score?.home, row.score?.away).forEachIndexed { side, score ->
                val cell = Box(249 + side * 218, y, 30, 25)
                fill(cell, SHADOW)
                score?.let { text("$it", cell, 16, if (row.managed) WHITE else PAPER, Align.CENTER,
                    face = Face.SCORE, shadow = BLACK) }
            }
        }
        returnButton(Box(544, 424, 73, 25)) { back(game) }
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

private fun RetroCanvas.resultsArrow(box: Box, left: Boolean, enabled: Boolean, move: () -> Unit) {
    val down = enabled && isPressed(box)
    frame(box, if (down) WORKSPACE else PAPER, SHADOW)
    if (!down) {
        fill(Box(box.x + 1, box.y + 1, box.w - 2, 1), WHITE)
        fill(Box(box.x + 1, box.y + 1, 1, box.h - 2), WHITE)
    }
    val center = box.x + box.w / 2
    val direction = if (left) -1 else 1
    polygon(SHADOW, *arrayOf(5 to 9, -1 to 4, -1 to 7, -5 to 7, -5 to 12, -1 to 12, -1 to 15)
        .map { (x, y) -> center + direction * x to box.y + y }.toTypedArray())
    if (enabled) target(box, move)
}

internal class StandingsPage(private val hub: CareerTurn.Hub) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        val standings = hub.standings()
        banner(game, hub, clubTone = SAND)
        standingsTitle("CLASSIFICA GENERALE")
        managerCard(game, hub, Box(401, 49, 199, 67))
        table(game, standings.rows.map {
            LeagueRow(it.standing.rank, it.standing, it.standing.played, it.standing.points, it.managed, it.movement)
        })
        standings.leaderClubId?.let { leader(game, it) }
        returnButton(Box(542, 430, 73, 25)) { back(game) }
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

internal class FinalStandingsPage(
    private val finale: FinalePage, private val standings: ManagerFlow.FinalStandings, private val lastTurn: CareerTurn.Hub?,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game, lastTurn, clubTone = SAND)
        standingsTitle("CLASSIFICA GENERALE")
        lastTurn?.let { managerCard(game, it, Box(401, 49, 199, 67)) }
        val previous = lastTurn?.standings()?.rows.orEmpty().associateBy { it.standing.clubId }
        table(game, standings.rows.map {
            val before = previous[it.league.clubId]
            val movement = if (lastTurn?.isPlayoff == true) before?.movement else before?.let { row ->
                when {
                    it.rank < row.standing.rank -> StandingMovement.UP
                    it.rank > row.standing.rank -> StandingMovement.DOWN
                    else -> StandingMovement.UNCHANGED
                }
            }
            LeagueRow(it.rank, it.league, it.played, it.points, it.league.clubId == lastTurn?.manager?.clubId, movement)
        })
        standings.rows.firstOrNull()?.let { leader(game, it.league.clubId) }
        returnButton(Box(542, 430, 73, 25)) { back(game) }
    }

    override fun back(game: ManagerGameView) = game.show(finale)
}

private fun RetroCanvas.leader(game: ManagerGameView, clubId: Int) {
    val title = Box(531, 216, 73, 18)
    val badge = Box(542, 240, 48, 64)
    fill(title, BLACK)
    text("LEADER", title, 13, align = Align.CENTER, bold = true)
    fill(badge, WHITE)
    crest(clubId, badge)
}

private data class LeagueRow(
    val rank: Int, val standing: LeagueStanding, val played: Int, val points: Int,
    val highlighted: Boolean, val movement: StandingMovement? = null,
)

private fun RetroCanvas.standingsTitle(title: String) {
    fill(Box(38, 73, 339, 25), SHADOW)
    checker(Box(36, 71, 339, 25), BLACK, INDIGO)
    text(title, Box(61, 71, 272, 25), 17, face = Face.HEADING)
}

private fun RetroCanvas.table(game: ManagerGameView, rows: List<LeagueRow>) {
    fill(Box(75, 126, 412, 312), SHADOW)
    frame(Box(72, 123, 412, 312), WHITE)
    val columns = listOf(74, 101, 117, 245, 292, 321, 350, 379, 408, 445, 481).zipWithNext()
    val header = listOf("N.", "", "SQUADRA", "Punti", "P.G.", "P.V.", "P.P.", "P.PE.", "R.F.", "R.S.")
    fill(Box(74, 125, 408, 18), BLACK)
    fill(Box(74, 144, 408, 289), BLACK)
    header.zip(columns).forEachIndexed { index, (label, span) ->
        val cell = Box(span.first + 1, 126, span.second - span.first - 1, 16)
        when (index) {
            1, 5, 9 -> checker(cell, DARK_GREEN, FIELD_GREEN)
            0, 3 -> fill(cell, DARK_GREEN)
            else -> fill(cell, FIELD_GREEN)
        }
        text(label, cell, 13, align = Align.CENTER, bold = true, shadow = BLACK)
    }
    rows.forEachIndexed { index, row ->
        val standing = row.standing
        val y = 145 + index * 16
        val values = listOf(row.rank.toString(), "", game.club(standing.clubId).name, row.points.toString(),
            row.played.toString(), standing.won.toString(), standing.drawn.toString(), standing.lost.toString(),
            standing.goalsFor.toString(), standing.goalsAgainst.toString())
        values.zip(columns).forEachIndexed { column, (value, span) ->
            val cell = Box(span.first + 1, y, span.second - span.first - 1, 15)
            when (column) {
                0 -> fill(cell, INDIGO)
                1 -> {
                    fill(cell, WORKSPACE)
                    movementIcon(cell, row.movement)
                }
                2 -> {
                    checker(cell, SAND, INDIGO)
                    text(value, Box(123, y, 119, 15), 14, if (row.highlighted) YELLOW else PAPER,
                        bold = true, shadow = BLACK)
                }
                3 -> fill(cell, 0xFF4D4D4D.toInt())
                5, 7, 9 -> checker(cell, WORKSPACE, SAND)
                else -> fill(cell, SAND)
            }
            if (column != 1 && column != 2) {
                val ink = if (column == 0) Box(76, y, 14, 15) else cell
                text(value, ink, 12, align = Align.CENTER, face = Face.SCORE, shadow = if (column == 3) null else BLACK)
            }
        }
    }
}

private fun RetroCanvas.movementIcon(cell: Box, movement: StandingMovement?) {
    val x = cell.x + cell.w / 2
    val y = cell.y + cell.h / 2
    when (movement) {
        null -> return
        StandingMovement.UNCHANGED -> frame(Box(x - 4, y - 4, 9, 9), PAPER)
        StandingMovement.UP, StandingMovement.DOWN -> {
            val direction = if (movement == StandingMovement.UP) 1 else -1
            val arrow = listOf(0 to -5, 5 to 0, 3 to 0, 3 to 4, -3 to 4, -3 to 0, -5 to 0)
            polygon(if (direction == 1) WHITE else RED, *arrow.map { (dx, dy) ->
                x + dx to y + direction * dy
            }.toTypedArray(), outline = BLACK)
        }
    }
}

internal fun RetroCanvas.returnButton(box: Box = Box(547, 438, 73, 28), close: () -> Unit) =
    footerControl(box, "Ritorna", FooterIcon.BACK, activate = close)
