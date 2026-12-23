package it.pccalcio.domain

import kotlin.math.sqrt

data class ClubFinance(
    val operatingBase: Double,
    val cash: Double,
    val credit: Double,
    val repaymentWeeks: Int,
    val venue: VenuePrices,
    val winBonus: Double = 0.0,
    val drawBonus: Double = 0.0,
    val purchased: Long = 0,
    val sold: Long = 0,
    val openingRankIndex: Int? = null,
    val priorCash: Double = cash,
) {
    init {
        require(operatingBase.isFinite() && operatingBase >= 0 && cash.isFinite() && priorCash.isFinite())
        require(listOf(credit, winBonus, drawBonus).all { it.isFinite() && it >= 0 })
        require(repaymentWeeks >= 1 && purchased >= 0 && sold >= 0)
        require(openingRankIndex == null || openingRankIndex >= 0)
    }

    fun borrow(amount: Long): ClubFinance {
        requireCreditStep(amount)
        require(amount <= (operatingBase / 2 - credit).coerceAtLeast(0.0)) { "Borrowing exceeds the club limit" }
        return copy(cash = cash + amount, credit = credit + amount)
    }

    fun repay(amount: Long): ClubFinance {
        requireCreditStep(amount)
        require(amount <= credit) { "Repayment exceeds outstanding credit" }
        return copy(cash = cash - amount, credit = credit - amount)
    }

    fun changeTerm(matchday: Int, weeks: Int): ClubFinance {
        require(matchday in 1..34 && weeks in 1..(35 - matchday))
        return copy(repaymentWeeks = weeks)
    }

    internal fun applyDecisions(decisions: MatchFinanceDecisions, isHome: Boolean): ClubFinance {
        require(isHome || decisions.venue == null) { "Venue prices may only be set by the home club" }
        val prices = decisions.venue ?: venue
        require(prices.capacity == venue.capacity)
        return copy(venue = prices, winBonus = decisions.winBonus ?: winBonus, drawBonus = decisions.drawBonus ?: drawBonus)
    }

    fun settle(
        clubId: Int,
        fixture: LeagueFixture,
        score: Score,
        gate: MatchGate,
        decisions: MatchFinanceDecisions = MatchFinanceDecisions(),
    ): WeeklyCash {
        require(fixture.involves(clubId))
        val isHome = fixture.homeId == clubId
        val terms = applyDecisions(decisions, isHome)
        val scored = if (isHome) score.home else score.away
        val conceded = if (isHome) score.away else score.home
        val bonus = when {
            scored > conceded -> terms.winBonus
            scored == conceded -> terms.drawBonus
            else -> 0.0
        }
        val ticketRevenue = if (isHome) gate.ticketRevenue else 0L
        val advertisingRevenue = if (isHome) gate.advertisingRevenue else 0L
        val operatingExpense = sqrt(sqrt(operatingBase / 1000.0)) * 217.0 * venue.capacity
        val interest = credit * 12.0 / 5200.0
        val installment = credit / repaymentWeeks
        val next = terms.copy(
            cash = cash + ticketRevenue + advertisingRevenue - operatingExpense - bonus - interest - installment,
            priorCash = cash,
            credit = credit - installment,
            repaymentWeeks = (repaymentWeeks - 1).coerceAtLeast(1),
            purchased = 0,
            sold = 0,
        )
        return WeeklyCash(this, next, ticketRevenue, advertisingRevenue, operatingExpense, bonus, interest, installment)
    }

    private fun requireCreditStep(amount: Long) {
        require(amount > 0 && amount % 100_000_000L == 0L) { "Credit changes in 100 million lire steps" }
    }
}

data class MatchFinanceDecisions(val venue: VenuePrices? = null, val winBonus: Double? = null, val drawBonus: Double? = null) {
    init {
        if (venue != null) {
            require(venue.ticketPrice in 15_000..45_000 && venue.ticketPrice % 5_000 == 0)
            require(venue.advertisingPrice in 1_000_000..4_000_000 && venue.advertisingPrice % 500_000 == 0)
        }
        require(listOfNotNull(winBonus, drawBonus).all { it.isFinite() && it >= 0 })
    }
}

data class WeeklyCash(
    val previous: ClubFinance,
    val current: ClubFinance,
    val ticketRevenue: Long,
    val advertisingRevenue: Long,
    val operatingExpense: Double,
    val resultBonus: Double,
    val interest: Double,
    val installment: Double,
)
