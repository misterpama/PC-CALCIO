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
        managerGoldTitle(Box(53, 19, 534, 112), 108)
        italianPennant()
        button(Box(197, 273, 246, 38), "Campionato Manager 1994/95") {
            game.show(SetupPage(game.flow.mainMenu().enterManager()))
        }
        val exit = Box(258, 373, 124, 30)
        text("USCITA", Box(264, 373, 83, 30), 18, LIME, Align.RIGHT, face = Face.HEADING)
        frame(Box(354, 376, 19, 23), BLACK, LIME)
        polygon(LIME, 350 to 384, 363 to 384, 363 to 380, 371 to 387, 363 to 394, 363 to 390, 350 to 390)
        if (isPressed(exit)) shade(exit, SHADOW)
        target(exit, game::close)
        fill(Box(3, 438, 634, 25), SHADOW)
        football(Box(15, 432, 34, 34))
        football(Box(592, 432, 34, 34))
    }

    private fun RetroCanvas.italianPennant() {
        polygon(0xFFB79942.toInt(), 275 to 142, 365 to 142, 365 to 192, 320 to 215, 275 to 192)
        polygon(0xFF008A48.toInt(), 278 to 145, 306 to 145, 306 to 204, 278 to 190)
        polygon(WHITE, 306 to 145, 334 to 145, 334 to 204, 320 to 212, 306 to 204)
        polygon(0xFFCE2529.toInt(), 334 to 145, 362 to 145, 362 to 190, 334 to 204)
        line(272, 141, 368, 141, 0xFFFFDF37.toInt())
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
        val teal = 0xFF1C5F68.toInt()
        listOf("INTRODUCI IL TUO NOME", "SELEZIONA UNA SQUADRA").forEachIndexed { side, title ->
            val x = 1 + side * 320
            frame(Box(x, 1, 318, 478), WORKSPACE)
            fill(Box(x + 1, 6, 316, 32), SHADOW)
            fill(Box(x + 1, 6, 316, 1), LIME)
            val bar = Box(x + 1, 7, 316, 27)
            fill(bar, FIELD_GREEN)
            fill(Box(x + 1, 34, 316, 1), DARK_GREEN)
            fill(Box(x + 1, 35, 316, 1), BLACK)
            text(title, bar, 20, align = Align.CENTER, bold = true)
            if ((side == 0 && !canEnter) || (side == 1 && pending == null)) shade(bar, BLACK)
        }
        repeat(18) { index ->
            val manager = registration.managers.getOrNull(index)
            val selected = index == count
            val y = 62 + index * 17
            val row = Box(11, y, 297, 15)
            if (selected) fill(Box(9, y - 2, 301, 19), WHITE)
            fill(Box(11, y, 23, 15), if (selected) PAPER else BLACK)
            fill(Box(34, y, 116, 15), if (selected) 0xFF659B9D.toInt() else if (manager != null) DEEP_BLUE else teal)
            fill(Box(150, y, 1, 15), BLACK)
            fill(Box(151, y, 157, 15), if (selected) SKY else if (manager != null) teal else DEEP_BLUE)
            val ink = if (selected) BLACK else WHITE
            text("${index + 1}", Box(11, y, 23, 15), 12, ink, Align.CENTER, bold = true)
            text(manager?.name ?: if (selected) pending.orEmpty() else "", Box(37, y, 110, 15),
                13, ink, Align.CENTER, bold = true, ellipsize = true)
            manager?.let { text(game.club(it.clubId).name, Box(154, y, 152, 15), 12, ink, Align.CENTER, bold = true) }
            if (selected && canEnter) target(row, enter)
        }
        frame(Box(8, 390, 304, 76), WHITE)
        fill(Box(11, 393, 298, 70), BLACK)
        text("GIOCATORE", Box(50, 393, 190, 25), 24, align = Align.RIGHT, face = Face.HEADING)
        text("${count.coerceAtMost(17) + 1}", Box(247, 393, 34, 25), 24, RED, face = Face.MATCHDAY)
        val nameBox = Box(11, 418, 298, 21)
        fill(nameBox, teal)
        fill(Box(11, 440, 298, 23), DEEP_BLUE)
        text(pending.orEmpty(), nameBox, 19, YELLOW, Align.CENTER, bold = true, ellipsize = true)
        if (canEnter) fill(Box(162, 424, 4, 12), 0xFF659B9D.toInt())
        if (canEnter) target(Box(11, 393, 298, 70), enter)
        game.clubIds.forEachIndexed { index, id ->
            val tile = Box(358 + index % 4 * 64, 49 + index / 4 * 77, 48, if (index == 3) 65 else 64)
            fill(Box(tile.x + 2, tile.y + 2, tile.w, tile.h), SHADOW)
            fill(tile, WHITE)
            crest(id, tile)
            if (id !in registration.availableClubs) shade(tile, BLACK)
            else if (pending != null) target(tile) { game.show(SetupPage(setup.edit { selectClub(id) })) }
        }
        leagueWordmark(521, 399)
        footerControl(Box(336, 437, 97, 29), "Carica", FooterIcon.LOAD) {
            game.show(LoadCareerPage(setup.openLoadArchive()))
        }
        footerControl(Box(456, 437, 74, 29), "Ritorna", FooterIcon.BACK) { back(game) }
        footerControl(Box(544, 437, 74, 29), "Continua", FooterIcon.FORWARD, registration.canContinue) { game.start(setup) }
    }

    override fun back(game: ManagerGameView) = game.show(LauncherPage)
}

internal class HubPage(private val hub: ManagerFlow.Hub) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        val turn = hub.turn
        banner(game, turn)
        if (turn.isPlayoff) {
            val label = Box(262, 40, 117, 24)
            fill(Box(263, 42, 117, 24), SHADOW)
            frame(label, FIELD_GREEN, DARK_GREEN)
            fill(label.copy(h = 1), LIME)
            text("Spareggio", label, 18, align = Align.CENTER, bold = true, shadow = BLACK)
        }
        managerCard(game, turn, Box(21, 75, 200, 68))
        hubPanel(Box(270, 72, 345, 146), "ALLENATORE", 305, 404, 510)
        hubPanel(Box(20, 254, 270, 146), "CALCIOMERCATO", 55, 183)
        hubPanel(Box(343, 254, 272, 146), "FINANZE", 377, 505)
        tile(game, "classifica", turn.standingsAvailable) { game.show(StandingsPage(turn)) }
        tile(game, "risultati") { game.show(ResultsPage(turn)) }
        tile(game, "formazione") { game.show(FormationPage(turn)) }
        tile(game, "tattiche") { game.show(TacticsPage(turn, game.opening.career.openTactics(turn))) }
        tile(game, "avversari") { game.show(OpponentsPage(turn, game.opening.career.inspectOpponents(turn))) }
        if (!turn.isPlayoff) {
            tile(game, "comprare") { game.show(PurchasePage(turn)) }
            tile(game, "vendere") { game.show(SalePage(turn)) }
            if (turn.saleListing?.bestOffer != null) {
                val badge = Box(184, 376, 66, 14)
                frame(badge, DEEP_BLUE)
                text("OFFERTA", badge, 12, YELLOW, Align.CENTER, bold = true)
            }
            tile(game, "cassa") { game.show(CashPage(turn)) }
            tile(game, "decisioni") { game.show(FinancePage(turn)) }
        }
        footerControl(Box(40, 435, 118, 28), "Menu principale", FooterIcon.MENU) { back(game) }
        footerControl(Box(184, 435, 95, 28), "Memorizza", FooterIcon.SAVE) { game.show(SaveCareerPage(hub.openSaveArchive())) }
        footerControl(Box(352, 435, 81, 28), "Notizie", FooterIcon.NEWS) { game.show(NewsPage(turn)) }
        val pass = turn.canPassToOpponent
        footerControl(Box(528, 435, if (pass) 87 else 75, 28), if (pass) "Avversario" else "Gioca",
            if (pass) FooterIcon.HANDOFF else FooterIcon.PLAY) { game.startMatch(turn) }
    }

    override fun back(game: ManagerGameView) {
        val exit = hub.requestExit()
        game.show(OverlayPage(this) { ui, _ ->
            with(ui) {
                modal(Box(152, 155, 336, 169), "PC Calcio - Abbandono del Campionato")
                alertCopy("Sei sicuro che vuoi abbandonare il Campionato attuale ?",
                    Box(160, 194, 320, 16), align = Align.CENTER)
                alertCopy("Seleziona:", Box(178, 222, 290, 16))
                alertCopy("S\u00ec- Per abbandonare il Campionato attuale.", Box(184, 236, 284, 16), emphasis = 0..1)
                alertCopy("(e tornare al Menu Principale)", Box(205, 250, 263, 16))
                alertCopy("No- Per continuare il Campionato attuale.", Box(184, 264, 284, 16), emphasis = 0..1)
                dialogAction(Box(171, 295, 58, 20), "No") { game.show(HubPage(exit.cancel())) }
                dialogAction(Box(411, 295, 58, 20), "S\u00ec", primary = true) { exit.confirm(); game.show(LauncherPage) }
            }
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
        if (role == "risultati") scoreboardIllustration(art, game)
        else bitmap(game.illustration("hub/$role"), art)
        frame(cap, if (league) BLUE else SKY, BLACK)
        fill(Box(cap.x + 1, cap.y + 1, cap.w - 2, 1), PALE)
        text(role.uppercase(), cap, 13, align = Align.CENTER, shadow = BLACK, face = Face.TILE)
        if (enabled) target(hit, open) else shade(box, SHADOW)
    }

    private fun RetroCanvas.scoreboardIllustration(box: Box, game: ManagerGameView) {
        drawable(game.illustration(R.drawable.manager_results_scoreboard), box)
        val width = (box.w - 22) / 2
        val home = Box(box.x + 11, box.y + 11, width, 9)
        val away = home.copy(x = home.right)
        for ((label, score, cell) in listOf(Triple("CASA", "0", home), Triple("OSPITI", "2", away))) {
            text(label, cell, 8, WHITE, Align.CENTER, face = Face.LABEL, scaleX = 1.1f)
            text(score, cell.copy(y = cell.y + 8), 11, WHITE, Align.CENTER, face = Face.SCORE)
        }
    }

    private fun RetroCanvas.hubPanel(box: Box, title: String, vararg columns: Int) {
        fill(box.copy(x = box.x + 3, y = box.y + 3), SHADOW)
        frame(box, WHITE)
        fill(box.inset(2), PANEL_BLUE)
        columns.forEach { x ->
            fill(Box(x, box.y + 28, 66, box.h - 31), DEEP_BLUE)
            fill(Box(x - 9, box.y + 54, 84, box.h - 71), DEEP_BLUE)
        }
        val bar = Box(box.x + 2, box.y + 2, box.w - 4, 25)
        checker(bar, DEEP_BLUE, 0xFF0000FF.toInt())
        fill(Box(bar.x, bar.bottom, bar.w, 1), BLACK)
        football(Box(box.x + 1, box.y + 7, 15, 15))
        text(title, Box(bar.x + 16, bar.y, bar.w - 32, bar.h), 17,
            align = Align.CENTER, face = Face.HEADING, shadow = BLACK)
    }
}

internal class NoticePage(
    turn: CareerTurn.Hub,
    private val acknowledge: () -> Unit,
) : ManagerPage {
    private val background = turn

    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        HubPage(game.flow.showHub(background)).draw(ui, game)
        modal(Box(160, 183, 320, 113), "PC Calcio - Formazione")
        lineupAlert(Box(191, 224, 281, 16))
        alertCopy("Controlla la tua formazione.", Box(191, 238, 281, 16))
        dialogAction(Box(299, 267, 42, 20), "Ok", click = acknowledge)
    }

    override fun back(game: ManagerGameView) = acknowledge()
}

internal class TelevisionPage(
    private val notice: ManagerFlow.TelevisionNotice,
    private val continueArrival: () -> Unit,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        HubPage(game.flow.showHub(notice.turn)).draw(this, game)
        targets.clear()
        bevel(Box(128, 112, 384, 256))
        checker(Box(133, 116, 240, 60), 0xFFDFDFDF.toInt(), 0xFFE7E7E7.toInt())
        drawable(game.illustration(R.drawable.manager_broadcast_camera), Box(134, 118, 120, 71))
        val channel = Box(344, 124, 164, 25)
        val network = Box(344, 150, 164, 26)
        fill(channel, BLACK)
        fill(network, DEEP_BLUE)
        fill(network.copy(h = 1), LIME)
        text("CANAL TV", channel, 21, align = Align.CENTER, face = Face.HEADING)
        text("DINAMIC", network, 23, 0xFF6DA6AA.toInt(), Align.CENTER, face = Face.TILE)
        text("La televisione ha comprato i diritti di trasmissione della", Box(147, 203, 352, 17), 13, BLACK, bold = true)
        text("partita che disputerai.", Box(147, 223, 352, 17), 13, BLACK, bold = true)
        text("Le tue entrate aumentano di ${notice.amount / 1_000_000} milioni", Box(147, 262, 329, 20),
            16, BLACK, Align.CENTER, bold = true)
        checker(Box(132, 326, 377, 15), 0xFFE8E8E8.toInt(), 0xFFF0F0F0.toInt())
        footerControl(Box(384, 319, 81, 28), "Continua", FooterIcon.FORWARD, hit = Box(384, 319, 80, 28)) { back(game) }
    }

    override fun back(game: ManagerGameView) = continueArrival()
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
    fill(b.copy(x = b.x + 3, y = b.y + 3, w = b.w - 1, h = b.h - 1), SHADOW)
    fill(b, BLACK)
    val width = b.w - 51
    val label = Box(b.x + 1, b.y + 1, width, 21)
    text("Turno di:", label, 18, align = Align.CENTER, bold = true)
    val number = Box(b.x + 1, b.y + 22, 23, 21)
    val manager = Box(number.right, number.y, width - number.w, number.h)
    val club = Box(label.x, b.y + 44, width, b.h - 45)
    val crest = Box(b.right - 50, b.y + 1, 48, 64)
    fill(number, RED)
    fill(manager, PAPER)
    fill(club, SHADOW)
    fill(crest, WHITE)
    val index = hub.participants.indexOfFirst { it.manager == hub.manager } + 1
    text("$index", number, 15, align = Align.CENTER, face = Face.TURN)
    text(hub.manager.name, manager.inset(2), 14, BLACK, Align.CENTER, bold = true, ellipsize = true)
    text(game.club(hub.manager.clubId).name, club, 15, PAPER, Align.CENTER, bold = true)
    crest(hub.manager.clubId, crest)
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
                    canvas.archiveConfirmation(false, "Desideri CARICARE l'archivio n. ${request.slot}?",
                        no = { game.show(LoadCareerPage(request.cancel(), savedAt)) },
                        yes = {
                            when (val loaded = request.confirm()) {
                                is ManagerFlow.LoadArchive -> game.show(LoadCareerPage(loaded))
                                is ManagerFlow.LoadAcknowledgement -> game.show(OverlayPage(SetupPage(listing.returnToSetup())) { next, _ ->
                                    next.archiveAcknowledgement {
                                        val hub = loaded.acknowledge()
                                        if (hub.restoredDefections.isEmpty()) game.arrive(hub)
                                        else game.show(NoticePage(hub.turn) {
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
            ui.archiveConfirmation(true, if (request.overwrite) "Sovrascrivere il salvataggio ${request.slot}?"
                else "Desideri MEMORIZZARE nell'archivio n. ${request.slot}?", no = { game.show(this) },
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
    targets.clear()
    val frame = Box(184, 125, 272, 229)
    fill(frame.copy(x = frame.x + 4, y = frame.y + 4), BLACK)
    bevel(frame)
    val headline = Box(191, 131, 259, 19)
    frame(headline, RED, WHITE)
    text(if (load) "CARICAMENTO CAMPIONATO" else "MEMORIZZAZIONE CAMPIONATO",
        headline, 13, align = Align.CENTER, bold = true, shadow = BLACK)
    val selector = Box(193, 156, 164, 16)
    val accent = if (load) 0xFF6DA6AA.toInt() else PANEL_BLUE
    fill(selector.copy(x = selector.x + 2, y = selector.y + 2), SHADOW)
    checker(selector, SHADOW, accent)
    text("Numero archivio", selector.copy(x = selector.x - 6), 13, YELLOW, Align.CENTER, bold = true, shadow = BLACK)
    entries.forEachIndexed { index, entry ->
        val box = Box(202 + index % 5 * 30, 182 + index / 5 * 30, 26, 24)
        val active = index == slot
        val enabled = !load || entry != CareerArchiveEntry.Empty
        fill(box.copy(x = box.x + 2, y = box.y + 2), BLACK)
        fill(box, if (active || isPressed(box)) BLACK else WHITE)
        val slotBase = when {
            active -> LIME
            enabled -> 0xFF0000FF.toInt()
            else -> BLACK
        }
        checker(box.inset(1), slotBase, if (active) SKY else accent)
        text("$index", box, 19, if (active) BLACK else WHITE, Align.CENTER,
            face = if (index == 1) Face.TURN else Face.SCORE, shadow = if (active) WHITE else BLACK)
        if (enabled) target(box) { select(index) } else shade(box, BLACK, alternatePhase = true)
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
    archiveField(Box(193, 249, 164, 17), "Ultima registrazione", "")
    stamp?.let {
        text("${it.format(archiveDate)}${it.year - 1900}", Box(198, 271, 83, 17), 13, face = Face.SCORE)
        text(it.format(archiveTime), Box(283, 271, 70, 17), 13, align = Align.CENTER, face = Face.SCORE)
    }
    archiveField(Box(370, 249, 72, 17), "Campionato", if (saved != null) "MANAGER" else status)
    archiveField(Box(193, 299, 164, 17), "Giocatore", saved?.manager?.name.orEmpty())
    archiveField(Box(370, 299, 54, 17), "Giorn.", saved?.matchday?.toString()?.padStart(2, '0').orEmpty(), Face.SCORE)
    button(Box(370, 195, 74, 19), title, slot != null, color = FIELD_GREEN, accentInitial = true,
        stippleColor = PALE, click = accept)
    button(Box(370, 217, 74, 19), "Annulla", color = FIELD_GREEN, accentInitial = true,
        stippleColor = PALE, click = cancel)
}

private val archiveDate = DateTimeFormatter.ofPattern("dd/MM/", Locale.ITALY)
private val archiveTime = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ITALY)

private fun RetroCanvas.archiveField(box: Box, caption: String, value: String, face: Face = Face.LABEL) {
    fill(box, DEEP_BLUE)
    text(caption, box.inset(1), 13, LIME, Align.CENTER, bold = true, shadow = BLACK)
    val readout = box.copy(y = box.y + 22)
    fill(readout, BLACK)
    text(value, readout.inset(2), 13, align = Align.CENTER, face = face, ellipsize = true)
}

private fun RetroCanvas.archiveConfirmation(saving: Boolean, copy: String, no: () -> Unit, yes: () -> Unit) {
    val box = if (saving) Box(184, 190, 272, 99) else Box(192, 190, 256, 99)
    shade(Box(192, 132, 257, 17), BLACK)
    modal(box, "PC Calcio - ${if (saving) "Memorizzazione" else "Caricamento"} Campionato")
    alertCopy(copy, Box(197, 228, 246, 16), RED, Align.CENTER)
    dialogAction(Box(if (saving) 203 else 211, 260, 58, 20), "No", click = no)
    dialogAction(Box(if (saving) 379 else 371, 260, 58, 20), "S\u00ec", primary = true, click = yes)
}

private fun RetroCanvas.archiveAcknowledgement(acknowledge: () -> Unit) {
    modal(Box(176, 190, 288, 99), "PC Calcio - CARICAMENTO CAMPIONATO")
    val prefix = "Campionato caricato, premi '"
    alertCopy("${prefix}Ok' per continuare", Box(184, 228, 272, 16), align = Align.CENTER,
        emphasis = prefix.length until prefix.length + 2)
    dialogAction(Box(299, 260, 42, 20), "Ok", click = acknowledge)
}

internal fun RetroCanvas.lineupAlert(box: Box) =
    alertCopy("Attenzione !! Ci sono delle defezioni nell'undici iniziale.", box, emphasis = 0..12)
