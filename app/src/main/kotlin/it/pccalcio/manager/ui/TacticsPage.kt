package it.pccalcio.manager.ui

import it.pccalcio.domain.CareerTactics
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.AbsenceCause
import it.pccalcio.domain.PlayerRole
import it.pccalcio.domain.SeasonPlayer
import it.pccalcio.domain.TacticArchiveEntry
import it.pccalcio.domain.TacticArchiveWrite
import it.pccalcio.domain.TacticEditor
import it.pccalcio.domain.TacticPreset
import it.pccalcio.domain.TacticalCorner
import it.pccalcio.domain.TacticalPhase
import it.pccalcio.domain.TacticalZone
import it.pccalcio.domain.TrainingArea
import it.pccalcio.manager.R
import java.io.IOException
import kotlin.math.floor

internal class TacticsPage(
    private val hub: CareerTurn.Hub,
    private val session: CareerTactics,
) : ManagerPage {
    private val editor get() = session.editor

    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        val art = game.tacticsArt
        val selected = editor.selectedStarter
        banner(game, hub)
        val players = hub.squads.roster(hub.manager.clubId).associateBy(SeasonPlayer::position)
        val ratings = (1..11).mapNotNull { players[it]?.rating }
        squadCard(game, art.box("managerCard"), hub.manager.clubId, hub.manager.name,
            ratings.takeIf { it.isNotEmpty() }?.average()?.toInt())
        val roster = art.box("roster")
        bevel(roster, WHITE)
        rosterHeading(roster.x + 2, roster.y + 2, roster.w - 4, 19)
        (1..11).forEach { slot ->
            val row = Box(roster.x + 2, roster.y + 21 + (slot - 1) * 16, roster.w - 4, 16)
            rosterRow(game, row, slot, players[slot], selected == slot, hub.progress.completedMatchdays)
            if (players[slot] != null) target(row) { edit(game) { selectStarter(slot) } }
        }
        drawTraining(game)
        frame(art.box("tacticsPanel"), SHADOW)
        shade(Box(312, 141, 321, 205), WORKSPACE)
        fill(art.box("tacticsHeading"), BLACK)
        text("TATTICHE", art.box("tacticsHeading"), 20, align = Align.CENTER, face = Face.HEADING)
        TacticPreset.entries.forEach { preset ->
            val key = "preset${preset.label.replace("-", "")}"
            button(art.box(key), preset.label, hit = art.hit(key)) { edit(game) { choosePreset(preset) } }
        }
        val title = art.box("tacticTitle")
        frame(title, BLUE)
        text(editor.current.name, title, 13, YELLOW, Align.CENTER, bold = true)
        drawPitch(game)
        TacticalPhase.entries.forEach { phase ->
            val defence = phase == TacticalPhase.DEFENCE
            val key = if (defence) "defensePosition" else "attackPosition"
            val phaseBox = art.box(key)
            frame(phaseBox, if (selected != null && phase == editor.phase) SKY else SHADOW, WORKSPACE)
            shade(phaseBox.inset(1), BLUE)
            image("tattiche.mode.${if (defence) "defense" else "attack"}.icon", Box(phaseBox.x + 5, phaseBox.y + 4, 19, 19))
            text("Posizione di", Box(phaseBox.x + 24, phaseBox.y + 1, phaseBox.w - 27, 13), 10, YELLOW, Align.CENTER,
                face = Face.POSITION)
            text(if (defence) "DIFESA" else "ATTACCO", Box(phaseBox.x + 24, phaseBox.y + 13, phaseBox.w - 27, 12),
                10, align = Align.CENTER, face = Face.POSITION)
            target(art.hit(key)) {
                edit(game) { selectPhase(phase).let { if (it.selectedStarter == null) it.selectStarter(1) else it } }
            }
        }
        tacticControl(art, "cancel", "tattiche.control.902", "Annulla") {
            if (selected != null) edit(game) { cancelPositioningChanges() }
            else game.show(OverlayPage(this@TacticsPage) { canvas, _ ->
                canvas.confirmation("Tattiche", "Annullare le modifiche alla tattica?",
                    no = { game.show(this@TacticsPage) }, yes = { edit(game) { confirmCancelChanges() } })
            })
        }
        tacticControl(art, "finish", "tattiche.control.902", "Termina", selected != null) {
            edit(game) { finishSelection() }
        }
        tacticControl(art, "saveTactic", "tattiche.save", "Memorizza", icon = true) { save(game) }
        tacticControl(art, "loadTactic", "tattiche.load", "Carica", icon = true) {
            game.show(TacticLoadPage(this@TacticsPage, game.tacticsArchive.entries()))
        }
        tacticControl(art, "return", "tattiche.control.900", "Ritorna", icon = true) { back(game) }
    }

    private fun RetroCanvas.tacticControl(
        art: LogicalArt, key: String, id: String, label: String, enabled: Boolean = true, icon: Boolean = false,
        click: () -> Unit,
    ) {
        val b = art.box(key)
        val inset = if (icon) 23 else 3
        spriteControl(b, art.hit(key), "$id.primary", "$id.alternate", label,
            Box(b.x + inset, b.y + 1, b.w - inset - 4, b.h - 4), enabled, accentInitial = true, click = click)
    }

    private fun RetroCanvas.drawTraining(game: ManagerGameView) {
        val art = game.tacticsArt
        val focus = editor.training
        bevel(art.box("training"), WHITE)
        drawable(game.illustration(R.drawable.manager_training_scene), Box(9, 355, 35, 34))
        football(Box(20, 369, 14, 14))
        checker(Box(45, 355, 251, 17), BLUE, 0xFF0000FF.toInt())
        text("Allenamento specifico", Box(45, 355, 251, 16), 13, align = Align.CENTER, bold = true, shadow = BLUE)
        frame(Box(45, 373, 252, 17), BLUE)
        val total = (focus.defence + focus.midfield + focus.attack) * 233 / 75
        fill(Box(47, 375, total, 13), 0xFFF00000.toInt())
        football(Box(41 + total, 374, 15, 15))
        frame(Box(8, 391, 290, 60), PAPER)
        shade(Box(107, 394, 101, 56), WORKSPACE)
        val columns = listOf(
            TrainingColumn(TrainingArea.DEFENCE, "Defense", "DIFENSORE", focus.defence, 10, 97, 37),
            TrainingColumn(TrainingArea.MIDFIELD, "Midfield", "MEDIANO", focus.midfield, 107, 101, 132),
            TrainingColumn(TrainingArea.ATTACK, "Attack", "ATTACCANTE", focus.attack, 208, 89, 222),
        )
        columns.forEach { column ->
            val label = Box(column.x, 451, column.width, 16)
            fill(label, SKY)
            if (column.area == TrainingArea.MIDFIELD) shade(label, BLUE)
            text(column.label, label, 12, align = Align.CENTER, face = Face.ROLE, shadow = BLACK)
            val meter = Box(column.meterX, 397, 17, 52)
            frame(meter, BLUE)
            val height = 23 + column.value - 25
            val y = meter.bottom - 1 - height
            fill(Box(meter.x + 2, y, meter.w - 4, height), YELLOW)
            football(Box(meter.x - 1, y - 10, 19, 19))
            listOf(1 to "Increase", -1 to "Decrease").forEach { (direction, suffix) ->
                val id = "training${column.key}$suffix"
                val sprite = "control.arrow.${if (direction > 0) "up" else "down"}"
                spriteControl(art.box(id), art.hit(id), "$sprite.normal", "$sprite.alternate", "", art.box(id),
                    enabled = focus.adjust(column.area, direction) != focus, maskDisabled = false) {
                    edit(game) { adjustTraining(column.area, direction) }
                }
            }
        }
    }

    private fun RetroCanvas.drawPitch(game: ManagerGameView) {
        val pitch = game.tacticsArt.box("pitch")
        val matrix = editor.current.matrix
        val starter = editor.selectedStarter
        val zone = starter?.let(matrix::zone)
        drawTacticalPitch(game, pitch, zone?.let { zoneBounds(it) })
        savedClip(pitch) {
            if (starter != null) drag(pitch) { x, y ->
                if (pitch.contains(x, y)) {
                    val (column, row) = pitchCell(x, y)
                    edit(game) { moveSelectedTo(column, row) }
                }
            }
            val phases = TacticalPhase.entries.sortedBy { it == editor.phase }
            val slots = if (starter == null) (1..11).toList() else listOf(starter)
            slots.forEach { slot ->
                phases.forEach { phase ->
                    val position = matrix.position(slot, phase)
                    val attack = phase == TacticalPhase.ATTACK
                    val marker = markerBox(pitch, position.x, position.y, attack)
                    marker(slot, marker, attack)
                    if (starter == null || phase == editor.phase) drag(marker) { x, y ->
                        if (pitch.contains(x, y)) {
                            val (column, row) = pitchCell(x, y)
                            edit(game) {
                                val picked = selectStarter(slot).selectPhase(phase)
                                if (column == position.x && row == position.y) picked else picked.moveSelectedTo(column, row)
                            }
                        }
                    }
                }
            }
        }
        if (zone != null) drawZone(game, zone)
    }

    private fun RetroCanvas.drawZone(game: ManagerGameView, zone: TacticalZone) {
        val left = gridTile(zone.x, zone.y)
        val right = gridTile(zone.x + zone.width - 1, zone.y + zone.height - 1)
        val handles = listOf(
            Box(left.x - 10, left.y - 10, 10, 10), Box(right.right, left.y - 10, 10, 10),
            Box(left.x - 10, right.bottom, 10, 10), Box(right.right, right.bottom, 10, 10),
        )
        handles.zip(TacticalCorner.entries).forEach { (box, corner) ->
            frame(box, BLUE, WHITE)
            for (i in 2..7) {
                val y = if (corner == TacticalCorner.TOP_LEFT || corner == TacticalCorner.BOTTOM_RIGHT) 9 - i else i
                fill(Box(box.x + i, box.y + y, 1, 1), WHITE)
            }
            drag(box) { x, y ->
                val (column, row) = pitchCell(x, y)
                edit(game) { resizeSelectedZone(corner, column, row) }
            }
        }
    }

    private fun save(game: ManagerGameView, overwrite: Boolean = false) {
        val name = editor.current.name
        try {
            when (game.tacticsArchive.save(session.draftForArchive(), overwrite)) {
                is TacticArchiveWrite.Saved -> message(game, "La tattica $name \u00e8 stata memorizzata.", name)
                is TacticArchiveWrite.ConfirmOverwrite -> game.show(OverlayPage(this) { ui, _ ->
                    ui.modal(Box(208, 148, 224, 184), "MEMORIZZAZIONE TATTICA", titleScale = 1.12f)
                    ui.text("ATTENZIONE! La tattica", Box(238, 186, 181, 16), 11, BLACK, face = Face.POSITION,
                        emphasis = 0..10)
                    ui.text(name, Box(238, 200, 181, 16), 11, DARK_GREEN, face = Face.POSITION, ellipsize = true)
                    ui.text("esiste gi\u00e0.", Box(238, 214, 181, 16), 11, BLACK, face = Face.POSITION)
                    ui.text("Seleziona:", Box(238, 242, 181, 16), 11, BLACK, face = Face.POSITION)
                    ui.text("\u00b7 SI Per sovrascrivere la tattica", Box(238, 256, 181, 16), 11, BLACK,
                        face = Face.POSITION, emphasis = 2..3)
                    ui.text("\u00b7 NO Per cancellare la operazione", Box(238, 270, 181, 16), 11, BLACK,
                        face = Face.POSITION, emphasis = 2..3)
                    ui.dialogAction(Box(227, 302, 60, 22), "No") { game.show(this) }
                    ui.dialogAction(Box(355, 302, 60, 22), "S\u00ec", primary = true) { save(game, overwrite = true) }
                })
                TacticArchiveWrite.Full -> message(game, "Archivio tattiche pieno.")
            }
        } catch (_: IOException) {
            message(game, "Impossibile memorizzare la tattica.")
        }
    }

    private fun message(game: ManagerGameView, message: String, name: String? = null) = game.show(OverlayPage(this) { ui, _ ->
        ui.modal(Box(176, 191, 289, 101), "PC Calcio v1.0")
        ui.text(message, Box(190, 223, 260, 24), 11, BLACK, Align.CENTER, face = Face.POSITION,
            emphasis = name?.let { message.indexOf(it) until message.indexOf(it) + it.length }, emphasisColor = DARK_GREEN)
        ui.dialogAction(Box(299, 260, 44, 22), "Ok") { game.show(this) }
    })

    private fun edit(game: ManagerGameView, change: TacticEditor.() -> TacticEditor) =
        game.show(TacticsPage(hub, session.edit(change)))

    override fun back(game: ManagerGameView) = game.hub(game.opening.career.leaveTactics(session))

    private data class TrainingColumn(
        val area: TrainingArea, val key: String, val label: String, val value: Int, val x: Int, val width: Int, val meterX: Int,
    )

    private class TacticLoadPage(
        private val parent: TacticsPage,
        private val entries: List<TacticArchiveEntry>,
        private val first: Int = 0,
        private val selected: Int? = null,
    ) : ManagerPage {
        override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
            parent.draw(ui, game)
            targets.clear()
            val dialog = Box(137, 86, 369, 308)
            fill(dialog.copy(x = dialog.x + 4, y = dialog.y + 4), BLACK)
            bevel(dialog)
            val title = Box(144, 92, 355, 22)
            checker(title, BLACK, SKY)
            text("CARICAMENTO TATTICA", title, 20, align = Align.CENTER, face = Face.LABEL, shadow = BLACK, scaleX = 1.12f)
            frame(Box(148, 121, 344, 216), SHADOW)
            for ((label, box) in listOf("NOME" to Box(171, 125, 153, 17), "GIOCATORE" to Box(355, 125, 97, 17))) {
                fill(box.copy(x = box.x + 2, y = box.y + 2), BLACK)
                fill(box, BLUE)
                text(label, box, 13, align = Align.CENTER, bold = true)
            }
            repeat(10) { row ->
                val index = first + row
                val entry = entries[index]
                val entryBox = Box(151, 149 + row * 18, 312, 18)
                frame(entryBox, if (index == selected) PALE else WHITE)
                fill(Box(344, entryBox.y, 1, 18), BLACK)
                if (entry is TacticArchiveEntry.Saved) {
                    text(entry.tactic.tactic.name, Box(151, entryBox.y, 192, 18), 12, BLACK, Align.CENTER, bold = true)
                    text(entry.tactic.managerName, Box(345, entryBox.y, 118, 18), 12, BLACK, Align.CENTER)
                    target(entryBox) { game.show(TacticLoadPage(parent, entries, first, index)) }
                }
            }
            val last = (entries.size - 10).coerceAtLeast(0)
            frame(Box(467, 165, 19, 147), PAPER)
            arrowControl(Box(467, 149, 19, 18), Direction.UP, first > 0, alwaysShowArrow = true) {
                game.show(TacticLoadPage(parent, entries, (first - 10).coerceAtLeast(0), selected))
            }
            arrowControl(Box(467, 311, 19, 18), Direction.DOWN, first < last, alwaysShowArrow = true) {
                game.show(TacticLoadPage(parent, entries, (first + 10).coerceAtMost(last), selected))
            }
            val entry = selected?.let(entries::get) as? TacticArchiveEntry.Saved
            frame(Box(148, 340, 235, 44), SKY)
            entry?.let { text(it.tactic.tactic.name, Box(150, 342, 231, 40), 15, BLACK, Align.CENTER, bold = true) }
            button(Box(404, 340, 80, 22), "Carica", entry != null, accentInitial = true,
                stippleColor = PALE) { parent.edit(game) { load(checkNotNull(entry).tactic) } }
            button(Box(404, 364, 80, 22), "Annulla", accentInitial = true,
                stippleColor = PALE) { back(game) }
        }

        override fun back(game: ManagerGameView) = game.show(parent)
    }
}

internal fun gridTile(x: Int, y: Int) = Box(322 + 20 * x, 151 + 20 * y, 20, 20)

internal fun pitchCell(x: Float, y: Float) =
    floor((x - 322) / 20).toInt().coerceIn(0, 14) to floor((y - 151) / 20).toInt().coerceIn(0, 8)

internal fun zoneBounds(zone: TacticalZone) = Box(322 + 20 * zone.x, 151 + 20 * zone.y, 20 * zone.width, 20 * zone.height)

internal fun markerBox(pitch: Box, column: Int, row: Int, attack: Boolean): Box {
    val x = pitch.x + column.coerceIn(0, 14) * 20
    val y = pitch.y + row.coerceIn(0, 8) * 20
    return if (attack) Box(x + 3, y, 16, 19) else Box(x + 1, y + 1, 20, 20)
}

internal fun RetroCanvas.marker(slot: Int, box: Box, attack: Boolean, reverse: Boolean = false) {
    if (attack) {
        val x = box.x
        val y = box.y
        val arrow = arrayOf(0 to 4, 7 to 4, 7 to 1, 15 to 9, 7 to 17, 7 to 14, 0 to 14)
        val points = arrow.map { (dx, dy) -> (x + if (reverse) 15 - dx else dx) to (y + dy) }
        polygon(0xFFA56D15.toInt(), *points.map { (px, py) -> px to py + 1 }.toTypedArray())
        polygon(if (reverse) SKY else YELLOW, *points.toTypedArray())
    } else {
        oval(Box(box.x + 1, box.y + 2, 17, 17), if (reverse) BLUE else 0xFFA6640A.toInt())
        oval(Box(box.x + 1, box.y + 1, 17, 17), if (reverse) SKY else 0xFFFFA620.toInt())
    }
    val dx = if (attack) if (reverse) 2 else -2 else -1
    text("$slot", Box(box.x + dx, box.y, box.w, box.h), 13, BLACK, Align.CENTER, face = Face.SCORE)
}

internal fun RetroCanvas.drawTacticalPitch(game: ManagerGameView, box: Box, zone: Box?) {
    image("tattiche.pitch", box)
    if (zone != null) savedClip(zone) { bitmap(game.highlightedPitch, box) }
}

internal fun RetroCanvas.rosterHeading(x: Int, y: Int, width: Int, height: Int, showSlot: Boolean = true) {
    val cells = rosterCells(Box(x, y, width, height), showSlot)
    val labels = listOf("N.", "GIOCATORE", "VE", "RE", "AG", "QU", "EN", "ME", "POS.")
    labels.zip(cells).filter { it.second.w > 0 }.forEach { (label, box) ->
        frame(box, if (label == "GIOCATORE" || label == "POS.") 0xFF188614.toInt() else 0xFF186914.toInt())
        text(label, box.inset(1), 12, align = Align.CENTER, shadow = BLACK, face = Face.LABEL)
    }
}

private fun rosterCells(box: Box, showSlot: Boolean): List<Box> {
    val slotWidth = if (showSlot) 22 else 0
    val statWidth = ((box.w + if (showSlot) 0 else 22) / 14).coerceAtMost(20)
    val widths = listOf(slotWidth, box.w - slotWidth - 29 - 6 * statWidth) + List(6) { statWidth } + 29
    var left = box.x
    return widths.map { width -> Box(left, box.y, width, box.h).also { left += width } }
}

internal fun RetroCanvas.rosterRow(
    game: ManagerGameView, box: Box, slot: Int, player: SeasonPlayer?, selected: Boolean, completedMatchdays: Int,
    showSlot: Boolean = true, statistics: Int = BLUE, selection: Int = SKY, selectedNameInk: Int = BLACK,
) {
    val cells = rosterCells(box, showSlot)
    fill(box, BLACK)
    if (showSlot) {
        fill(cells[0].inset(1), BLUE)
        when (slot) {
            in 1..11 -> shade(cells[0].inset(1), DARK_GREEN)
            in 12..16 -> Unit
            else -> shade(cells[0].inset(1), BLACK)
        }
        text("$slot", cells[0].inset(1), 12, if (slot <= 11) WHITE else SKY, Align.CENTER, face = Face.TILE)
    }
    val role = player?.coaching?.role
    val background = if (selected) WHITE else when (role) {
        PlayerRole.GOALKEEPER -> WHITE
        PlayerRole.DEFENDER, PlayerRole.MIDFIELDER -> PALE
        PlayerRole.FORWARD -> SKY
        null -> BLUE
    }
    listOf(cells[1].inset(1), cells.last().inset(1)).forEach {
        when {
            selected -> fill(it, background)
            role == PlayerRole.GOALKEEPER -> checker(it, background, PALE)
            role == PlayerRole.MIDFIELDER -> checker(it, background, SKY)
            else -> fill(it, background)
        }
    }
    val skills = player?.skills
    listOf(skills?.speed, skills?.endurance, skills?.agility, skills?.quality, player?.energy, player?.rating)
        .zip(cells.subList(2, 8)).forEach { (value, cell) ->
            fill(cell.inset(1), if (selected) selection else statistics)
            if (player == null) shade(cell.inset(1), BLACK)
            text(value?.toString().orEmpty(), cell.inset(1), 11, WHITE, Align.CENTER, shadow = BLACK, face = Face.TILE)
        }
    if (player == null) return
    val names = cells[1]
    if (player.foreign) oval(Box(names.x + 4, names.y + (names.h - 5) / 2, 5, 5), RED)
    val nameColor = if (selected) selectedNameInk else BLACK
    text(game.playerName(player), Box(names.x + 9, names.y, names.w - 11, names.h), 14, nameColor,
        face = Face.LABEL, ellipsize = true, shadow = BLACK.takeIf { nameColor != BLACK })
    val status = cells.last()
    val absence = player.absence
    when (absence?.cause) {
        AbsenceCause.RED_CARD -> frame(Box(status.x + 10, status.y + 3, 8, 10), RED)
        AbsenceCause.DOUBLE_YELLOW -> listOf(5, 16).forEach { frame(Box(status.x + it, status.y + 3, 8, 10), YELLOW) }
        AbsenceCause.INJURY -> injuryStatus(status, absence.remainingMatchdays(completedMatchdays))
        AbsenceCause.ACCUMULATED_YELLOWS -> frame(Box(status.x + 10, status.y + 3, 8, 10), YELLOW)
        null -> {
            val label = when (role) {
                PlayerRole.GOALKEEPER -> "POR"
                PlayerRole.DEFENDER -> "DIF"
                PlayerRole.MIDFIELDER -> "MED"
                PlayerRole.FORWARD -> "ATT"
                null -> ""
            }

            text(label, status, 12, BLACK, Align.CENTER, bold = true)
        }
    }
}

private fun RetroCanvas.injuryStatus(box: Box, remaining: Int) {
    val panel = box.inset(1)
    val crossWidth = 13
    fill(panel, BLUE)
    fill(panel.copy(w = crossWidth), WHITE)
    val x = panel.x + 6
    val y = panel.y + panel.h / 2
    val red = 0xFFF30000.toInt()
    fill(Box(x - 1, y - 5, 3, 11), red)
    fill(Box(x - 4, y - 1, 9, 3), red)
    text(remaining.toString(), Box(panel.x + crossWidth, panel.y, panel.w - crossWidth, panel.h),
        12, WHITE, Align.CENTER, face = Face.TILE)
}
