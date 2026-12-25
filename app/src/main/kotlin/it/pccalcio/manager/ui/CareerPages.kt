package it.pccalcio.manager.ui

import it.pccalcio.domain.CareerArchiveEntry
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.ManagerFlow
import it.pccalcio.manager.R
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

internal object LauncherPage : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        fill(Box(0, 0, 640, 480), BLACK)
        text("PC CALCIO", Box(75, 72, 490, 96), 84, YELLOW, Align.CENTER, face = Face.WORDMARK, shadow = RED)
        text("1994 / 95", Box(181, 166, 278, 45), 29, PAPER, Align.CENTER, bold = true)
        button(Box(197, 273, 246, 38), "Campionato Manager") {
            game.show(SetupPage(game.flow.mainMenu().enterManager()))
        }
        button(Box(258, 373, 124, 30), "Uscita", click = game::close)
    }

    override fun back(game: ManagerGameView) = game.close()
}

internal class SetupPage(private val setup: ManagerFlow.Setup) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        val registration = setup.registration
        val count = registration.managers.size
        val pending = registration.pendingName
        val canEnter = pending == null && registration.availableClubs.isNotEmpty()
        val enter = {
            game.enterName { name -> game.show(SetupPage(setup.edit { enterName(name) })) }
        }
        fill(Box(0, 0, 640, 480), 0xFF1C5F68.toInt())
        shade(Box(1, 1, 638, 478), BLUE)
        frame(Box(8, 58, 304, 312), BLACK, WHITE)
        frame(Box(8, 29, 304, 26), BLUE, WHITE)
        text("GIOCATORE", Box(32, 30, 120, 23), 13, align = Align.CENTER, bold = true)
        text("SQUADRA", Box(152, 30, 155, 23), 13, align = Align.CENTER, bold = true)
        repeat(18) { index ->
            val manager = registration.managers.getOrNull(index)
            val selected = index == count
            val y = 62 + index * 17
            val row = Box(11, y, 297, 15)
            if (selected) fill(Box(9, y - 1, 301, 17), WHITE)
            fill(Box(11, y, 23, 15), if (selected) PAPER else BLACK)
            fill(Box(34, y, 116, 15), if (selected) 0xFF659B9D.toInt() else BLUE)
            fill(Box(151, y, 157, 15), if (selected) SKY else 0xFF1C5F68.toInt())
            val ink = if (selected) BLACK else WHITE
            text("${index + 1}", Box(11, y, 23, 15), 12, ink, Align.CENTER, bold = true)
            text(manager?.name ?: if (selected) pending.orEmpty() else "", Box(37, y, 110, 15), 12, ink, Align.CENTER, bold = true)
            manager?.let { text(game.club(it.clubId).name, Box(154, y, 152, 15), 12, ink, Align.CENTER, bold = true) }
            if (selected && canEnter) target(row, enter)
        }
        frame(Box(8, 390, 304, 76), BLACK, WHITE)
        text("GIOCATORE ${count.coerceAtMost(17) + 1}", Box(11, 393, 298, 25), 23,
            align = Align.CENTER, bold = true)
        val nameBox = Box(11, 418, 298, 21)
        fill(nameBox, 0xFF1C5F68.toInt())
        text(pending ?: if (canEnter) "Inserisci il nome" else "", nameBox, 15, YELLOW, Align.CENTER, bold = true)
        if (canEnter) target(Box(11, 393, 298, 70), enter)
        text("TESSERAMENTO", Box(352, 15, 249, 24), 20, align = Align.CENTER, bold = true)
        game.clubIds.forEachIndexed { index, id ->
            val tile = Box(358 + index % 4 * 64, 49 + index / 4 * 77, 48, 64)
            fill(Box(tile.x + 2, tile.y + 2, tile.w, tile.h), SHADOW)
            image(game.badge(id), tile)
            if (id !in registration.availableClubs) shade(tile, BLACK)
            else if (pending != null) target(tile) { game.show(SetupPage(setup.edit { selectClub(id) })) }
        }
        text("PC CALCIO", Box(465, 362, 147, 39), 25, YELLOW, Align.CENTER, bold = true, shadow = BLACK)
        button(Box(336, 437, 97, 29), "Carica") { game.show(LoadCareerPage(setup.openLoadArchive())) }
        button(Box(456, 437, 74, 29), "Ritorna") { back(game) }
        button(Box(544, 437, 74, 29), "Continua", registration.canContinue) { game.start(setup) }
    }

    override fun back(game: ManagerGameView) = game.show(LauncherPage)
}

internal class HubPage(private val hub: ManagerFlow.Hub) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        val turn = hub.turn
        val panel = listOf(
            Box(270, 72, 345, 146) to "ALLENATORE",
            Box(20, 254, 270, 146) to "CALCIOMERCATO",
            Box(343, 254, 272, 146) to "FINANZE",
        )
        banner(game, turn)
        managerCard(game, turn, Box(21, 75, 200, 68))
        panel.forEach { (box, title) -> panel(box, title) }
        tile(game, "classifica", turn.standingsAvailable) { game.show(StandingsPage(turn)) }
        tile(game, "risultati") { game.show(ResultsPage(turn)) }
        tile(game, "formazione") { game.show(FormationPage(turn)) }
        tile(game, "tattiche") { game.show(TacticsPage(turn, game.opening.career.openTactics(turn))) }
        tile(game, "avversari") { game.show(OpponentsPage(turn, game.opening.career.inspectOpponents(turn))) }
        tile(game, "comprare", !turn.isPlayoff) { game.show(PurchasePage(turn)) }
        tile(game, "vendere", !turn.isPlayoff) { game.show(SalePage(turn)) }
        tile(game, "cassa", !turn.isPlayoff) { game.show(CashPage(turn)) }
        tile(game, "decisioni", !turn.isPlayoff) { game.show(FinancePage(turn)) }
        button(Box(40, 435, 118, 28), "Menu principale") { back(game) }
        button(Box(184, 435, 95, 28), "Memorizza") { game.show(SaveCareerPage(hub.openSaveArchive())) }
        button(Box(352, 435, 81, 28), "Notizie") { game.show(NewsPage(turn)) }
        button(Box(528, 435, if (turn.canPassToOpponent) 87 else 75, 28),
            if (turn.canPassToOpponent) "Avversario" else "Gioca") { game.startMatch(turn) }
    }

    override fun back(game: ManagerGameView) {
        val exit = hub.requestExit()
        game.show(OverlayPage(this) { ui, _ ->
            ui.confirmation("PC Calcio v1.0", "Ritornare al menu principale?",
                no = { game.show(HubPage(exit.cancel())) },
                yes = { exit.confirm(); game.show(LauncherPage) })
        })
    }

    private fun RetroCanvas.tile(game: ManagerGameView, role: String, enabled: Boolean = true, open: () -> Unit) {
        val id = "hub.tile.$role"
        val box = game.hubArt.box(id)
        val hit = game.hubArt.hit(id)
        val league = role == "classifica" || role == "risultati"
        val margin = if (league) 2 else 3
        val art = Box(box.x + margin, box.y + margin, box.w - 2 * margin, if (league) 46 else 39)
        val cap = Box(art.x, art.bottom + 1, art.w, box.bottom - art.bottom - 4)
        if (enabled && isPressed(hit)) frame(box, SHADOW) else bevel(box)
        bitmap(game.hubIllustration(role), art)
        frame(cap, if (league) BLUE else SKY, BLACK)
        fill(Box(cap.x + 1, cap.y + 1, cap.w - 2, 1), PALE)
        text(role.uppercase(), cap, 13, align = Align.CENTER, shadow = BLACK, face = Face.TILE)
        if (enabled) target(hit, open) else shade(box, SHADOW)
    }
}

internal class NoticePage(
    turn: CareerTurn.Hub,
    private val title: String,
    private val copy: String,
    private val acknowledge: () -> Unit,
) : ManagerPage {
    private val background = turn

    override fun draw(ui: RetroCanvas, game: ManagerGameView) {
        HubPage(game.flow.showHub(background)).draw(ui, game)
        ui.acknowledgement(title, copy, acknowledge)
    }

    override fun back(game: ManagerGameView) = acknowledge()
}

internal class TelevisionPage(private val notice: ManagerFlow.TelevisionNotice) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        HubPage(game.flow.showHub(notice.turn)).draw(this, game)
        modal(Box(128, 112, 384, 256), "Diritti televisivi")
        fill(Box(134, 117, 372, 68), PAPER)
        drawable(game.illustration(R.drawable.manager_broadcast_camera), Box(134, 118, 120, 71))
        val channel = Box(344, 124, 164, 25)
        val network = Box(344, 150, 164, 26)
        fill(channel, BLACK)
        frame(network, 0xFF004975.toInt(), GREEN)
        text("CANAL TV", channel, 21, align = Align.CENTER, face = Face.HEADING)
        text("DINAMIC", network, 20, PALE, Align.CENTER, face = Face.TILE)
        text("La televisione ha comprato i diritti di trasmissione della", Box(147, 203, 352, 17), 13, BLACK, bold = true)
        text("partita che disputerai.", Box(147, 223, 352, 17), 13, BLACK, bold = true)
        text("Le tue entrate aumentano di ${notice.amount / 1_000_000} milioni", Box(147, 262, 329, 20),
            16, BLACK, Align.CENTER, bold = true)
        button(Box(384, 319, 81, 28), "Continua") { back(game) }
    }

    override fun back(game: ManagerGameView) = game.arrive(notice.acknowledge())
}

internal class OverlayPage(
    private val background: ManagerPage,
    private val overlay: (RetroCanvas, ManagerGameView) -> Unit,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) {
        background.draw(ui, game)
        overlay(ui, game)
    }

    override fun back(game: ManagerGameView) = game.show(background)
}

internal fun RetroCanvas.managerCard(game: ManagerGameView, hub: CareerTurn.Hub, b: Box) {
    bevel(b, BLUE)
    val width = b.w - 52
    val label = Box(b.x + 2, b.y + 2, width, 19)
    fill(label, BLACK)
    text("TURNO GIOCATORE", label, 13, align = Align.CENTER, bold = true)
    fill(Box(b.x + 2, b.y + 22, width, 22), SKY)
    val index = hub.participants.indexOfFirst { it.manager == hub.manager } + 1
    text("$index", Box(b.x + 4, b.y + 22, 21, 21), 18, YELLOW, Align.CENTER, face = Face.TURN)
    text(hub.manager.name, Box(b.x + 26, b.y + 22, width - 26, 22), 14, BLACK, Align.CENTER, bold = true, ellipsize = true)
    text(game.club(hub.manager.clubId).name, Box(b.x + 2, b.y + 46, width, 18), 15, align = Align.CENTER, bold = true)
    image(game.badge(hub.manager.clubId), Box(b.right - 50, b.y + 2, 48, 64))
}

internal fun RetroCanvas.confirmation(title: String, copy: String, no: () -> Unit, yes: () -> Unit) {
    modal(Box(176, 176, 288, 128), title)
    text(copy, Box(187, 209, 266, 34), 13, RED, Align.CENTER, bold = true)
    button(Box(203, 265, 63, 22), "No", click = no)
    button(Box(373, 265, 63, 22), "Si", click = yes)
}

private class LoadCareerPage(private val listing: ManagerFlow.LoadArchive, private val savedAt: Instant? = null) : ManagerPage {
    private val entries = listing.entries()

    override fun draw(ui: RetroCanvas, game: ManagerGameView) {
        SetupPage(listing.returnToSetup()).draw(ui, game)
        ui.careerSlots("Carica", entries, listing.selectedSlot, savedAt,
            select = { game.show(LoadCareerPage(listing.select(it), game.careerSavedAt(it))) },
            cancel = { back(game) },
            accept = {
                val request = listing.requestLoad()
                game.show(OverlayPage(this) { canvas, _ ->
                    canvas.confirmation("Carica", "Caricare il salvataggio ${request.slot}?",
                        no = { game.show(LoadCareerPage(request.cancel(), savedAt)) },
                        yes = {
                            when (val loaded = request.confirm()) {
                                is ManagerFlow.LoadArchive -> game.show(LoadCareerPage(loaded))
                                is ManagerFlow.LoadAcknowledgement -> game.show(OverlayPage(this) { next, _ ->
                                    next.acknowledgement("PC Calcio v1.0", "Campionato caricato.") {
                                        val hub = loaded.acknowledge()
                                        if (hub.restoredDefections.isEmpty()) game.arrive(hub)
                                        else game.show(NoticePage(hub.turn, "Formazione", "Alcuni titolari non sono disponibili.") {
                                            game.arrive(hub)
                                        })
                                    }
                                })
                            }
                        })
                })
            }, load = true)
        listing.failure?.let {
            val message = when (it) {
                ManagerFlow.LoadFailure.EMPTY -> "Archivio vuoto."
                ManagerFlow.LoadFailure.DAMAGED -> "Archivio danneggiato."
                ManagerFlow.LoadFailure.INCOMPATIBLE -> "Archivio incompatibile."
            }
            ui.acknowledgement("Carica", message) {
                game.show(LoadCareerPage(listing.returnToSetup().openLoadArchive()))
            }
        }
    }

    override fun back(game: ManagerGameView) = game.show(SetupPage(listing.returnToSetup()))
}

private class SaveCareerPage(
    private val listing: ManagerFlow.SaveArchive,
    private val slot: Int? = null,
    private val savedAt: Instant? = null,
) : ManagerPage {
    private val entries = listing.entries()

    override fun draw(ui: RetroCanvas, game: ManagerGameView) {
        HubPage(listing.returnToHub()).draw(ui, game)
        ui.careerSlots("Memorizza", entries, slot, savedAt,
            select = { game.show(SaveCareerPage(listing, it, game.careerSavedAt(it))) },
            cancel = { back(game) }, accept = { confirm(game, listing.requestSave(checkNotNull(slot))) })
    }

    private fun confirm(game: ManagerGameView, request: ManagerFlow.SaveConfirmation) {
        game.show(OverlayPage(this) { ui, _ ->
            ui.confirmation("Memorizza", if (request.overwrite) "Sovrascrivere il salvataggio ${request.slot}?"
                else "Memorizzare il campionato nell'archivio ${request.slot}?", no = { game.show(this) },
                yes = {
                    try {
                        when (val result = request.confirm()) {
                            is ManagerFlow.SaveArchive ->
                                game.show(SaveCareerPage(result, request.slot, game.careerSavedAt(request.slot)))
                            is ManagerFlow.SaveConfirmation -> confirm(game, result)
                        }
                    } catch (_: IOException) {
                        game.show(OverlayPage(this) { canvas, _ ->
                            canvas.acknowledgement("Memorizza", "Impossibile salvare il campionato.") { game.show(this) }
                        })
                    }
                })
        })
    }

    override fun back(game: ManagerGameView) = game.show(HubPage(listing.returnToHub()))
}

private fun RetroCanvas.careerSlots(
    title: String, entries: List<CareerArchiveEntry>, slot: Int?, savedAt: Instant?,
    select: (Int) -> Unit, cancel: () -> Unit, accept: () -> Unit, load: Boolean = false,
) {
    modal(Box(184, 125, 272, 229), title.uppercase())
    val selector = Box(193, 156, 164, 16)
    frame(selector, BLUE)
    text("Numero archivio", selector, 12, YELLOW, Align.CENTER, bold = true)
    entries.forEachIndexed { index, entry ->
        button(Box(202 + index % 5 * 30, 182 + index / 5 * 30, 26, 24), "$index",
            !load || entry != CareerArchiveEntry.Empty,
            if (index == slot) 0xFFA2D324.toInt() else SKY) { select(index) }
    }
    val entry = slot?.let(entries::get)
    val saved = entry as? CareerArchiveEntry.Saved
    val stamp = savedAt?.takeIf { saved != null }?.atZone(ZoneId.systemDefault())
    val status = when (entry) {
        CareerArchiveEntry.Damaged -> "Danneggiato"
        CareerArchiveEntry.Incompatible -> "Incompatibile"
        CareerArchiveEntry.Empty -> "Vuoto"
        else -> ""
    }
    archiveField(Box(193, 249, 164, 17), "Ultima registrazione", stamp?.format(archiveStamp).orEmpty())
    archiveField(Box(370, 249, 72, 17), "Campionato", if (saved != null) "MANAGER" else status)
    archiveField(Box(193, 299, 164, 17), "Giocatore", saved?.manager?.name.orEmpty())
    archiveField(Box(370, 299, 54, 17), "Giorn.", saved?.matchday?.toString()?.padStart(2, '0').orEmpty())
    button(Box(370, 195, 74, 19), title, slot != null, click = accept)
    button(Box(370, 217, 74, 19), "Annulla", click = cancel)
}

private val archiveStamp = DateTimeFormatter.ofPattern("dd/MM/uuuu  HH:mm:ss", Locale.ITALY)

private fun RetroCanvas.archiveField(box: Box, caption: String, value: String) {
    frame(box, BLUE)
    text(caption, box.inset(1), 12, 0xFFA2D324.toInt(), Align.CENTER, bold = true)
    val readout = box.copy(y = box.y + 22)
    frame(readout, BLACK)
    text(value, readout.inset(2), 13, align = Align.CENTER, bold = true, ellipsize = true)
}
