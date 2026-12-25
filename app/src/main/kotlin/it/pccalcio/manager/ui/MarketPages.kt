package it.pccalcio.manager.ui

import it.pccalcio.domain.CareerNews
import it.pccalcio.domain.AbsenceCause
import it.pccalcio.domain.Adjustment
import it.pccalcio.domain.CareerTransfer
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.InjuryContext
import it.pccalcio.domain.MarketListing
import it.pccalcio.domain.MarketNewsAction
import it.pccalcio.domain.NewsCategory
import it.pccalcio.domain.PlayerRole
import it.pccalcio.domain.SeasonPlayer
import it.pccalcio.domain.TransferIssue
import it.pccalcio.manager.R

private const val MARKET_GOLD = 0xFFAF8B25.toInt()
private const val MARKET_WINE = 0xFF792C38.toInt()
private const val MARKET_TEAL = 0xFF006179.toInt()
private const val MARKET_PANEL_BLUE = 0xFF304186.toInt()

internal class PurchasePage(
    private val hub: CareerTurn.Hub,
    private val selected: MarketListing? = null,
    private val offer: Long = selected?.askingPrice ?: 0,
    private val completion: Negotiation? = null,
) : ManagerPage {
    internal data class Negotiation(
        val playerName: String, val listings: List<MarketListing?>, val accepted: Boolean, val foreign: Boolean,
    )

    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game, hub, clubTone = MARKET_GOLD)
        val listings = completion?.listings ?: hub.purchaseListings
        marketRows(Box(10, 63, 331, 372), "ACQUISTO GIOCATORE", MARKET_WINE, 0, 20, showSlot = false,
            drawBackground = { emptyListingBands(it) }) { index, row ->
            val listing = listings.getOrNull(index)
            val player = listing?.let { item -> hub.squads.roster(item.sellingClub).firstOrNull { it.id == item.playerId } }
            if (listing == null || player == null) return@marketRows
            val active = completion == null && listing == selected
            fill(row.copy(h = row.h + 1), BLACK)
            rosterRow(game, row.copy(w = row.w - 61), index + 1, player, active, hub.progress.completedMatchdays,
                showSlot = false, statistics = INDIGO)
            marketValue(row, player, listing.askingPrice, active)
            if (completion == null) target(row) { game.show(PurchasePage(hub, listing)) }
            else shade(row, BLACK)
        }
        marketCard(game, hub, 376, 155)
        val offerBox = Box(376, 208, 247, 215)
        marketOfferPanel(offerBox, "Acquisto di:")
        checker(Box(383, 256, 234, 71), PALE, WORKSPACE)
        fill(Box(383, 328, 234, 57), INDIGO)
        checker(Box(383, 386, 234, 30), BLACK, INDIGO)
        val player = selected?.let { listing ->
            hub.squads.roster(listing.sellingClub).firstOrNull { it.id == listing.playerId }
        }
        val name = completion?.playerName ?: player?.let(game::playerName).orEmpty()
        text(name, Box(384, 234, 232, 21), 17, BLACK, Align.CENTER, bold = true, ellipsize = true)
        marketAmount(Box(424, 267, 174, 22), offer.takeIf { selected != null },
            completion == null && offer > offerStep, completion == null && selected != null) { direction ->
            game.show(PurchasePage(hub, selected, (offer + direction.step(offerStep)).coerceAtLeast(offerStep)))
        }
        button(Box(466, 293, 72, 28), "Compra", selected != null && completion == null, accentInitial = true) {
            purchase(game)
        }
        if (completion != null) {
            text(if (completion.accepted) "OFFERTA ACCETTATA" else "OFFERTA REGISTRATA",
                Box(383, 330, 234, 24), 18, align = Align.CENTER, bold = true, shadow = BLACK)
            if (completion.accepted) text("Giocatore comprato", Box(383, 355, 234, 24), 17, YELLOW, Align.CENTER, bold = true)
        }
        bevel(Box(10, 444, 354, 21), BLACK)
        checker(Box(13, 447, 114, 15), MARKET_GOLD, YELLOW)
        fill(Box(128, 447, 142, 15), WHITE)
        text(name, Box(14, 447, 112, 15), 14, BLACK, bold = true, ellipsize = true)
        selected?.let {
            text(game.club(it.sellingClub).name, Box(128, 447, 142, 15), 14, BLACK, Align.CENTER, bold = true)
            val foreign = completion?.foreign ?: player?.foreign ?: false
            text(if (foreign) "STRANIERO" else "NAZIONALE", Box(271, 447, 90, 15), 13, align = Align.CENTER, bold = true)
        }
        foreignLegend(383, 453)
        returnButton { back(game) }
    }

    private fun purchase(game: ManagerGameView) {
        val listing = checkNotNull(selected)
        val (page, message) = when (val code = game.opening.career.purchase(hub, listing, offer)) {
            is CareerTransfer.Accepted -> {
                val name = game.playerName(code.record.player)
                val rows = code.hub.purchaseListings.toMutableList<MarketListing?>().apply {
                    add(hub.purchaseListings.indexOf(listing), null)
                }
                PurchasePage(code.hub, listing, offer, Negotiation(name, rows, true, code.record.player.foreign)) to "$name acquistato."
            }
            is CareerTransfer.Offered -> PurchasePage(code.hub, listing, offer, Negotiation(
                game.playerName(code.proposal.player), code.hub.purchaseListings, false, code.proposal.player.foreign,
            )) to "Offerta registrata."
            is CareerTransfer.Rejected -> this to code.issue.copyText()
            is CareerTransfer.Declined -> PurchasePage(code.hub) to "Offerta rifiutata."
        }
        game.message(page, "Calciomercato", message)
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

internal class SalePage(
    private val hub: CareerTurn.Hub,
    private val initialPlayer: Int? = hub.saleListing?.playerId,
    private val first: Int = 0,
    private val feedback: SaleFeedback? = null,
) : ManagerPage {
    internal data class SaleFeedback(val accepted: Boolean, val askingPrice: Long)

    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game, hub, clubTone = MARKET_GOLD)
        val roster = hub.squads.roster(hub.manager.clubId).associateBy(SeasonPlayer::position)
        val listing = hub.saleListing
        val player = roster.values.firstOrNull { it.id == listing?.playerId }
        marketRows(Box(5, 63, 355, 404), "VENDITA GIOCATORE", MARKET_TEAL, first, 22) { index, row ->
            val item = roster[index + 1]
            val active = item != null && item.id == listing?.playerId
            rosterRow(game, row.copy(w = row.w - 61), index + 1, item, active, hub.progress.completedMatchdays,
                statistics = INDIGO, selectedNameInk = YELLOW)
            marketValue(row, item, item?.transferValue, active)
            if (item != null && item.transferValue != null) target(row) {
                game.show(SalePage(game.opening.career.toggleSaleListing(hub, item.id), initialPlayer, first))
            }
        }
        bevel(Box(359, 91, 19, 376), BLACK)
        bevel(Box(360, 112, 15, 334))
        arrowControl(Box(360, 94, 15, 16), Direction.UP, first > 0) {
            game.show(SalePage(hub, initialPlayer, first - 1, feedback))
        }
        arrowControl(Box(360, 448, 15, 16), Direction.DOWN, first + 22 < (roster.keys.maxOrNull() ?: 0)) {
            game.show(SalePage(hub, initialPlayer, first + 1, feedback))
        }
        marketCard(game, hub, 386, 142)
        marketOfferPanel(Box(386, 197, 247, 90), "Vendita di:")
        fill(Box(393, 245, 234, 35), WORKSPACE)
        text(player?.let(game::playerName).orEmpty(), Box(393, 223, 234, 21), 17, BLACK, Align.CENTER, bold = true)
        marketAmount(Box(434, 253, 173, 22), listing?.askingPrice ?: feedback?.askingPrice, listing != null, listing != null,
            keepArrowsVisible = true) { direction ->
            game.show(SalePage(game.opening.career.adjustAskingPrice(hub, direction), initialPlayer, first))
        }
        bevel(Box(386, 295, 248, 126), BLACK)
        fill(Box(389, 298, 242, 23), MARKET_PANEL_BLUE)
        fill(Box(389, 322, 242, 47), SHADOW)
        checker(Box(389, 370, 242, 48), BLACK, MARKET_PANEL_BLUE)
        text("Migliore offerta", Box(389, 298, 242, 23), 19, align = Align.CENTER, bold = true, shadow = BLACK)
        val bid = listing?.bestOffer
        if (bid != null && player != null) {
            listOf("La squadra ${game.club(bid.buyer).name} ha offerto",
                "L. ${formatNumber(bid.price)} per", game.playerName(player)).forEachIndexed { line, copy ->
                text(copy, Box(391, 323 + line * 14, 238, 14), 12, align = Align.CENTER, face = Face.POSITION)
            }
        } else if (feedback != null) {
            text(if (feedback.accepted) "Offerta accettata" else "Offerta rifiutata",
                Box(391, 329, 238, 35), 19, align = Align.CENTER, bold = true, shadow = BLACK)
        }
        bidControl(Box(408, 380, 88, 28), "Accetta", bid != null, accepts = true) {
            resolve(game, accepted = true)
        }
        bidControl(Box(514, 380, 96, 28), "Rifiuta", bid != null, accepts = false) {
            resolve(game, accepted = false)
        }
        foreignLegend(389, 447)
        returnButton { back(game) }
    }

    private fun RetroCanvas.bidControl(box: Box, caption: String, enabled: Boolean, accepts: Boolean, action: () -> Unit) {
        if (enabled && isPressed(box)) frame(box, WORKSPACE) else bevel(box)
        val edge = box.y + if (accepts) 17 else 10
        val tip = box.y + if (accepts) 9 else 18
        polygon(if (accepts) YELLOW else RED, (box.x + 7) to edge, (box.x + 22) to edge,
            (box.x + 14) to tip, outline = BLACK)
        text(caption, Box(box.x + 28, box.y + 2, box.w - 32, box.h - 4), 12, BLACK, Align.CENTER, bold = true,
            emphasis = 0..0)
        if (enabled) target(box, action) else shade(box.inset(1), SHADOW)
    }

    private fun resolve(game: ManagerGameView, accepted: Boolean) {
        val askingPrice = checkNotNull(hub.saleListing).askingPrice
        when (val result = game.opening.career.resolveSale(hub, accepted)) {
            is CareerTransfer.Accepted -> game.show(SalePage(result.hub, feedback = SaleFeedback(true, askingPrice)))
            is CareerTransfer.Declined -> game.show(SalePage(result.hub, initialPlayer, first, SaleFeedback(false, askingPrice)))
            is CareerTransfer.Offered -> game.message(SalePage(result.hub, initialPlayer, first), "Calciomercato", "Offerta registrata.")
            is CareerTransfer.Rejected -> game.message(this, "Calciomercato", result.issue.copyText())
        }
    }

    override fun back(game: ManagerGameView) {
        val listing = hub.saleListing?.playerId
        if (listing == initialPlayer) {
            game.hub(hub)
            return
        }
        val roster = hub.squads.roster(hub.manager.clubId).associateBy(SeasonPlayer::id)
        val name = roster[initialPlayer ?: listing]?.name.orEmpty().displayPlayerGlyphs()
        val replacement = if (initialPlayer != null) roster[listing]?.name?.displayPlayerGlyphs() else null
        val message = when {
            listing == null -> "\u00e8 stato eliminato dalla lista delle vendite."
            replacement != null -> "\u00e8 stato sostituito nella lista delle vendite da"
            else -> "\u00e8 stato inserito nella lista delle vendite."
        }
        val dialog = if (replacement == null) Box(200, 183, 240, 114) else Box(180, 176, 280, 128)
        game.show(OverlayPage(this) { canvas, _ ->
            with(canvas) {
                modal(dialog, "PC Calcio - VENDITA GIOCATORE")
                val line = Box(dialog.x + 24, dialog.y + 36, dialog.w - 36, 14)
                text(name, line, 12, RED, face = Face.COPY, ellipsize = true)
                text(message, line.copy(y = line.y + 14), 12, BLACK, face = Face.COPY)
                replacement?.let { text(it, line.copy(y = line.y + 28), 12, RED, face = Face.COPY, ellipsize = true) }
                dialogAction(Box(299, dialog.bottom - 31, 43, 22), "Ok") { game.hub(hub) }
            }
        })
    }
}

private fun RetroCanvas.marketRows(
    box: Box, title: String, titleColor: Int, first: Int, count: Int, showSlot: Boolean = true,
    drawBackground: (Box) -> Unit = {}, drawRow: (Int, Box) -> Unit,
) {
    bevel(box, BLACK)
    val body = box.inset(2)
    fill(Box(body.x, 65, body.w, 27), titleColor)
    fill(Box(body.x, 92, body.w, 1), WHITE)
    fill(Box(body.x, 111, body.w, 1), WHITE)
    text(title, Box(body.x + 2, 65, body.w - 4, 27), 18, align = Align.CENTER, face = Face.HEADING)
    val tableWidth = body.w - 1
    rosterHeading(body.x, 94, tableWidth - 61, 17, showSlot)
    val caption = Box(body.x + tableWidth - 61, 94, 61, 17)
    frame(caption, DARK_GREEN)
    text("PREZZO", caption, 13, align = Align.CENTER, bold = true, shadow = BLACK)
    drawBackground(Box(body.x, 113, tableWidth, count * 16 - 1))
    repeat(count) { row -> drawRow(first + row, Box(body.x, 113 + 16 * row, tableWidth, 15)) }
}

private fun RetroCanvas.emptyListingBands(body: Box) {
    fill(Box(body.x + 1, body.y, 114, body.h), MARKET_PANEL_BLUE)
    checker(Box(body.x + 116, body.y, 119, body.h), BLACK, MARKET_PANEL_BLUE)
    fill(Box(body.x + 236, body.y, 29, body.h), MARKET_PANEL_BLUE)
    fill(Box(body.x + 267, body.y, 59, body.h), MARKET_PANEL_BLUE)
    for (x in body.x + 135..body.x + 215 step 20) fill(Box(x, body.y, 1, body.h), BLACK)
    for (y in body.y + 15 until body.bottom step 16) fill(Box(body.x, y, body.w, 1), BLACK)
}

private fun RetroCanvas.marketValue(row: Box, player: SeasonPlayer?, amount: Long?, selected: Boolean) {
    val box = Box(row.right - 61, row.y, 61, row.h)
    fill(box, BLACK)
    val cell = box.inset(1)
    when {
        selected -> fill(cell, WHITE)
        player == null -> fill(cell, INDIGO)
        player.goalkeeper -> checker(cell, WHITE, PALE)
        player.coaching?.role == PlayerRole.FORWARD -> fill(cell, SKY)
        player.coaching?.role == PlayerRole.MIDFIELDER -> checker(cell, PALE, SKY)
        else -> fill(cell, PALE)
    }
    amount?.let { text(millions(it), cell, 11, BLACK, Align.CENTER, face = Face.TILE) }
}

private fun RetroCanvas.marketCard(game: ManagerGameView, hub: CareerTurn.Hub, x: Int, y: Int) {
    managerCard(game, hub, Box(x + 25, 63, 199, 67))
    bevel(Box(x, y, 248, 46), BLACK)
    fill(Box(x + 1, y + 1, 39, 44), PAPER)
    drawable(game.illustration(R.drawable.manager_market_safe), Box(x + 2, y + 2, 37, 41))
    val caption = Box(x + 41, y + 1, 206, 20)
    val value = Box(x + 41, y + 22, 206, 23)
    checker(caption, MARKET_GOLD, YELLOW)
    checker(value, INDIGO, BLACK)
    text("Disponibilita'", caption, 19, align = Align.CENTER, bold = true, shadow = SHADOW)
    text(formatNumber(checkNotNull(hub.finance).cash), value, 18, align = Align.CENTER, face = Face.SCORE)
}

private fun RetroCanvas.marketOfferPanel(box: Box, title: String) {
    bevel(box)
    val inner = box.inset(6)
    fill(inner, BLACK)
    text(title, Box(inner.x, inner.y, inner.w, 20), 14, align = Align.CENTER, bold = true)
    checker(Box(inner.x + 1, inner.y + 20, inner.w - 2, 21), PAPER, PALE)
}

private fun RetroCanvas.marketAmount(
    box: Box, value: Long?, minus: Boolean, plus: Boolean, keepArrowsVisible: Boolean = false,
    adjust: (Adjustment) -> Unit,
) {
    text("PER", Box(box.x - 29, box.y, 24, box.h), 14, bold = true, shadow = BLACK)
    frame(box, RED)
    text(value?.let(::millions).orEmpty(), Box(box.x + 21, box.y + 1, box.w - 42, box.h - 2),
        18, align = Align.CENTER, face = Face.SCORE)
    arrowControl(box.copy(w = 21), Direction.LEFT, minus, keepArrowsVisible) { adjust(Adjustment.DECREASE) }
    arrowControl(box.copy(x = box.right - 21, w = 21), Direction.RIGHT, plus, keepArrowsVisible) {
        adjust(Adjustment.INCREASE)
    }
}

private fun RetroCanvas.foreignLegend(x: Int, y: Int) {
    oval(Box(x, y, 5, 5), RED)
    text("Straniero", Box(x + 8, y - 4, 84, 14), 13, BLACK, bold = true)
}

private const val offerStep = 10_000_000L

private fun TransferIssue.copyText() = when (this) {
    TransferIssue.SAME_CLUB -> "Non puoi acquistare un tuo giocatore."
    TransferIssue.NO_PLAYER, TransferIssue.NOT_LISTED -> "Il giocatore non e piu in vendita."
    TransferIssue.NO_OFFER -> "Non ci sono offerte."
    TransferIssue.INSUFFICIENT_FUNDS -> "Disponibilita insufficiente."
    TransferIssue.SQUAD_LIMIT -> "Non ci sono posti disponibili nella rosa."
    TransferIssue.ALREADY_NEGOTIATED -> "Hai gia trattato in questa giornata."
}

internal class NewsPage(
    private val hub: CareerTurn.Hub,
    private val filter: NewsCategory = NewsCategory.MARKET,
    private val first: Int = 0,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        HubPage(game.flow.showHub(hub)).draw(ui, game)
        targets.clear()
        fill(Box(148, 76, 352, 320), BLACK)
        frame(Box(144, 72, 351, 320), SHADOW)
        fill(Box(145, 74, 347, 315), WHITE)
        fill(Box(147, 76, 346, 313), WORKSPACE)
        fill(Box(149, 78, 340, 288), WHITE)
        fill(Box(150, 365, 341, 2), BLACK)
        text("PC CALCIO", Box(163, 80, 173, 49), 47, RED, face = Face.WORDMARK, shadow = 0xFFE7AA75.toInt())
        football(Box(336, 85, 29, 34))
        text("News", Box(370, 87, 112, 40), 36, FIELD_GREEN, face = Face.WORDMARK, shadow = PAPER, outline = DARK_GREEN)
        checker(Box(164, 127, 231, 2), DEEP_BLUE, SKY)
        text("giornata ${hub.fixture.matchday}", Box(165, 129, 100, 18), 12, SHADOW, face = Face.TILE)
        val incoming = hub.incomingOfferArticle().takeIf { filter == NewsCategory.MARKET }
        val articles = hub.news(filter).filter { it.isVisible(hub.progress.completedMatchdays) }
            .sortedBy { it != incoming }
        val visible = 5
        frame(Box(153, 151, 328, 203), WHITE, SKY)
        repeat(visible) { offset ->
            val news = articles.getOrNull(first + offset) ?: return@repeat
            val lines = news.articleLines(game.club(news.clubId).name, news.relatedClubId?.let { game.club(it).name })
            val y = 156 + offset * 39
            val ink = if (news == incoming || news.marketAction == MarketNewsAction.PURCHASED && news.clubId == hub.manager.clubId)
                DARK_GREEN else SHADOW
            if (offset % 2 == 0) checker(Box(160, y, 296, 39), WHITE, PAPER)
            lines.forEachIndexed { line, copy ->
                text(copy, Box(161, y + line * 13, 291, 13), 10, ink, face = Face.POSITION, ellipsize = true)
            }
        }
        fill(Box(457, 153, 23, 201), WORKSPACE)
        fill(Box(459, 154, 19, 199), BLACK)
        bevel(Box(460, 172, 17, 162))
        arrowControl(Box(460, 155, 17, 17), Direction.UP, first > 0, alwaysShowArrow = true) {
            game.show(NewsPage(hub, filter, first - 1))
        }
        arrowControl(Box(460, 335, 17, 17), Direction.DOWN, first + visible < articles.size, alwaysShowArrow = true) {
            game.show(NewsPage(hub, filter, first + 1))
        }
        listOf("Mercato", "Squalifiche", "Infortuni").zip(NewsCategory.entries).forEachIndexed { index, (title, category) ->
            val box = Box(152 + index * 76, 370, 69, 15)
            val active = filter == category
            frame(box, if (isPressed(box)) DEEP_BLUE else SKY, PALE)
            oval(Box(box.x + 3, box.y + 4, 9, 9), if (active) RED else BLACK)
            oval(Box(box.x + 5, box.y + 5, 4, 4), if (active) 0xFFFFB63A.toInt() else SKY)
            text(title, Box(box.x + 15, box.y, 52, 15), 10, align = Align.CENTER, face = Face.POSITION)
            target(box) {
                game.show(NewsPage(hub, category))
            }
        }
        button(Box(407, 369, 74, 20), "Ritorna", accentInitial = true) { back(game) }
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

internal fun CareerNews.isVisible(publishedDay: Int): Boolean =
    matchday <= publishedDay || (category == NewsCategory.MARKET &&
        (matchday == 1 || marketAction != null && marketAction != MarketNewsAction.LISTED))

internal fun CareerTurn.Hub.incomingOfferArticle(): CareerNews? {
    val listing = saleListing ?: return null
    val offer = listing.bestOffer ?: return null
    val player = squads.roster(manager.clubId).firstOrNull { it.id == listing.playerId } ?: return null
    return news(NewsCategory.MARKET).lastOrNull {
        it.marketAction == MarketNewsAction.BID_PLACED && it.relatedClubId == manager.clubId &&
            it.clubId == offer.buyer && it.amount == offer.price && it.playerName == player.name
    }
}

internal fun CareerNews.articleLines(club: String, other: String?): List<String> = buildList {
    val player = playerName.orEmpty().displayPlayerGlyphs()
    val day = "Nella giornata $matchday,"
    when (category) {
        NewsCategory.SUSPENSIONS -> {
            add("$day $player della squadra $club")
            val matches = when (duration) {
                null -> ""
                1 -> " per una partita"
                else -> " per $duration partite"
            }
            add("\u00e8 stato squalificato$matches")
            when (absence) {
                AbsenceCause.RED_CARD, AbsenceCause.DOUBLE_YELLOW -> add("per espulsione")
                AbsenceCause.ACCUMULATED_YELLOWS -> add("per somma di ammonizioni")
                else -> Unit
            }
        }
        NewsCategory.INJURIES -> {
            add("$day $player della squadra $club")
            val context = when (injuryContext) {
                InjuryContext.MATCH -> " durante la partita"
                InjuryContext.TRAINING -> " durante l'allenamento"
                null -> ""
            }
            add("si \u00e8 infortunato$context")
        }
        NewsCategory.MARKET -> {
            add("$day la squadra $club")
            val action = when (marketAction) {
                MarketNewsAction.PURCHASED -> "ha comprato $player"
                MarketNewsAction.BID_PLACED -> "ha effettuato un'offerta per $player"
                MarketNewsAction.BID_ACCEPTED -> "ha ceduto $player"
                MarketNewsAction.BID_REJECTED -> "ha rifiutato l'offerta${other?.let { " di $it" }.orEmpty()} per $player"
                MarketNewsAction.LISTED -> "ha messo in vendita $player"
                null -> player
            }
            add(action)
            if (marketAction != MarketNewsAction.BID_REJECTED) {
                amount?.let { add("per ${formatNumber(it / 1_000_000L)} milioni") }
            }
        }
    }
}

internal fun ManagerGameView.message(returnTo: ManagerPage, title: String, message: String) {
    show(OverlayPage(returnTo) { ui, _ -> ui.acknowledgement(title, message) { show(returnTo) } })
}
