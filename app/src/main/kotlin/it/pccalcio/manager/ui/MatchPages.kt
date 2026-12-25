package it.pccalcio.manager.ui

import it.pccalcio.domain.Card
import it.pccalcio.domain.CareerManager
import it.pccalcio.domain.CareerPlay
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.LeagueFixture
import it.pccalcio.domain.ManagerFlow
import it.pccalcio.domain.MatchGate
import it.pccalcio.domain.MatchGateRules
import it.pccalcio.domain.MatchInput
import it.pccalcio.domain.MatchOutcome
import it.pccalcio.domain.SeasonPlayer
import it.pccalcio.domain.Side
import it.pccalcio.manager.R
import java.util.Locale

private const val REPORT_BASE = 0xFF869E8A.toInt()
private const val REPORT_LOWER = 0xFFB2C7B6.toInt()
private const val REPORT_TEAM = 0xFF2C3C8E.toInt()

internal fun ManagerGameView.startMatch(hub: CareerTurn.Hub) = finishPreflight(hub, opening.career.play(hub))

private fun ManagerGameView.finishPreflight(hub: CareerTurn.Hub, play: CareerPlay) {
    val home = HubPage(flow.showHub(hub))
    when (play) {
        is CareerPlay.Invalid -> show(OverlayPage(home) { ui, _ ->
            ui.acknowledgement("Formazione", play.issue.copyText()) { show(home) }
        })
        is CareerPlay.ConfirmDefections -> show(OverlayPage(home) { ui, _ ->
            with(ui) {
                modal(Box(160, 162, 320, 155), "PC Calcio - Formazione")
                text("Attenzione !! Ci sono delle defezioni nell'undici iniziale.", Box(188, 196, 280, 18), 13, RED)
                text("Vuoi continuare?", Box(188, 210, 270, 18), 13, BLACK)
                text("NOTA: Se continui, i giocatori indisponibili NON", Box(188, 238, 270, 18), 13, SHADOW)
                text("appariranno nella partita.", Box(188, 252, 270, 18), 13, SHADOW)
                button(Box(179, 288, 58, 20), "No") { show(home) }
                button(Box(403, 288, 58, 20), "Si") { finishPreflight(hub, opening.career.confirmDefections(play)) }
            }
        })
        is CareerPlay.Handoff -> arrive(flow.continueAfter(play))
        is CareerPlay.Report -> {
            val model = ReportData(play.fixture, play.outcome, play.gate, hub.squads::roster,
                hub.participants.map { it.manager })
            show(MatchLineupsPage(hub, hub.visibleStarters(play.lineups)) {
                show(MatchReportPage(model) { arrive(flow.continueAfter(play), hub) })
            })
        }
        is CareerPlay.PlayoffResult -> {
            show(MatchLineupsPage(hub, hub.visibleStarters(hub.squads.matchInput(play.report.fixture))) {
                arrive(flow.showPlayoffResult(play), hub)
            })
        }
    }
}

private fun CareerTurn.Hub.visibleStarters(input: MatchInput) = listOf(input.home, input.away).map { side ->
    val players = squads.roster(side.teamId).associateBy(SeasonPlayer::id)
    side.teamId to side.players.filter { it.available && it.position in 1..11 }.sortedBy { it.position }
        .map { players.getValue(it.id).copy(position = it.position) }
}

private class MatchLineupsPage(
    private val hub: CareerTurn.Hub,
    private val lineups: List<Pair<Int, List<SeasonPlayer>>>,
    private val confirm: () -> Unit,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        fill(Box(0, 0, 640, 480), BLACK)
        managerGoldTitle(Box(167, 3, 306, 61), 55)
        text(if (hub.isPlayoff) "Campo Neutro" else game.club(hub.fixture.homeId).stadium,
            Box(190, 153, 260, 27), 17, align = Align.CENTER, bold = true)
        lineups.forEachIndexed { index, (club, players) ->
            val home = index == 0
            val crest = Box(if (home) 24 else 568, 92, 48, 65)
            fill(crest, WHITE)
            crest(club, crest)
            val coach = Box(if (home) 72 else 388, 123, 180, 34)
            fill(coach, 0xFF211603.toInt())
            shade(coach, 0xFF4B3009.toInt())
            val name = game.club(club).coach.ifBlank {
                hub.participants.firstOrNull { it.manager.clubId == club }?.manager?.name ?: game.club(club).name
            }
            text(name, coach.inset(2), 17, PAPER, Align.CENTER, bold = true, ellipsize = true)
            players.forEach { player ->
                val y = 183 + (player.position - 1) * 26
                text(player.position.toString(), Box(if (home) 52 else 562, y, 25, 16), 14,
                    WORKSPACE, if (home) Align.RIGHT else Align.LEFT, face = Face.TURN)
                text(game.playerName(player), Box(if (home) 92 else 344, y, 203, 18), 17,
                    align = if (home) Align.LEFT else Align.RIGHT, bold = true, ellipsize = true)
            }
        }
        footerControl(Box(271, 440, 98, 30), "Continua", FooterIcon.FORWARD, activate = confirm)
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

internal data class ReportData(
    val fixture: LeagueFixture, val outcome: MatchOutcome, val gate: MatchGate?, val roster: (Int) -> List<SeasonPlayer>,
    val managers: List<CareerManager>, val reportedCapacity: Int? = null,
)

internal class MatchReportPage(
    private val data: ReportData,
    private val offsets: List<Int> = List(4) { 0 },
    private val proceed: () -> Unit,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        val playoff = data.fixture.matchday > 34
        val heading = Box(2, 11, 636, 24)
        fill(heading, FIELD_GREEN)
        fill(heading.copy(h = 1), LIME)
        text(if (playoff) "FINE DELLA PARTITA  (Spareggio)" else "FINE DELLA PARTITA",
            heading, 17, align = Align.CENTER, face = Face.HEADING, shadow = DARK_GREEN)
        frame(Box(1, 45, 638, 94), REPORT_BASE)
        fill(Box(2, 46, 636, 1), REPORT_LOWER)
        fill(Box(2, 129, 636, 1), BLACK)
        fill(Box(2, 130, 636, 8), WORKSPACE)
        statistics(game)
        listOf(data.fixture.homeId, data.fixture.awayId).forEachIndexed { index, club ->
            val x = 1 + index * 320
            val left = index == 0
            frame(Box(x, 140, 318, 286), REPORT_BASE)
            fill(Box(x + 1, 377, 316, 1), PAPER)
            fill(Box(x + 1, 378, 316, 47), REPORT_LOWER)
            fill(Box(x, 207, 318, 1), BLACK)
            clubBanner(game, club, left)
            val roster = data.roster(club).associateBy(SeasonPlayer::id)
            val goals = data.outcome.goals.filter { it.side == if (left) Side.HOME else Side.AWAY }
                .map { Event(roster[it.playerId]?.let(game::playerName).orEmpty(), it.minute) }
            val cards = data.outcome.bookings.filter { it.teamId == club }
                .map { Event(roster[it.playerId]?.let(game::playerName).orEmpty(), it.minute, it.card) }
            events(game, if (left) 7 else 474, 159, cards, if (left) 0 else 3, "Cartellini")
            events(game, if (left) 173 else 328, 140, goals, if (left) 1 else 2, "Reti")
        }
        fill(Box(1, 426, 638, 1), WHITE)
        leagueWordmark(52, 448)
        footerControl(Box(542, 440, 74, 30), "Continua", FooterIcon.FORWARD, activate = proceed)
    }

    private fun RetroCanvas.statistics(game: ManagerGameView) {
        val club = game.club(data.fixture.homeId)
        val gate = data.gate
        fun spectators(value: Int) = "${formatNumber(value)} spettatori"
        val playoff = data.fixture.matchday > 34
        reportField(Box(19, 55, 280, 17), 80, "STADIO", if (playoff) "Campo neutro" else club.stadium)
        reportField(Box(19, 77, 280, 17), 80, "PUBBLICO", spectators(data.reportedCapacity ?: club.capacity))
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
        frame(caption, if (box.y == 99) PALE else SKY)
        if (box.y == 77) shade(caption.inset(1), PALE)
        text(label, Box(caption.x + 6, caption.y, caption.w - 9, caption.h), 11, BLACK, face = Face.TILE)
        text(value, Box(caption.right + 4, box.y, box.w - width - 7, box.h), 12, BLACK,
            face = if (label == "STADIO") Face.POSITION else Face.FIGURE, ellipsize = true)
    }

    private fun RetroCanvas.clubBanner(game: ManagerGameView, club: Int, home: Boolean) {
        val crest = Box(if (home) 2 else 588, 141, 48, 65)
        fill(crest, WHITE)
        crest(club, crest)
        val team = Box(if (home) 52 else 374, 141, 214, 22)
        fill(team, REPORT_TEAM)
        val align = if (home) Align.LEFT else Align.RIGHT
        text(game.club(club).name.uppercase(), team.inset(3), 19, PALE, align, bold = true, shadow = BLACK)
        val number = team.copy(y = 163, h = 20)
        fill(number, BLACK)
        val index = data.managers.indexOfFirst { it.clubId == club }
        val manager = data.managers.getOrNull(index)
        if (manager != null) text("PLAYER ${index + 1}", number.inset(3), 13, PALE, align, bold = true)
        val identity = Box(if (home) 52 else 322, 183, 266, 24)
        checker(identity, REPORT_TEAM, 0xFF0000FF.toInt())
        text(manager?.name ?: "COMPUTER", identity.inset(1), 16, align = Align.CENTER, bold = true,
            shadow = BLACK, ellipsize = true)
        val score = Box(if (home) 272 else 327, 146, 41, 31)
        fill(Box(score.x - 5, 141, 51, 41), WORKSPACE)
        frame(Box(score.x - 3, 143, 47, 37), BLACK, PAPER)
        checker(score, BLACK, RED)
        text("${if (home) data.outcome.score.home else data.outcome.score.away}", score, 20,
            align = Align.CENTER, face = Face.SCORE, shadow = BLACK)
    }

    private fun RetroCanvas.events(game: ManagerGameView, x: Int, width: Int, rows: List<Event>, column: Int, title: String) {
        fill(Box(x + 2, 234, width, 126), DARK_GREEN)
        fill(Box(x, 232, width, 126), BLACK)
        val names = width - 49
        val minutes = x + names
        val scroll = minutes + 32
        val top = offsets[column]
        val cards = column == 0 || column == 3
        val color = if (cards) REPORT_TEAM else DARK_GREEN
        fill(Box(x + 1, 233, names - 1, 16), color)
        checker(Box(minutes + 1, 233, 31, 16), color, if (cards) SKY else FIELD_GREEN)
        text(title, Box(x + 34, 233, names - 35, 16), 14, align = Align.CENTER, bold = true, shadow = BLACK)
        text("min.", Box(minutes + 1, 233, 31, 16), 12, align = Align.CENTER, bold = true, shadow = BLACK)
        if (cards) {
            polygon(YELLOW, (x + 3) to 228, (x + 14) to 223, (x + 21) to 241, (x + 10) to 246)
            polygon(RED, (x + 23) to 223, (x + 34) to 227, (x + 28) to 245, (x + 17) to 241)
        } else football(Box(x + 3, 222, 24, 24))
        arrowControl(Box(scroll + 1, 233, 15, 16), Direction.UP, top > 0) { shift(game, column, -1) }
        arrowControl(Box(scroll + 1, 341, 15, 16), Direction.DOWN, top + 9 < rows.size) { shift(game, column, 1) }
        repeat(9) { index ->
            val y = 250 + index * 12
            fill(Box(x + 1, y, names - 1, 11), PAPER)
            fill(Box(minutes + 1, y, 31, 11), WHITE)
            rows.getOrNull(top + index)?.let { event ->
                event.card?.let { card ->
                    if (card == Card.DOUBLE_YELLOW) frame(Box(x + 3, y + 1, 7, 9), YELLOW)
                    frame(Box(x + if (card == Card.DOUBLE_YELLOW) 11 else 7, y + 1, 7, 9),
                        if (card == Card.RED) RED else YELLOW)
                }
                val inset = if (event.card == null) 3 else 18
                text(event.name, Box(x + inset, y, names - inset - 2, 11), 11, BLACK,
                    face = Face.POSITION, ellipsize = true)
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
        with(ui) {
            val box = if (penalties == null) Box(224, 183, 192, 113) else Box(176, 169, 288, 141)
            modal(box, "Spareggio")
            val lines = if (penalties == null) listOf("Fine dello Spareggio.", "$name ha vinto lo scudetto.")
            else listOf("Fine dei tempi supplementari,", "le squadre hanno pareggiato la serie dei rigori",
                "ha vinto $name per ${maxOf(penalties.home, penalties.away)} a ${minOf(penalties.home, penalties.away)},",
                "conquistando lo scudetto.")
            val left = box.x + if (penalties == null) 23 else 30
            lines.forEachIndexed { index, line ->
                text(line, Box(left, box.y + 37 + 14 * index, box.right - left - 9, 17), 13, RED, ellipsize = true)
            }
            button(Box(299, box.bottom - 29, 42, 20), "Ok") { back(game) }
        }
    }

    override fun back(game: ManagerGameView) = game.show(next)
}

internal fun ManagerGameView.playoffReport(screen: ManagerFlow.PlayoffMatchReport, lastTurn: CareerTurn.Hub?): ManagerPage {
    val report = screen.report
    val hub = checkNotNull(lastTurn)
    val fixture = report.fixture
    val managers = hub.participants.map { it.manager }
    val venue = if (hub.manager.clubId == fixture.homeId) {
        checkNotNull(hub.finance).venue
    } else {
        // A managed first finalist receives the handoff before kickoff. Unmanaged clubs never edit their prices.
        check(managers.none { it.clubId == fixture.homeId })
        openingVenue(fixture.homeId)
    }
    val rank = hub.progress.standings().first { it.clubId == fixture.homeId }.rank - 1
    val gate = MatchGateRules.calculate(fixture, rank, venue)
    return MatchReportPage(ReportData(fixture, report.outcome, gate, report.squads::roster, managers, venue.capacity)) {
        arrive(screen.continueToFinalMenu(), lastTurn)
    }
}

private val championshipCaptions = listOf(
    "A.C." to "MILAN", "JUVENTUS" to "TORINO", "SAMPDORIA" to "U.C.", "S.S." to "LAZIO",
    "PARMA" to "A.C.", "S.S.C." to "NAPOLI", "A.S." to "ROMA", "TORINO" to "CALCIO",
    "FOGGIA" to "CALCIO", "CREMONESE" to "U.S.", "GENOA" to "1893", "CAGLIARI" to "CALCIO",
    "INTER MILANO" to "F.C.", "REGGIANA" to "A.C.", "A.C." to "FIORENTINA", "A.S." to "BARI",
    "BRESCIA" to "CALCIO", "PADOVA" to "CALCIO",
)

internal class FinalePage(private val menu: ManagerFlow.FinalMenu, private val lastTurn: CareerTurn.Hub?) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        val champion = menu.champion
        val rows = champion.finalStandings()
        val title = Box(288, 35, 331, 37)
        val winnerGreen = 0xFF419600.toInt()
        checker(title, winnerGreen, 0xFF0000F7.toInt())
        text("ALBO D'ORO", title, 28, YELLOW, Align.CENTER, face = Face.HEADING, shadow = BLACK)
        val ribbon = Box(65, 23, 190, 310)
        drawable(game.illustration(R.drawable.manager_finale_ribbon), ribbon)
        val stripe = game.illustration(R.drawable.manager_finale_ribbon_stripe)
        stripe.setTint(if (champion.clubId == 3) 0xFF24A3DF.toInt() else 0xFF232321.toInt())
        drawable(stripe, ribbon)
        crest(champion.clubId, Box(39, 83, 99, 132))
        text("CAMPIONE DEL", Box(174, 143, 296, 25), 25, align = Align.CENTER, face = Face.HEADING)
        text("CAMPIONATO", Box(174, 165, 296, 25), 25, align = Align.CENTER, face = Face.HEADING)
        val (first, second) = championshipCaptions[champion.clubId]
        listOf(first, second).forEachIndexed { index, caption ->
            val label = Box(174, 219 + 44 * index, 296, 28)
            fill(label, RED)
            text(caption, label.inset(2), 25, align = Align.CENTER, face = Face.HEADING, shadow = BLACK)
        }
        scudetto(winnerGreen)
        rows.drop(1).take(2).forEachIndexed { index, row ->
            val x = 15 + index * 322
            fill(Box(x + 2, 346, 281, 67), winnerGreen)
            fill(Box(x, 343, 281, 67), WHITE)
            checker(Box(x + 52, 345, 227, 21), SKY, PALE)
            checker(Box(x + 52, 367, 227, 42), SKY, 0xFF0000F7.toInt())
            crest(row.league.clubId, Box(x + 3, 348, 44, 57))
            text("${row.rank}\u00ba CLASSIFICATO", Box(x + 52, 345, 224, 21), 18, BLACK, Align.CENTER, bold = true)
            text(game.club(row.league.clubId).name, Box(x + 52, 371, 224, 32), 20, align = Align.CENTER, bold = true, shadow = BLACK)
        }
        footerControl(Box(36, 432, 123, 28), "Classifica", FooterIcon.NEWS) {
            game.show(FinalStandingsPage(this@FinalePage, menu.openFinalStandings(), lastTurn))
        }
        footerControl(Box(256, 432, 132, 28), "Prossima stagione", FooterIcon.PLAY) { game.arrive(menu.startNextSeason()) }
        footerControl(Box(500, 432, 118, 28), "Menu principale", FooterIcon.MENU) { back(game) }
    }

    private fun RetroCanvas.scudetto(green: Int) {
        val outline = arrayOf(476 to 116, 609 to 116, 609 to 182, 601 to 225, 582 to 264,
            566 to 286, 544 to 301, 520 to 287, 499 to 264, 482 to 224, 476 to 181)
        polygon(SHADOW, *outline.map { (x, y) -> x + 7 to y + 6 }.toTypedArray())
        polygon(0xFFE5AD12.toInt(), *outline)
        polygon(green, 480 to 120, 520 to 120, 520 to 281, 503 to 261, 486 to 223, 480 to 181)
        polygon(WHITE, 520 to 120, 565 to 120, 565 to 282, 544 to 296, 520 to 281)
        polygon(RED, 565 to 120, 605 to 120, 605 to 182, 597 to 224, 578 to 262, 565 to 282)
        line(478, 117, 607, 117, YELLOW)
    }

    override fun back(game: ManagerGameView) {
        menu.returnToMainMenu()
        game.show(LauncherPage)
    }
}
