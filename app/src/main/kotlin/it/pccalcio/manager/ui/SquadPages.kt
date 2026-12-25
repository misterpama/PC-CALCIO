package it.pccalcio.manager.ui

import it.pccalcio.domain.CareerSwap
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.FormationIssue
import it.pccalcio.domain.OpponentInspection
import it.pccalcio.domain.OpponentSide
import it.pccalcio.domain.SeasonPlayer
import it.pccalcio.domain.TacticalPhase
import it.pccalcio.domain.TacticalZone

internal class FormationPage(
    private val hub: CareerTurn.Hub,
    private val selection: Selection? = null,
    private val firstReserve: Int = 0,
) : ManagerPage {
    data class Selection(val playerId: Int, val pendingSwap: Boolean)

    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game, hub)
        val lineup = hub.squads.roster(hub.manager.clubId).sortedBy(SeasonPlayer::position)
        val players = lineup.associateBy(SeasonPlayer::position)
        val detail = selection?.let { choice -> lineup.firstOrNull { it.id == choice.playerId } }
        val lastReserve = lineup.lastOrNull()?.position ?: 0
        bevel(Box(8, 64, 292, 298), WHITE)
        bevel(Box(8, 361, 312, 101), WHITE)
        rosterHeading(10, 67, 288, 18)
        val reserves = Box(10, 264, 288, 15)
        fill(reserves, BLUE)
        text("ALTRI GIOCATORI CONVOCATI", reserves, 13, PALE, Align.CENTER)
        val extras = Box(10, 363, 308, 15)
        checker(extras, BLACK, BLUE)
        text("GIOCATORI NON CONVOCATI", extras, 13, SKY, Align.CENTER)
        for ((start, end, y) in listOf(Triple(1, 11, 86), Triple(12, 16, 280),
            Triple(17 + firstReserve, 21 + firstReserve, 379))) {
            (start..end).forEach { slot -> formationRow(game, Box(10, y + (slot - start) * 16, 288, 16), slot, players[slot]) }
        }
        frame(Box(299, 378, 19, 82), PAPER)
        frame(Box(300, 397, 17, 42), WORKSPACE, SHADOW)
        arrowControl(Box(300, 379, 17, 18), Direction.UP, firstReserve > 0) {
            game.show(FormationPage(hub, selection, firstReserve - 1))
        }
        arrowControl(Box(300, 440, 17, 18), Direction.DOWN, firstReserve + 21 < lastReserve) {
            game.show(FormationPage(hub, selection, firstReserve + 1))
        }
        oval(Box(328, 449, 4, 4), RED)
        text("Stranieri", Box(337, 442, 60, 18), 13, bold = true)
        fill(Box(318, 65, 309, 28), BLACK)
        text("FORMAZIONE", Box(318, 65, 309, 28), 17, align = Align.CENTER, face = Face.HEADING)
        val starters = lineup.filter { it.position in 1..11 }
        val average = starters.takeIf(List<SeasonPlayer>::isNotEmpty)?.map(SeasonPlayer::rating)?.average()?.toInt()
        squadAverage(Box(353, 100, 236, 18), average)
        fill(Box(318, 126, 309, 187), SHADOW)
        val pitch = Box(321, 127, 302, 182)
        image("tattiche.pitch", pitch)
        val starter = detail?.position?.takeIf { it in 1..11 }
        if (starter != null) {
            val matrix = hub.tactic.matrix
            val defence = matrix.position(starter, TacticalPhase.DEFENCE)
            val attack = matrix.position(starter, TacticalPhase.ATTACK)
            savedClip(pitch) {
                marker(starter, markerBox(pitch, defence.x, defence.y, false), attack = false)
                if (attack != defence) marker(starter, markerBox(pitch, attack.x, attack.y, true), attack = true)
            }
        }
        formationDetail(game, detail)
        returnButton(Box(542, 440, 73, 25)) { back(game) }
    }

    private fun RetroCanvas.formationDetail(game: ManagerGameView, player: SeasonPlayer?) {
        bevel(Box(353, 316, 246, 108), WHITE)
        val name = Box(355, 318, 242, 18)
        checker(name, BLACK, BLUE)
        player?.let { text(game.playerName(it), name.inset(2), 14, align = Align.CENTER, bold = true, ellipsize = true) }
        val values = player?.let {
            val skills = it.skills
            listOf(skills?.speed, skills?.endurance, skills?.agility, skills?.quality, it.energy, it.rating)
        }
        listOf("VELOCITA'", "RESISTENZA", "AGGRESSIVITA'", "QUALITA'", "ENERGIA", "MEDIA").forEachIndexed { index, label ->
            val y = 337 + index * 14
            fill(Box(355, y, 116, 14), BLUE)
            fill(Box(471, y, 126, 14), BLACK)
            fill(Box(355, y + 13, 242, 1), SKY)
            text(label, Box(373, y, 97, 13), 12, SKY, face = Face.POSITION)
            values?.get(index)?.let { value ->
                text(value.toString(), Box(474, y, 17, 13), 12, align = Align.CENTER, face = Face.HEADING)
                val width = value.coerceIn(0, 100)
                val red = minOf(49, width)
                if (index == 5) fill(Box(496, y + 4, width, 5), YELLOW)
                else {
                    fill(Box(496, y + 4, red, 5), RED)
                    fill(Box(496 + red, y + 4, width - red, 5), LIME)
                }
            }
        }
    }

    private fun RetroCanvas.formationRow(game: ManagerGameView, box: Box, slot: Int, player: SeasonPlayer?) {
        val picked = selection?.takeIf(Selection::pendingSwap)?.playerId
        rosterRow(game, box, slot, player, player != null && player.id == picked, hub.progress.completedMatchdays)
        if (player != null) target(box) {
            when (picked) {
                null -> game.show(FormationPage(hub, Selection(player.id, pendingSwap = true), firstReserve))
                player.id -> game.show(FormationPage(hub, firstReserve = firstReserve))
                else -> when (val swap = game.opening.career.swapPositions(hub, picked, player.id)) {
                    is CareerSwap.Accepted -> game.show(FormationPage(swap.hub, Selection(picked, pendingSwap = false), firstReserve))
                    is CareerSwap.Rejected -> game.show(OverlayPage(this@FormationPage) { canvas, _ ->
                        canvas.acknowledgement("Formazione", swap.issue.copyText()) { game.show(this@FormationPage) }
                    })
                }
            }
        }
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

internal class OpponentsPage(
    private val hub: CareerTurn.Hub,
    private val inspection: OpponentInspection,
    private val highlighted: Pair<Int, Int>? = null,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game, hub, clubTone = DARK_GREEN)
        listOf(inspection.home, inspection.away).forEachIndexed { index, side ->
            val y = 58 + index * 210
            bevel(Box(9, y, 291, 200), WHITE)
            rosterHeading(10, y + 2, 288, 18)
            side.starters.forEach { player ->
                val row = Box(10, y + 21 + (player.position - 1) * 16, 288, 16)
                rosterRow(game, row, player.position, player, highlighted == (side.clubId to player.position),
                    hub.progress.completedMatchdays, selection = 0xFF2C3C8E.toInt())
                target(row) {
                    game.show(OpponentsPage(hub, inspection.select(side.clubId, player.position), side.clubId to player.position))
                }
            }
            opponentCard(game, side, if (index == 0) 69 else 345)
        }
        val pitch = Box(321, 150, 302, 182)
        fill(Box(pitch.x - 2, pitch.y - 2, pitch.w + 4, pitch.h + 4), SHADOW)
        val selected = inspection.marker
        val side = if (selected?.clubId == inspection.home.clubId) inspection.home else inspection.away
        val zone = selected?.let { side.tactic.zone(it.player.position) }
        val reverse = side === inspection.home
        val oriented = zone?.let {
            if (reverse) TacticalZone(15 - it.x - it.width, 9 - it.y - it.height, it.width, it.height) else it
        }
        drawTacticalPitch(game, pitch, oriented?.let(::zoneBounds))
        savedClip(pitch) {
            selected?.let {
                listOf(it.pitchDefence, it.pitchAttack).forEachIndexed { index, cell ->
                    val attack = index == 1
                    if (attack && it.pitchAttack == it.pitchDefence) return@forEachIndexed
                    val box = markerBox(pitch, cell.column, cell.row, attack)
                    if (reverse) {
                        val x = box.x + box.w / 2
                        val y = box.y + box.h / 2
                        oval(Box(x - 6, y - 6, 16, 16), SHADOW)
                        oval(Box(x - 8, y - 8, 16, 16), WHITE)
                        oval(Box(x - 7, y - 7, 14, 14), BLACK)
                        if (attack) {
                            polygon(YELLOW, (x - 5) to y, x to (y - 5), x to (y - 2),
                                (x + 5) to (y - 2), (x + 5) to (y + 2), x to (y + 2), x to (y + 5))
                        } else oval(Box(x - 5, y - 5, 10, 10), 0xFFFFA620.toInt())
                    } else marker(it.player.position, box, attack, false)
                }
            }
        }
        returnButton(Box(542, 440, 73, 25)) { back(game) }
    }

    private fun RetroCanvas.opponentCard(game: ManagerGameView, side: OpponentSide, y: Int) {
        squadCard(game, Box(339, y, 268, 68), side.clubId, side.manager?.name ?: "COMPUTER", side.averageRating)
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

internal fun RetroCanvas.squadCard(game: ManagerGameView, box: Box, clubId: Int, manager: String, rating: Int?) {
    val (x, y) = box
    val crest = Box(box.right - 51, y + 1, 48, 64)
    val name = Box(x + 1, y + 1, crest.x - x - 2, 21)
    val club = name.copy(y = y + 22)
    val caption = Box(x + 1, y + 43, 106, 24)
    val meter = Box(caption.right + 5, y + 53, crest.x - caption.right - 10, 5)
    fill(box.copy(x = x + 3, y = y + 3), SHADOW)
    fill(box, BLACK)
    fill(crest, WHITE)
    crest(clubId, crest)
    text(manager, name.inset(1), 17, PALE, Align.CENTER, bold = true, ellipsize = true)
    fill(club, WHITE)
    text(game.club(clubId).name, club, 17, BLACK, Align.CENTER, bold = true)
    fill(caption, BLUE)
    text("MEDIA SQUAD.", caption.inset(5), 12, PALE, Align.CENTER, face = Face.HEADING)
    rating?.let {
        fill(meter, BLUE)
        fill(meter.copy(w = meter.w * it.coerceIn(0, 100) / 100), 0xFFFFA620.toInt())
        text(it.toString(), Box(meter.x, y + 47, 19, 15), 12, align = Align.CENTER, face = Face.SCORE, outline = BLACK)
    }
}

private fun RetroCanvas.squadAverage(box: Box, rating: Int?) {
    frame(box, WHITE, SHADOW)
    val body = box.inset(2)
    fill(body, BLACK)
    text("MEDIA SQUAD.", Box(body.x + 4, body.y, 89, body.h), 11, SKY, face = Face.HEADING)
    rating?.let {
        text(it.toString(), Box(body.x + 97, body.y, 18, body.h), 12, align = Align.CENTER, face = Face.HEADING)
        fill(Box(body.x + 126, body.y + 5, it.coerceIn(0, body.w - 127), 4), PAPER)
    }
}

internal fun FormationIssue.copyText() = when (this) {
    FormationIssue.STARTER_POSITIONS -> "La formazione titolare non e completa."
    FormationIssue.GOALKEEPER_REQUIRED -> "Il numero 1 deve essere un portiere."
    FormationIssue.GOALKEEPER_UNAVAILABLE -> "Il portiere titolare non e disponibile."
    FormationIssue.FOREIGN_LIMIT -> "Troppi giocatori stranieri in formazione."
    FormationIssue.UNAVAILABLE_SELECTION -> "Il giocatore selezionato non e disponibile."
}

internal fun RetroCanvas.readout(box: Box, label: String, value: String, color: Int = YELLOW) {
    frame(box, BLUE, WHITE)
    val labelWidth = box.w * 42 / 100
    text(label, Box(box.x + 4, box.y + 1, labelWidth - 4, box.h - 2), 12, WHITE,
        bold = true, ellipsize = true)
    text(value, Box(box.x + labelWidth, box.y + 1, box.w - labelWidth - 5, box.h - 2), 14, color, Align.RIGHT,
        face = if (value.firstOrNull()?.isDigit() == true || value.startsWith("L. ")) Face.FIGURE else Face.LABEL, ellipsize = true)
}
