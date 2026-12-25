package it.pccalcio.manager.ui

import it.pccalcio.domain.Card
import it.pccalcio.domain.CareerManager
import it.pccalcio.domain.CareerPlay
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.LeagueFixture
import it.pccalcio.domain.ManagerFlow
import it.pccalcio.domain.MatchGate
import it.pccalcio.domain.MatchOutcome
import it.pccalcio.domain.SeasonPlayer
import it.pccalcio.domain.Side
import java.util.Locale

internal fun ManagerGameView.startMatch(hub: CareerTurn.Hub) = finishPreflight(hub, opening.career.play(hub))

private fun ManagerGameView.finishPreflight(hub: CareerTurn.Hub, play: CareerPlay) {
    val home = HubPage(flow.showHub(hub))
    when (play) {
        is CareerPlay.Invalid -> show(OverlayPage(home) { ui, _ ->
            ui.acknowledgement("Formazione", play.issue.copyText()) { show(home) }
        })
        is CareerPlay.ConfirmDefections -> show(OverlayPage(home) { ui, _ ->
            val names = hub.squads.roster(hub.manager.clubId).filter { it.id in play.playerIds }
            ui.modal(Box(176, 155, 288, 170), "Formazione")
            ui.text("Alcuni titolari non sono disponibili.", Box(187, 185, 266, 19), 13, RED, Align.CENTER, bold = true)
            names.take(5).forEachIndexed { index, player ->
                ui.text(playerName(player), Box(190, 205 + index * 14, 260, 14), 12, BLACK, Align.CENTER)
            }
            ui.button(Box(195, 285, 85, 25), "Annulla") { show(home) }
            ui.button(Box(360, 285, 85, 25), "Continua") { finishPreflight(hub, opening.career.confirmDefections(play)) }
        })
        is CareerPlay.Handoff -> arrive(flow.continueAfter(play))
        is CareerPlay.Report -> {
            val model = ReportData(play.fixture, play.outcome, play.gate, hub.squads::roster,
                hub.participants.map { it.manager })
            val lineups = listOf(play.lineups.home, play.lineups.away).map { side ->
                val players = hub.squads.roster(side.teamId).associateBy(SeasonPlayer::id)
                side.teamId to side.players.filter { it.position in 1..11 }.sortedBy { it.position }
                    .mapNotNull { slot -> players[slot.id]?.copy(position = slot.position) }
            }
            show(MatchLineupsPage(hub, lineups) {
                show(MatchReportPage(model) { arrive(flow.continueAfter(play)) })
            })
        }
        is CareerPlay.PlayoffResult -> {
            val lineups = listOf(hub.fixture.homeId, hub.fixture.awayId).map { club ->
                club to hub.squads.roster(club).filter { it.position in 1..11 }.sortedBy(SeasonPlayer::position)
            }
            show(MatchLineupsPage(hub, lineups) {
                arrive(flow.showPlayoffResult(play), hub.participants.map { it.manager })
            })
        }
    }
}

private class MatchLineupsPage(
    private val hub: CareerTurn.Hub,
    private val lineups: List<Pair<Int, List<SeasonPlayer>>>,
    private val confirm: () -> Unit,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        fill(Box(0, 0, 640, 480), BLACK)
        text("PC CALCIO", Box(167, 32, 306, 95), 53, YELLOW, Align.CENTER, face = Face.WORDMARK, shadow = RED)
        text(game.club(hub.fixture.homeId).stadium, Box(190, 153, 260, 27), 17, align = Align.CENTER, bold = true)
        lineups.forEachIndexed { index, (club, players) ->
            val home = index == 0
            image(game.badge(club), Box(if (home) 24 else 568, 92, 48, 65))
            val coach = Box(if (home) 72 else 388, 123, 180, 34)
            fill(coach, 0xFF211603.toInt())
            shade(coach, 0xFF4B3009.toInt())
            val name = hub.participants.firstOrNull { it.manager.clubId == club }?.manager?.name ?: game.club(club).coach
            text(name, coach.inset(2), 17, PAPER, Align.CENTER, bold = true, ellipsize = true)
            players.forEach { player ->
                val y = 181 + (player.position - 1) * 25
                text(player.position.toString(), Box(if (home) 52 else 562, y, 25, 16), 14,
                    PAPER, if (home) Align.RIGHT else Align.LEFT, face = Face.TURN)
                text(game.playerName(player), Box(if (home) 92 else 344, y, 203, 18), 15,
                    align = if (home) Align.LEFT else Align.RIGHT, bold = true, ellipsize = true)
            }
        }
        button(Box(542, 440, 74, 30), "Continua", click = confirm)
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

internal data class ReportData(
    val fixture: LeagueFixture, val outcome: MatchOutcome, val gate: MatchGate?, val roster: (Int) -> List<SeasonPlayer>,
    val managers: List<CareerManager>,
)

internal class MatchReportPage(
    private val data: ReportData,
    private val offsets: List<Int> = List(4) { 0 },
    private val proceed: () -> Unit,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        val playoff = data.fixture.matchday > 34
        val heading = Box(2, 11, 636, 24)
        fill(heading, GREEN)
        text(if (playoff) "FINE DELLA PARTITA  (Spareggio)" else "FINE DELLA PARTITA",
            heading, 20, align = Align.CENTER, face = Face.HEADING, shadow = BLACK)
        frame(Box(1, 45, 638, 94), 0xFF396421.toInt())
        statistics(game)
        listOf(data.fixture.homeId, data.fixture.awayId).forEachIndexed { index, club ->
            val x = 1 + index * 320
            val left = index == 0
            frame(Box(x, 140, 318, 286), 0xFF396421.toInt())
            fill(Box(x + 1, 378, 316, 47), GREEN)
            fill(Box(x + 1, 207, 316, 1), BLACK)
            clubBanner(game, club, left)
            val roster = data.roster(club).associateBy(SeasonPlayer::id)
            val goals = data.outcome.goals.filter { it.side == if (left) Side.HOME else Side.AWAY }
                .map { Event(roster[it.playerId]?.let(game::playerName).orEmpty(), it.minute) }
            val cards = data.outcome.bookings.filter { it.teamId == club }
                .map { Event(roster[it.playerId]?.let(game::playerName).orEmpty(), it.minute, it.card) }
            events(game, if (left) 7 else 474, 159, cards, if (left) 0 else 3, "Cartellini")
            events(game, if (left) 173 else 328, 140, goals, if (left) 1 else 2, "Reti")
        }
        text("PC CALCIO", Box(22, 432, 210, 38), 27, YELLOW, Align.CENTER, bold = true, shadow = BLACK)
        button(Box(542, 440, 74, 30), "Continua", click = proceed)
    }

    private fun RetroCanvas.statistics(game: ManagerGameView) {
        val club = game.club(data.fixture.homeId)
        val gate = data.gate
        fun spectators(value: Int) = "${formatNumber(value)} spettatori"
        reportField(Box(19, 55, 280, 17), 80, "STADIO", club.stadium)
        reportField(Box(19, 77, 280, 17), 80, "PUBBLICO", spectators(club.capacity))
        reportField(Box(19, 99, 280, 17), 80, "BIGLIETTI", gate?.let { spectators(it.spectators) }.orEmpty())
        reportField(Box(341, 55, 278, 17), 136, "INCASSO", gate?.ticketRevenue?.let(::lire).orEmpty())
        reportField(Box(341, 77, 278, 17), 136, "CARTELLONI PUBBLIC.", gate?.advertisingPercentage?.let(::percent).orEmpty())
        reportField(Box(341, 99, 278, 17), 136, "INCASSO CARTELLONI", gate?.advertisingRevenue?.let(::lire).orEmpty())
        val sold = Box(260, 99, 39, 17)
        frame(sold, PAPER)
        text(gate?.ticketPercentage?.let(::percent).orEmpty(), sold.inset(1), 10, BLACK, Align.CENTER, face = Face.FIGURE)
    }

    private fun RetroCanvas.reportField(box: Box, width: Int, label: String, value: String) {
        frame(box, WHITE)
        val caption = box.copy(w = width)
        frame(caption, SKY)
        text(label, caption.inset(3), 11, BLACK, face = Face.TILE)
        text(value, Box(caption.right + 4, box.y, box.w - width - 7, box.h), 12, BLACK,
            face = if (label == "STADIO") Face.POSITION else Face.FIGURE, ellipsize = true)
    }

    private fun RetroCanvas.clubBanner(game: ManagerGameView, club: Int, home: Boolean) {
        image(game.badge(club), Box(if (home) 2 else 588, 141, 48, 65))
        val team = Box(if (home) 52 else 374, 141, 214, 22)
        fill(team, BLUE)
        val align = if (home) Align.LEFT else Align.RIGHT
        text(game.club(club).name.uppercase(), team.inset(3), 19, PALE, align, bold = true, shadow = BLACK)
        val number = team.copy(y = 163, h = 20)
        fill(number, BLACK)
        val index = data.managers.indexOfFirst { it.clubId == club }
        val manager = data.managers.getOrNull(index)
        if (manager != null) text("PLAYER ${index + 1}", number.inset(3), 13, PALE, align, bold = true)
        val identity = Box(if (home) 52 else 322, 183, 266, 24)
        fill(identity, BLUE)
        text(manager?.name ?: "COMPUTER", identity.inset(1), 16, align = Align.CENTER, bold = true,
            shadow = BLACK, ellipsize = true)
        val score = Box(if (home) 272 else 327, 146, 41, 31)
        frame(score, RED)
        shade(score.inset(1), BLACK)
        text("${if (home) data.outcome.score.home else data.outcome.score.away}", score, 20,
            align = Align.CENTER, face = Face.SCORE, shadow = BLACK)
    }

    private fun RetroCanvas.events(game: ManagerGameView, x: Int, width: Int, rows: List<Event>, column: Int, title: String) {
        frame(Box(x, 232, width, 126), BLACK)
        val names = width - 49
        val minutes = x + names
        val scroll = minutes + 32
        val top = offsets[column]
        fill(Box(x + 1, 233, names - 1, 16), BLUE)
        fill(Box(minutes + 1, 233, 31, 16), SKY)
        text(title, Box(x + 3, 233, names - 3, 16), 12, align = Align.CENTER, bold = true)
        text("min.", Box(minutes + 1, 233, 31, 16), 11, align = Align.CENTER, bold = true)
        button(Box(scroll + 1, 233, 15, 16), "^", top > 0) { shift(game, column, -1) }
        button(Box(scroll + 1, 341, 15, 16), "v", top + 9 < rows.size) { shift(game, column, 1) }
        repeat(9) { index ->
            val y = 250 + index * 12
            fill(Box(x + 1, y, names - 1, 11), PAPER)
            fill(Box(minutes + 1, y, 31, 11), WHITE)
            rows.getOrNull(top + index)?.let { event ->
                event.card?.let { card ->
                    if (card == Card.DOUBLE_YELLOW) frame(Box(x + 3, y + 1, 7, 9), YELLOW)
                    frame(Box(x + if (card == Card.DOUBLE_YELLOW) 8 else 3, y + 1, 7, 9),
                        if (card == Card.RED) RED else YELLOW)
                }
                val inset = if (event.card == null) 3 else 18
                text(event.name, Box(x + inset, y, names - inset - 2, 11), 10, BLACK, bold = true)
                text(event.minute.toString(), Box(minutes + 1, y, 31, 11), 10, BLACK, Align.CENTER, face = Face.FIGURE)
            }
        }
    }

    private fun shift(game: ManagerGameView, column: Int, step: Int) = game.show(MatchReportPage(data,
        offsets.mapIndexed { index, value -> if (index == column) value + step else value }, proceed))

    override fun back(game: ManagerGameView) = proceed()

    private data class Event(val name: String, val minute: Int, val card: Card? = null)
}

private fun percent(value: Int) = String.format(Locale.ROOT, "%.1f%%", value.toDouble())

internal class PenaltiesPage(
    private val notice: ManagerFlow.PlayoffNotice,
    private val next: ManagerPage,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) {
        next.draw(ui, game)
        val name = game.club(notice.championClub).name
        val penalties = notice.penalties
        if (penalties == null) ui.acknowledgement("Spareggio", "$name vince lo spareggio.") { back(game) }
        else with(ui) {
            modal(Box(176, 169, 288, 141), "Spareggio")
            val winning = maxOf(penalties.home, penalties.away)
            val losing = minOf(penalties.home, penalties.away)
            val lines = listOf("Fine dei tempi supplementari,", "le squadre hanno pareggiato la serie dei rigori",
                "ha vinto $name per $winning a $losing,", "conquistando lo scudetto.")
            lines.forEachIndexed { index, line ->
                text(line, Box(206, 206 + 14 * index, 248, 15), 12, RED, bold = true)
            }
            button(Box(299, 281, 42, 20), "Ok") { back(game) }
        }
    }

    override fun back(game: ManagerGameView) = game.show(next)
}

internal fun ManagerGameView.playoffReport(screen: ManagerFlow.PlayoffMatchReport, managers: List<CareerManager>): ManagerPage {
    val report = screen.report
    return MatchReportPage(ReportData(report.fixture, report.outcome, null, report.squads::roster, managers)) {
        arrive(screen.continueToFinalMenu())
    }
}

internal class FinalePage(private val menu: ManagerFlow.FinalMenu) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        val champion = menu.champion
        val rows = champion.finalStandings()
        val title = Box(288, 35, 331, 37)
        fill(title, GREEN)
        shade(title, BLUE)
        text("ALBO D'ORO", title, 30, YELLOW, Align.CENTER, bold = true, shadow = BLACK)
        image(game.badge(champion.clubId), Box(39, 83, 99, 132))
        text("CAMPIONE DEL", Box(174, 143, 296, 25), 24, align = Align.CENTER, bold = true, shadow = BLACK)
        text("CAMPIONATO", Box(174, 169, 296, 25), 24, align = Align.CENTER, bold = true, shadow = BLACK)
        val name = Box(174, 219, 296, 36)
        fill(name, RED)
        text(game.club(champion.clubId).name.uppercase(), name, 25, align = Align.CENTER, bold = true, shadow = BLACK)
        val shield = Box(490, 107, 111, 173)
        val outline = arrayOf(shield.x to shield.y, shield.right to shield.y, shield.right to shield.y + 99,
            (shield.x + 55) to shield.bottom, shield.x to shield.y + 99)
        polygon(YELLOW, *outline)
        polygon(GREEN, (shield.x + 4) to (shield.y + 4), (shield.x + 37) to (shield.y + 4),
            (shield.x + 37) to (shield.bottom - 26), (shield.x + 4) to (shield.y + 97))
        polygon(WHITE, (shield.x + 37) to (shield.y + 4), (shield.x + 74) to (shield.y + 4),
            (shield.x + 74) to (shield.bottom - 26), (shield.x + 55) to (shield.bottom - 5),
            (shield.x + 37) to (shield.bottom - 26))
        polygon(RED, (shield.x + 74) to (shield.y + 4), (shield.right - 4) to (shield.y + 4),
            (shield.right - 4) to (shield.y + 97), (shield.x + 74) to (shield.bottom - 26))
        rows.drop(1).take(2).forEachIndexed { index, row ->
            val x = 15 + index * 322
            bevel(Box(x, 343, 281, 67), BLUE)
            image(game.badge(row.league.clubId), Box(x + 3, 348, 44, 57))
            text("${row.rank} CLASSIFICATO", Box(x + 52, 346, 224, 23), 15, YELLOW, Align.CENTER, bold = true)
            text(game.club(row.league.clubId).name, Box(x + 52, 371, 224, 32), 18, align = Align.CENTER, bold = true)
        }
        button(Box(36, 432, 123, 28), "Classifica") { game.show(FinalStandingsPage(menu.openFinalStandings())) }
        button(Box(256, 432, 132, 28), "Prossima stagione") { game.arrive(menu.startNextSeason()) }
        button(Box(500, 432, 118, 28), "Menu principale") { back(game) }
    }

    override fun back(game: ManagerGameView) {
        menu.returnToMainMenu()
        game.show(LauncherPage)
    }
}
