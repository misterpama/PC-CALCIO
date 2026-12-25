package it.pccalcio.manager.ui

import it.pccalcio.domain.Adjustment
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.PriceControl
import it.pccalcio.domain.ResultBonus
import java.text.NumberFormat
import java.util.Locale

internal fun formatNumber(value: Number): String = NumberFormat.getIntegerInstance(Locale.ITALY).format(value.toLong())
internal fun lire(value: Number) = "L. ${formatNumber(value)}"

internal class CashPage(private val hub: CareerTurn.Hub) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game, hub)
        heading("RENDICONTO DI CASSA")
        managerCard(game, hub, Box(21, 84, 200, 68))
        val account = checkNotNull(hub.finance)
        val statement = hub.weeklyCash
        val prior = statement?.previous ?: account
        val receipts = listOf(
            Ledger("Incassi biglietti", statement?.ticketRevenue ?: 0L),
            Ledger("Pubblicita", statement?.advertisingRevenue ?: 0L),
            Ledger("Diritti televisivi", statement?.televisionRevenue ?: 0L),
            Ledger("Cessione giocatori", prior.sold),
        )
        val expenses = listOf(
            Ledger("Acquisto giocatori", prior.purchased),
            Ledger("Spese di gestione", statement?.operatingExpense ?: 0),
            Ledger("Premio squadra", statement?.resultBonus ?: 0),
            Ledger("Interessi passivi", statement?.interest ?: 0),
            Ledger("Rata credito", statement?.installment ?: 0),
        )
        readout(Box(318, 98, 296, 25), "CASSA PRECEDENTE", lire(prior.priorCash))
        readout(Box(318, 130, 296, 25), "CREDITO PRECEDENTE", lire(prior.credit))
        ledger(Box(23, 170, 289, 177), "ENTRATE", receipts, BLACK)
        ledger(Box(326, 170, 289, 177), "USCITE", expenses, RED)
        val outstanding = statement?.current ?: account
        val reportedCash = if (statement == null) account.cash else prior.cash +
            statement.ticketRevenue + statement.advertisingRevenue + statement.televisionRevenue -
            statement.operatingExpense - statement.resultBonus - statement.interest - statement.installment
        panel(Box(145, 352, 340, 96), "BILANCIO")
        readout(Box(150, 378, 330, 21), "DISPONIBILITA", lire(reportedCash))
        readout(Box(150, 400, 330, 21), "CREDITO", lire(outstanding.credit), RED)
        readout(Box(150, 422, 330, 21), "CASSA", lire(reportedCash))
        returnButton { back(game) }
    }

    private fun RetroCanvas.ledger(box: Box, title: String, rows: List<Ledger>, color: Int) {
        panel(box, title)
        rows.forEachIndexed { index, (label, amount) ->
            val y = box.y + 27 + index * 23
            val background = if (index % 2 == 0) PALE else PAPER
            frame(Box(box.x + 4, y, box.w - 8, 22), background)
            text(label, Box(box.x + 8, y, 128, 22), 13, BLACK, bold = true)
            text(lire(amount), Box(box.x + 137, y, box.w - 149, 22), 14, color, Align.RIGHT, bold = true)
        }
        readout(Box(box.x + 4, box.bottom - 28, box.w - 8, 23), "TOTALE", lire(rows.sumOf { it.amount.toDouble() }), YELLOW)
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
    private data class Ledger(val label: String, val amount: Number)
}

internal class FinancePage(
    private val hub: CareerTurn.Hub,
    private val borrowDraft: Long = 0,
    private val repayDraft: Long = 0,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game, hub)
        heading("DECISIONI ECONOMICHE")
        managerCard(game, hub, Box(19, 87, 200, 68))
        val finance = checkNotNull(hub.finance)
        val career = game.opening.career
        val isHome = hub.fixture.homeId == hub.manager.clubId
        readout(Box(237, 92, 376, 24), "DISPONIBILITA", lire(finance.cash))
        readout(Box(237, 122, 376, 24), "CREDITO", lire(finance.credit), RED)
        val prices = hub.financeDecisions.venue ?: finance.venue
        listOf(
            Triple("BIGLIETTI", PriceControl.TICKETS, prices.ticketPrice),
            Triple("PUBBLICITA", PriceControl.ADVERTISING, prices.advertisingPrice),
        ).forEachIndexed { index, (label, field, value) ->
            val x = 30 + index * 320
            panel(Box(x, 161, 259, 83), label)
            stepper(Box(x + 30, 196, 199, 25), if (isHome) lire(value) else "", isHome, isHome) { direction ->
                game.show(FinancePage(career.adjustVenuePrice(hub, field, direction), borrowDraft, repayDraft))
            }
            if (!isHome) shade(Box(x + 3, 187, 253, 54), BLACK)
        }
        val creditStep = 100_000_000L
        val borrowLimit = (finance.operatingBase / 2 - finance.credit).coerceAtLeast(0.0).toLong() / creditStep * creditStep
        val repayLimit = finance.credit.toLong() / creditStep * creditStep
        val borrow = borrowDraft.coerceAtMost(borrowLimit)
        val repay = repayDraft.coerceAtMost(repayLimit)
        val canBorrow = borrow < borrowLimit
        val canRepay = repay < repayLimit
        panel(Box(24, 252, 187, 81), "AUMENTA CREDITO")
        stepper(Box(31, 278, 173, 20), millions(borrow), borrow > 0, canBorrow) { direction ->
            game.show(FinancePage(hub, borrow + direction.step(creditStep), repay))
        }
        button(Box(69, 303, 98, 23), "OK", borrow > 0) {
            game.show(FinancePage(career.borrowCredit(hub, borrow), repayDraft = repay))
        }
        panel(Box(428, 252, 187, 81), "RESTITUISCI")
        stepper(Box(435, 278, 173, 20), millions(repay), repay > 0, canRepay) { direction ->
            game.show(FinancePage(hub, borrow, repay + direction.step(creditStep)))
        }
        button(Box(472, 303, 98, 23), "OK", repay > 0) {
            game.show(FinancePage(career.repayCredit(hub, repay), borrow))
        }
        panel(Box(221, 252, 198, 81), "SETTIMANE")
        val weeks = finance.repaymentWeeks
        stepper(Box(232, 278, 176, 24), "$weeks", weeks > 1, weeks < 35 - hub.fixture.matchday) { direction ->
            val next = (weeks + direction.step(1).toInt()).coerceIn(1, 35 - hub.fixture.matchday)
            game.show(FinancePage(career.changeRepaymentTerm(hub, next), borrow, repay))
        }
        listOf(ResultBonus.WIN to hub.financeDecisions.winBonus, ResultBonus.DRAW to hub.financeDecisions.drawBonus)
            .forEachIndexed { index, (kind, value) ->
                val x = 22 + index * 325
                panel(Box(x, 341, 272, 62), if (kind == ResultBonus.WIN) "PREMIO VITTORIA" else "PREMIO PAREGGIO")
                stepper(Box(x + 17, 370, 238, 25), millions(value), value > 0, value < finance.operatingBase / 30) { direction ->
                    game.show(FinancePage(career.adjustMatchBonus(hub, kind, direction), borrow, repay))
                }
            }
        listOf(hub.fixture.homeId, hub.fixture.awayId).forEachIndexed { index, club ->
            val x = 183 + index * 133
            val y = 412
            frame(Box(x, y, 133, 56), BLUE)
            text(if (index == 0) "IN CASA" else "OSPITE", Box(x, y, 133, 14), 11, align = Align.CENTER, bold = true)
            text(game.club(club).name, Box(x, y + 14, 133, 14), 13, YELLOW, Align.CENTER, bold = true)
            val manager = hub.participants.firstOrNull { it.manager.clubId == club }?.manager?.name ?: game.club(club).coach
            text(manager, Box(x, y + 28, 133, 14), 12, align = Align.CENTER)
            val rank = hub.standings().rows.firstOrNull { it.standing.clubId == club }?.standing?.rank
            rank?.let { text("POSIZIONE: $it", Box(x, y + 42, 133, 14), 11, align = Align.CENTER) }
        }
        returnButton { back(game) }
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

internal fun RetroCanvas.heading(title: String) {
    val b = Box(2, 60, 636, 24)
    fill(b, BLUE)
    shade(b, 0xFF10109B.toInt())
    text(title, b, 21, align = Align.CENTER, bold = true, shadow = BLACK)
}

internal fun RetroCanvas.stepper(box: Box, value: String, minus: Boolean = true, plus: Boolean = true, step: (Adjustment) -> Unit) {
    val width = box.h
    frame(box, WHITE)
    button(Box(box.x, box.y, width, box.h), "-", minus) { step(Adjustment.DECREASE) }
    button(Box(box.right - width, box.y, width, box.h), "+", plus) { step(Adjustment.INCREASE) }
    text(value, Box(box.x + width + 3, box.y + 1, box.w - 2 * width - 6, box.h - 2), 13,
        BLUE, Align.CENTER, bold = true)
}

internal fun Adjustment.step(value: Long) = if (this == Adjustment.INCREASE) value else -value
internal fun millions(value: Number) = "${formatNumber(value.toLong() / 1_000_000L)} ml."
