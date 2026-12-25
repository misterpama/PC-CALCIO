package it.pccalcio.manager.ui

import it.pccalcio.domain.Adjustment
import it.pccalcio.domain.CareerTurn
import it.pccalcio.domain.PriceControl
import it.pccalcio.domain.ResultBonus
import java.text.NumberFormat
import java.util.Locale

internal fun formatNumber(value: Number): String = NumberFormat.getIntegerInstance(Locale.ITALY).format(value.toLong())
internal fun lire(value: Number) = "L. ${formatNumber(value)}"

private const val ACCOUNT_BLUE = 0xFF3861AA.toInt()
private const val FINANCE_INDIGO = 0xFF304186.toInt()
private const val LEDGER_DIVIDER = 0xFF5579B2.toInt()

internal class CashPage(private val hub: CareerTurn.Hub) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game, hub)
        financeHeading("RESOCONTO DI CASSA SETTIMANALE")
        financeIdentity(game, hub, 119, 111)
        val account = checkNotNull(hub.finance)
        val statement = hub.weeklyCash
        val prior = statement?.previous ?: account
        val receipts = listOf(
            Ledger("BIGLIETTI E ABBONAM.", statement?.ticketRevenue ?: 0L),
            Ledger("PUBBLICITA'", statement?.advertisingRevenue ?: 0L),
            Ledger("TRASMISSIONE TV", statement?.televisionRevenue ?: 0L),
            Ledger(null, 0),
            Ledger("VENDITA GIOCATORI", prior.sold),
        )
        val expenses = listOf(
            Ledger("SPESE GENERALI", statement?.operatingExpense ?: 0),
            Ledger("PREMI", statement?.resultBonus ?: 0),
            Ledger("INTERESSI", statement?.interest ?: 0),
            Ledger("RESTITUZIONE CREDITO", statement?.installment ?: 0),
            Ledger("ACQUISTO GIOCATORI", prior.purchased),
        )
        statementField(Box(318, 98, 296, 25), 159, "CASSA PRECEDENTE", prior.priorCash)
        statementField(Box(318, 130, 296, 25), 159, "CREDITO PRECEDENTE", prior.credit)
        bevel(Box(21, 170, 593, 168), BLACK)
        fill(Box(317, 172, 1, 164), WHITE)
        ledger(24, "ENTRATE", receipts, BLACK)
        ledger(319, "USCITE", expenses, RED)
        val outstanding = statement?.current ?: account
        val reportedCash = if (statement == null) account.cash else prior.cash +
            statement.ticketRevenue + statement.advertisingRevenue + statement.televisionRevenue -
            statement.operatingExpense - statement.resultBonus - statement.interest - statement.installment
        bevel(Box(145, 351, 340, 92), BLACK)
        text("BILANCIO", Box(148, 352, 334, 22), 18, align = Align.CENTER, bold = true)
        balanceRow("DISPONIBILITA'", reportedCash, 374, 25, WHITE, PAPER)
        balanceRow("CREDITO", outstanding.credit, 401, 19, SKY, PALE)
        balanceRow("CASSA", reportedCash, 421, 19, PALE, WHITE)
        leagueWordmark(55, 440)
        returnButton(Box(542, 430, 73, 25)) { back(game) }
    }

    private fun RetroCanvas.ledger(x: Int, title: String, rows: List<Ledger>, color: Int) {
        val bar = Box(x, 173, 292, 19)
        fill(bar, FIELD_GREEN)
        fill(bar.copy(h = 1), LIME)
        fill(bar.copy(y = bar.bottom - 1, h = 1), DARK_GREEN)
        text(title, bar, 17, YELLOW, Align.CENTER, bold = true, shadow = BLACK)
        rows.zip(listOf(193, 213, 237, 257, 281)).forEach { (row, y) ->
            fill(Box(x, y, 292, 19), PAPER)
            val label = row.label ?: return@forEach
            text(label, Box(x + 2, y, 148, 19), 13, BLACK, Align.RIGHT, bold = true)
            val box = Box(x + 160, y + 3, 126, 13)
            fill(box, WHITE)
            val value = if (label == "TRASMISSIONE TV" && row.amount.toLong() != 0L) lire(row.amount) else formatNumber(row.amount)
            text(value, box, 12, color, Align.CENTER, face = Face.SCORE)
        }
        fill(Box(x, 233, 292, 3), LEDGER_DIVIDER)
        fill(Box(x, 277, 292, 3), LEDGER_DIVIDER)
        fill(Box(x, 301, 292, 8), FINANCE_INDIGO)
        fill(Box(x, 310, 292, 25), PALE)
        text("TOTALE", Box(x + 28, 310, 79, 25), 17, align = Align.CENTER, bold = true)
        val total = Box(x + 107, 314, 179, 18)
        fill(total, if (color == BLACK) SKY else WHITE)
        text(formatNumber(rows.sumOf { it.amount.toDouble() }), total, 18, color, Align.CENTER, face = Face.FIGURE)
    }

    private fun RetroCanvas.balanceRow(label: String, amount: Number, y: Int, height: Int, base: Int, inkWell: Int) {
        fill(Box(148, y, 334, height), base)
        text(label, Box(156, y, 136, height), if (height == 25) 16 else 13,
            if (height == 25) SHADOW else BLACK, Align.RIGHT, bold = true)
        val value = Box(305, y + 3, if (height == 25) 174 else 123, height - 6)
        fill(value, inkWell)
        text(formatNumber(amount), value, if (height == 25) 18 else 12, BLACK, Align.CENTER, face = Face.SCORE)
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
    private data class Ledger(val label: String?, val amount: Number)
}

private fun RetroCanvas.financeHeading(title: String) {
    val box = Box(2, 60, 636, 18)
    fill(box, FINANCE_INDIGO)
    text(title, box, 17, align = Align.CENTER, face = Face.HEADING, shadow = BLACK)
}

private fun RetroCanvas.financeIdentity(game: ManagerGameView, hub: CareerTurn.Hub, x: Int, y: Int) {
    val crest = Box(54, 90, 52, 68)
    fill(crest.copy(x = 56, y = 92), SHADOW)
    fill(crest, WHITE)
    image(game.badge(hub.manager.clubId), crest)
    val name = Box(x, y, 168, 17)
    val club = name.copy(y = name.bottom)
    fill(name, BLACK)
    fill(club, WHITE)
    text(hub.manager.name, name.inset(1), 14, PALE, Align.CENTER, bold = true, ellipsize = true)
    text(game.club(hub.manager.clubId).name, club, 14, BLACK, Align.CENTER, bold = true)
}

private fun RetroCanvas.statementField(box: Box, labelWidth: Int, label: String, amount: Number, tint: Int = BLACK) {
    bevel(box, BLACK)
    val caption = Box(box.x + 3, box.y + 3, labelWidth, 19)
    val value = Box(caption.right, caption.y, box.right - caption.right - 3, 19)
    fill(caption, ACCOUNT_BLUE)
    fill(value, WHITE)
    text(label, caption.inset(2), 13, align = Align.CENTER, bold = true)
    text(formatNumber(amount), value.inset(1), 12, tint, Align.CENTER, face = Face.SCORE)
}

internal class FinancePage(
    private val hub: CareerTurn.Hub,
    private val borrowDraft: Long = 0,
    private val repayDraft: Long = 0,
) : ManagerPage {
    override fun draw(ui: RetroCanvas, game: ManagerGameView) = with(ui) {
        banner(game, hub)
        val day = Box(589, 17, 39, 19)
        checker(day, 0xFFF3A255.toInt(), BLACK)
        text(hub.fixture.matchday.toString(), day, 17, YELLOW, Align.CENTER, face = Face.MATCHDAY)
        financeHeading("DECISIONI ECONOMICHE")
        financeIdentity(game, hub, 110, 119)
        val finance = checkNotNull(hub.finance)
        val career = game.opening.career
        val isHome = hub.fixture.homeId == hub.manager.clubId
        statementField(Box(345, 93, 258, 25), 123, "DISPONIBILITA'", finance.cash)
        statementField(Box(345, 127, 258, 44), 123, "CREDITO ATTUALE", finance.credit, RED)
        val weeks = finance.repaymentWeeks
        val repayment = Box(348, 150, 103, 18)
        fill(repayment, PAPER)
        text("DA RESTITUIRE", repayment, 13, BLACK, Align.CENTER, bold = true)
        val term = Box(480, 150, 92, 18)
        fill(term, FIELD_GREEN)
        text("$weeks SETTIMANE", term, 13, align = Align.CENTER, bold = true)
        val maxWeeks = 35 - hub.fixture.matchday
        arrowControl(Box(452, 150, 27, 18), Direction.UP, weeks < maxWeeks) {
            game.show(FinancePage(career.changeRepaymentTerm(hub, weeks + 1), borrowDraft, repayDraft))
        }
        arrowControl(Box(573, 150, 27, 18), Direction.DOWN, weeks > 1) {
            game.show(FinancePage(career.changeRepaymentTerm(hub, weeks - 1), borrowDraft, repayDraft))
        }
        val prices = hub.financeDecisions.venue ?: finance.venue
        listOf(
            Triple(listOf("PREZZO DEI", "BIGLIETTI"), PriceControl.TICKETS, prices.ticketPrice),
            Triple(listOf("PREZZO PER", "CARTELLO", "PUBBLICITARIO"), PriceControl.ADVERTISING, prices.advertisingPrice),
        ).forEachIndexed { index, (labels, field, value) ->
            val tickets = index == 0
            bevel(Box(if (tickets) 16 else 331, 199, 290, 43), BLACK)
            val art = Box(if (tickets) 17 else 526, 200, if (tickets) 67 else 94, 41)
            if (tickets) ticketArt(art) else advertisingArt(art)
            val caption = Box(if (tickets) 85 else 437, 200, if (tickets) 115 else 88, 41)
            decisionCaption(caption, labels)
            val x = if (tickets) 201 else 332
            decisionStepper(x, 200, if (isHome) lire(value) else "", if (isHome) DARK_GREEN else ACCOUNT_BLUE,
                WHITE, isHome, isHome) { direction ->
                game.show(FinancePage(career.adjustVenuePrice(hub, field, direction), borrowDraft, repayDraft))
            }
            if (!isHome) shade(Box(if (tickets) 85 else 332, 200, if (tickets) 220 else 193, 41), BLACK)
        }
        val creditStep = 100_000_000L
        val borrowLimit = (finance.operatingBase / 2 - finance.credit).coerceAtLeast(0.0).toLong() / creditStep * creditStep
        val repayLimit = finance.credit.toLong() / creditStep * creditStep
        val borrow = borrowDraft.coerceAtMost(borrowLimit)
        val repay = repayDraft.coerceAtMost(repayLimit)
        creditControl(true, borrow, borrowLimit, adjust = { direction ->
            game.show(FinancePage(hub, borrow + direction.step(creditStep), repay))
        }, accept = { game.show(FinancePage(career.borrowCredit(hub, borrow), repayDraft = repay)) })
        creditControl(false, repay, repayLimit, adjust = { direction ->
            game.show(FinancePage(hub, borrow, repay + direction.step(creditStep)))
        }, accept = { game.show(FinancePage(career.repayCredit(hub, repay), borrow)) })
        bevel(Box(64, 343, 499, 43), BLACK)
        bitmap(game.illustration("bonus-portrait"), Box(298, 344, 31, 41))
        listOf(ResultBonus.WIN to hub.financeDecisions.winBonus, ResultBonus.DRAW to hub.financeDecisions.drawBonus)
            .forEachIndexed { index, (kind, value) ->
                val caption = Box(if (index == 0) 170 else 330, 344, 127, 41)
                decisionCaption(caption, listOf("PREMI SQUADRA", "IN CASO", if (index == 0) "DI VITTORIA" else "DI PAREGGIO"))
                decisionStepper(if (index == 0) 65 else 458, 344, millions(value), WHITE, BLUE,
                    value > 0, value < finance.operatingBase / 30) { direction ->
                    game.show(FinancePage(career.adjustMatchBonus(hub, kind, direction), borrow, repay))
                }
            }
        bevel(Box(182, 411, 267, 58), BLACK)
        val ranks = hub.standings().rows.associate { it.standing.clubId to it.standing.rank }
        listOf(hub.fixture.homeId, hub.fixture.awayId).forEachIndexed { index, club ->
            val x = 183 + index * 133
            val manager = hub.participants.firstOrNull { it.manager.clubId == club }?.manager?.name ?: game.club(club).coach
            val lines = listOf(if (index == 0) "IN CASA" else "OSPITE", game.club(club).name,
                manager, ranks[club]?.let { "POSIZIONE: $it" }.orEmpty())
            val colors = listOf(FINANCE_INDIGO to WHITE, DARK_GREEN to YELLOW, BLACK to WHITE, WHITE to SHADOW)
            lines.zip(colors).forEachIndexed { row, (caption, palette) ->
                val box = Box(x, 412 + 14 * row, 132, 13)
                fill(box, palette.first)
                text(caption, box.inset(1), 12, palette.second, Align.CENTER, bold = true, ellipsize = true)
            }
        }
        leagueWordmark(55, 440)
        returnButton(Box(542, 430, 73, 25)) { back(game) }
    }

    private fun RetroCanvas.creditControl(
        borrow: Boolean, value: Long, limit: Long, adjust: (Adjustment) -> Unit, accept: () -> Unit,
    ) {
        val x = if (borrow) 201 else 332
        bevel(Box(if (borrow) 16 else 331, 265, 290, 43), BLACK)
        val art = Box(if (borrow) 17 else 553, 266, 67, 41)
        cashArt(art, borrow)
        decisionCaption(Box(if (borrow) 85 else 437, 266, 115, 41),
            listOf(if (borrow) "AUMENTARE IL" else "RIDURRE IL", "CREDITO DI"))
        decisionStepper(x, 266, millions(value), WHITE, RED, value > 0, value < limit, adjust)
        button(Box(x, 308, 104, 17), "OK", value > 0, click = accept)
    }

    override fun back(game: ManagerGameView) = game.hub(hub)
}

private fun RetroCanvas.decisionCaption(box: Box, labels: List<String>) {
    fill(box, FINANCE_INDIGO)
    val first = box.y + (box.h - 12 * labels.size) / 2
    labels.forEachIndexed { index, text ->
        text(text, Box(box.x + 1, first + 12 * index, box.w - 2, 12), 12, align = Align.CENTER, bold = true)
    }
}

private fun RetroCanvas.decisionStepper(
    x: Int, y: Int, value: String, base: Int, tint: Int, minus: Boolean, plus: Boolean,
    change: (Adjustment) -> Unit,
) {
    val box = Box(x, y, 104, 24)
    fill(box, base)
    text(value, box, 16, tint, Align.CENTER, face = Face.SCORE)
    arrowControl(Box(x, y + 25, 51, 16), Direction.UP, plus) { change(Adjustment.INCREASE) }
    arrowControl(Box(x + 53, y + 25, 51, 16), Direction.DOWN, minus) { change(Adjustment.DECREASE) }
}

private fun RetroCanvas.ticketArt(box: Box) {
    fill(box, PALE)
    repeat(3) { index ->
        val x = box.x + 6 + 7 * index
        val y = box.y + 4 + 7 * index
        frame(Box(x, y, 46, 18), if (index == 2) 0xFFFFCD72.toInt() else 0xFFE2B0A0.toInt(), SHADOW)
        text("BIGLIETTO", Box(x + 3, y + 1, 37, 15), 10, BLACK, Align.CENTER, bold = true)
        fill(Box(x + 41, y + 2, 1, 14), SHADOW)
    }
}

private fun RetroCanvas.advertisingArt(box: Box) {
    fill(box, DARK_GREEN)
    polygon(WORKSPACE, box.x to (box.y + 28), box.right to (box.y + 20), box.right to box.bottom,
        box.x to box.bottom)
    frame(Box(box.x + 9, box.y + 9, box.w - 15, 19), WHITE, SHADOW)
    text("PUBBLICITA'", Box(box.x + 11, box.y + 10, box.w - 19, 17), 12, RED, Align.CENTER, bold = true)
}

private fun RetroCanvas.cashArt(box: Box, borrow: Boolean) {
    fill(box, PALE)
    listOf(4 to 19, 22 to 8, 31 to 24).forEachIndexed { index, (dx, dy) ->
        val x = box.x + dx
        val y = box.y + dy
        repeat(4) { frame(Box(x, y + 3 - it, 29, 10), if (borrow) PAPER else 0xFFCDC19B.toInt(), SHADOW) }
        fill(Box(x + 11, y + 1, 6, 11), if (index == 0) 0xFFA37D57.toInt() else WHITE)
    }
}

internal fun Adjustment.step(value: Long) = if (this == Adjustment.INCREASE) value else -value
internal fun millions(value: Number) = "${formatNumber(value.toLong() / 1_000_000L)} ml."
