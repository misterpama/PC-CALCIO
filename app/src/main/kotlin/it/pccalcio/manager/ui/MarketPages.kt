package it.pccalcio.manager.ui

import it.pccalcio.domain.CareerNews
import it.pccalcio.domain.CareerTransfer
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.MarketListing
import it.pccalcio.domain.MarketNewsAction
import it.pccalcio.domain.NewsCategory
import it.pccalcio.domain.SeasonPlayer
import it.pccalcio.domain.TransferIssue
import it.pccalcio.manager.R

internal class PurchasePage(
    private val hub: CareerTurn.Hub,
    private val selected: MarketListing? = null,
    private val offer: Long = selected?.askingPrice ?: 0,
    private val completion: Negotiation? = null,
) : ManagerPage {
    internal data class Negotiation(val playerName: String, val listings: List<MarketListing?>)

    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game, hub)
        heading("CALCIOMERCATO - COMPRARE")
        val listings = completion?.listings ?: hub.purchaseListings
        marketRoster("GIOCATORI IN VENDITA", 0, listings.size, {}) { index, row ->
            val listing = listings.getOrNull(index)
            val player = listing?.let { item -> hub.squads.roster(item.sellingClub).firstOrNull { it.id == item.playerId } }
            rosterRow(game, Box(row.x, row.y, row.w - 65, row.h), index + 1, player,
                completion == null && listing != null && listing == selected)
            listing?.let { marketValue(row, it.askingPrice) }
            if (listing != null) {
                if (completion == null) target(row) { game.show(PurchasePage(hub, listing)) }
                else shade(row, SHADOW)
            }
        }
        marketCard(game, hub)
        panel(Box(382, 194, 234, 176), "OFFERTA")
        selected?.let { listing ->
            val name = completion?.playerName ?: hub.squads.roster(listing.sellingClub)
                .firstOrNull { it.id == listing.playerId }?.let(game::playerName)
            text(name.orEmpty(), Box(389, 220, 220, 22), 16, YELLOW, Align.CENTER, bold = true)
            readout(Box(392, 244, 212, 19), "SOCIETA", game.club(listing.sellingClub).name)
            readout(Box(392, 266, 212, 19), "RICHIESTA", millions(listing.askingPrice))
        }
        stepper(Box(392, 289, 212, 24), if (offer > 0) millions(offer) else "",
            completion == null && offer > offerStep, completion == null && selected != null) { direction ->
            game.show(PurchasePage(hub, selected, (offer + direction.step(offerStep)).coerceAtLeast(offerStep)))
        }
        button(Box(446, 330, 104, 27), "Compra", selected != null && completion == null) { purchase(game) }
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
                PurchasePage(code.hub, listing, offer, Negotiation(name, rows)) to "$name acquistato."
            }
            is CareerTransfer.Offered -> PurchasePage(code.hub, listing, offer,
                Negotiation(game.playerName(code.proposal.player), code.hub.purchaseListings)) to "Offerta registrata."
            is CareerTransfer.Rejected -> this to code.issue.copyText()
            is CareerTransfer.Declined -> PurchasePage(code.hub) to "Offerta rifiutata."
        }
        game.message(page, "Calciomercato", message)
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

internal class SalePage(
    private val hub: CareerTurn.Hub,
    private val selected: Int? = hub.saleListing?.playerId,
    private val first: Int = 0,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game, hub)
        heading("CALCIOMERCATO - VENDERE")
        val roster = hub.squads.roster(hub.manager.clubId).sortedBy(SeasonPlayer::position)
        val player = roster.firstOrNull { it.id == selected }
        val listing = hub.saleListing
        val listed = listing != null && listing.playerId == selected
        marketRoster("ROSA", first, roster.size, { game.show(SalePage(hub, selected, it)) }) { index, row ->
            val item = roster.getOrNull(index)
            rosterRow(game, Box(row.x, row.y, row.w - 65, row.h), item?.position ?: index + 1, item, item != null && item.id == selected)
            val price = if (item != null && item.id == listing?.playerId) listing.askingPrice else item?.transferValue
            price?.let { marketValue(row, it) }
            if (item != null) target(row) { game.show(SalePage(hub, item.id, first)) }
        }
        marketCard(game, hub)
        panel(Box(382, 194, 234, 104), "RICHIESTA")
        text(player?.let(game::playerName).orEmpty(), Box(389, 220, 220, 17), 16, YELLOW, Align.CENTER, bold = true)
        val value = if (listed) listing.askingPrice else player?.transferValue
        stepper(Box(392, 238, 212, 21), value?.let(::millions).orEmpty(), listed, listed) { direction ->
            game.show(SalePage(game.opening.career.adjustAskingPrice(hub, direction), selected, first))
        }
        button(Box(419, 262, 157, 27), if (listed) "Ritira dal mercato" else "Metti in vendita", player?.transferValue != null) {
            val next = game.opening.career.toggleSaleListing(hub, checkNotNull(player).id)
            val newPage = SalePage(next, selected, first)
            game.message(newPage, "Calciomercato", when {
                next.saleListing?.playerId == player.id -> "${player.name.orEmpty()} e in vendita."
                listed -> "${player.name.orEmpty()} ritirato dal mercato."
                else -> "Non ci sono posti disponibili nel mercato."
            })
        }
        panel(Box(382, 305, 234, 115), "MIGLIORE OFFERTA")
        val bid = listing?.bestOffer?.takeIf { listed }
        bid?.let { readout(Box(391, 337, 216, 24), game.club(it.buyer).name, millions(it.price)) }
        button(Box(391, 381, 98, 27), "Accetta", bid != null) { resolve(game, accepted = true) }
        button(Box(505, 381, 102, 27), "Rifiuta", bid != null) { resolve(game, accepted = false) }
        returnButton { back(game) }
    }

    private fun resolve(game: ManagerGameView, accepted: Boolean) {
        val (next, message) = when (val result = game.opening.career.resolveSale(hub, accepted)) {
            is CareerTransfer.Accepted -> SalePage(result.hub) to "${result.record.player.name.orEmpty()} ceduto."
            is CareerTransfer.Declined -> SalePage(result.hub, selected, first) to "Offerta rifiutata."
            is CareerTransfer.Offered -> SalePage(result.hub, selected, first) to "Offerta registrata."
            is CareerTransfer.Rejected -> this to result.issue.copyText()
        }
        game.message(next, "Calciomercato", message)
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

private fun RetroCanvas.marketRoster(
    title: String, first: Int, size: Int, shift: (Int) -> Unit, drawRow: (Int, Box) -> Unit,
) {
    panel(Box(14, 93, 354, 351), title)
    rosterHeading(18, 118, 253, 19)
    frame(Box(271, 118, 65, 19), 0xFF188614.toInt())
    text("VALORE", Box(271, 118, 65, 19), 12, align = Align.CENTER, bold = true)
    repeat(marketRows) { row -> drawRow(first + row, Box(18, 138 + 15 * row, 318, 15)) }
    button(Box(340, 138, 20, 23), "^", first > 0) { shift(first - 1) }
    button(Box(340, 414, 20, 23), "v", first < lastPage(size)) { shift(first + 1) }
}

private fun RetroCanvas.marketValue(row: Box, amount: Long) {
    val box = Box(row.right - 65, row.y, 65, row.h)
    frame(box, BLUE)
    text(millions(amount), box.inset(2), 11, WHITE, Align.RIGHT, face = Face.FIGURE)
}

private fun RetroCanvas.marketCard(game: ManagerGameView, hub: CareerTurn.Hub) {
    managerCard(game, hub, Box(382, 86, 234, 68))
    frame(Box(382, 156, 234, 35), PAPER)
    drawable(game.illustration(R.drawable.manager_market_safe), Box(385, 158, 28, 31))
    readout(Box(416, 156, 200, 35), "CASSA", lire(checkNotNull(hub.finance).cash))
}

private const val offerStep = 10_000_000L
private const val marketRows = 20
private fun lastPage(size: Int) = (size - marketRows).coerceAtLeast(0)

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
        modal(Box(132, 79, 376, 322), "PC CALCIO News")
        val masthead = Box(144, 110, 352, 27)
        frame(masthead, BLUE)
        text("GIORNATA ${hub.fixture.matchday}", masthead, 16, YELLOW, Align.CENTER, bold = true)
        val articles = hub.news(filter)
        frame(Box(144, 142, 352, 192), WHITE)
        repeat(6) { offset ->
            val news = articles.getOrNull(first + offset) ?: return@repeat
            val lines = news.copyText(game)
            val x = 150
            val y = 147 + offset * 30
            text(lines.first, Box(x, y, 315, 14), 13, BLUE, bold = true)
            text(lines.second, Box(x, y + 14, 315, 14), 12,
                if (news.marketAction == MarketNewsAction.PURCHASED) 0xFF186914.toInt() else BLACK)
        }
        button(Box(471, 145, 22, 22), "^", first > 0) { game.show(NewsPage(hub, filter, first - 1)) }
        button(Box(471, 308, 22, 22), "v", first + 6 < articles.size) { game.show(NewsPage(hub, filter, first + 1)) }
        listOf("Mercato", "Squalifiche", "Infortuni").zip(NewsCategory.entries).forEachIndexed { index, (title, category) ->
            button(Box(144 + index * 87, 339, 84, 24), title, color = if (filter == category) SKY else PAPER) {
                game.show(NewsPage(hub, category))
            }
        }
        button(Box(401, 368, 87, 24), "Ritorna") { back(game) }
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

private fun CareerNews.copyText(game: ManagerGameView): Pair<String, String> {
    val club = game.club(clubId).name
    val other = relatedClubId?.let { game.club(it).name }.orEmpty()
    val value = amount?.let(::lire).orEmpty()
    val action = when (category) {
        NewsCategory.SUSPENSIONS -> "Squalificato per ${duration ?: 1} giorn."
        NewsCategory.INJURIES -> "Infortunato per ${duration ?: 1} giorn."
        NewsCategory.MARKET -> when (marketAction) {
            MarketNewsAction.PURCHASED -> "Acquisto da $other per $value"
            MarketNewsAction.BID_PLACED -> "Offerta a $other: $value"
            MarketNewsAction.BID_ACCEPTED -> "Cessione a $other per $value"
            MarketNewsAction.BID_REJECTED -> "Offerta di $other rifiutata"
            MarketNewsAction.LISTED -> "In vendita per $value"
            null -> value
        }
    }
    return "$club - ${playerName.orEmpty()}" to action
}

internal fun ManagerGameView.message(returnTo: ManagerPage, title: String, message: String) {
    show(OverlayPage(returnTo) { ui, _ -> ui.acknowledgement(title, message) { show(returnTo) } })
}
