package it.pccalcio.manager.ui

import it.pccalcio.domain.CareerSwap
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.FormationIssue
import it.pccalcio.domain.OpponentInspection
import it.pccalcio.domain.SeasonPlayer
import it.pccalcio.domain.TacticalZone

internal class FormationPage(
    private val hub: CareerTurn.Hub,
    private val selected: Int? = null,
    private val firstReserve: Int = 0,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game, hub)
        val lineup = hub.squads.roster(hub.manager.clubId).sortedBy(SeasonPlayer::position)
        val players = lineup.associateBy(SeasonPlayer::position)
        val detail = selected?.let { id -> lineup.firstOrNull { it.id == id } } ?: players[1]
        panel(Box(10, 67, 294, 296), "TITOLARI E RISERVE")
        rosterHeading(13, 94, 288, 18)
        (1..16).forEach { slot ->
            val y = 112 + (slot - 1) * 15 + if (slot > 11) 7 else 0
            formationRow(game, Box(13, y, 288, 15), slot, players[slot])
        }
        val extra = lineup.filter { it.position >= 17 }
        panel(Box(10, 364, 314, 101), "ROSA")
        repeat(4) { index ->
            val player = extra.getOrNull(firstReserve + index)
            formationRow(game, Box(13, 391 + index * 17, 282, 17), firstReserve + index + 17, player)
        }
        button(Box(298, 391, 20, 28), "^", firstReserve > 0) { game.show(FormationPage(hub, selected, firstReserve - 1)) }
        button(Box(298, 427, 20, 28), "v", firstReserve + 4 < extra.size) {
            game.show(FormationPage(hub, selected, firstReserve + 1))
        }
        fill(Box(318, 65, 309, 28), BLACK)
        text("FORMAZIONE", Box(318, 65, 309, 28), 22, align = Align.CENTER, bold = true)
        val starters = lineup.filter { it.position in 1..11 }
        val average = starters.takeIf(List<SeasonPlayer>::isNotEmpty)?.map(SeasonPlayer::rating)?.average()?.toInt()
        readout(Box(353, 100, 236, 18), "MEDIA SQUADRA", average?.toString().orEmpty())
        drawField()
        panel(Box(353, 316, 246, 108), detail?.let(game::playerName).orEmpty())
        detail?.let {
            rosterHeading(358, 346, 236, 19)
            rosterRow(game, Box(358, 368, 236, 19), it.position, it, true)
            val status = listOfNotNull(
                "Portiere".takeIf { _ -> it.goalkeeper },
                "Straniero".takeIf { _ -> it.foreign },
                "Non disponibile".takeIf { _ -> it.absence != null },
            ).joinToString("    ")
            text(status, Box(358, 392, 236, 25), 12, YELLOW, Align.CENTER)
        }
        returnButton { back(game) }
    }

    private fun RetroCanvas.formationRow(game: ManagerGameView, box: Box, slot: Int, player: SeasonPlayer?) {
        rosterRow(game, box, slot, player, player != null && player.id == selected)
        if (player != null) target(box) {
            if (selected == null || selected == player.id) {
                game.show(FormationPage(hub, player.id.takeUnless { it == selected }, firstReserve))
            } else when (val swap = game.opening.career.swapPositions(hub, selected, player.id)) {
                is CareerSwap.Accepted -> game.show(FormationPage(swap.hub, selected = selected, firstReserve = firstReserve))
                is CareerSwap.Rejected -> game.show(OverlayPage(this@FormationPage) { canvas, _ ->
                    canvas.acknowledgement("Formazione", swap.issue.copyText()) { game.show(this@FormationPage) }
                })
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
        banner(game, hub)
        listOf(inspection.home, inspection.away).forEachIndexed { index, side ->
            val y = 60 + index * 209
            panel(Box(8, y, 294, 201), game.club(side.clubId).name)
            rosterHeading(11, y + 25, 288, 12)
            side.starters.forEach { player ->
                val row = Box(11, y + 36 + (player.position - 1) * 14, 288, 14)
                rosterRow(game, row, player.position, player, highlighted == (side.clubId to player.position))
                target(row) {
                    game.show(OpponentsPage(hub, inspection.select(side.clubId, player.position), side.clubId to player.position))
                }
            }
            val cy = if (index == 0) 69 else 352
            image(game.badge(side.clubId), Box(325, cy, 48, 64))
            text(side.manager?.name ?: game.club(side.clubId).name, Box(382, cy, 233, 26), 17, BLACK, Align.CENTER, bold = true)
            readout(Box(377, cy + 30, 236, 20), "MEDIA SQUADRA", side.averageRating?.toString().orEmpty())
        }
        val pitch = Box(321, 150, 302, 182)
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
                val positions = listOf(it.pitchDefence, it.pitchAttack)
                positions.distinct().forEachIndexed { index, cell ->
                    val attack = index == 1
                    val box = markerBox(cell.column.coerceIn(0, 14), cell.row.coerceIn(0, 8), attack)
                    marker(it.player.position, box, attack, reverse)
                }
            }
        }
        returnButton { back(game) }
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

private fun RetroCanvas.drawField() {
    frame(Box(318, 126, 309, 187), SHADOW)
    savedClip(Box(321, 129, 302, 181)) {
        image("tattiche.pitch", Box(321, 129, 302, 181))
    }
}

internal fun FormationIssue.copyText() = when (this) {
    FormationIssue.STARTER_POSITIONS -> "La formazione titolare non e completa."
    FormationIssue.GOALKEEPER_REQUIRED -> "Il numero 1 deve essere un portiere."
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
