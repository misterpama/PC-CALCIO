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
    val televisionAwards: Int = 0,
    val lastTelevisedMatchday: Int? = null,
) {
    init {
        require(operatingBase.isFinite() && operatingBase >= 0 && cash.isFinite() && priorCash.isFinite())
        require(listOf(credit, winBonus, drawBonus).all { it.isFinite() && it >= 0 })
        require(repaymentWeeks >= 1 && purchased >= 0 && sold >= 0)
        require(openingRankIndex == null || openingRankIndex >= 0)
        require(televisionAwards in 0..33)
        require(lastTelevisedMatchday == null && televisionAwards == 0 ||
            lastTelevisedMatchday in 2..34 && televisionAwards > 0)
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
        return copy(venue = prices, winBonus = decisions.winBonus, drawBonus = decisions.drawBonus)
    }

    fun settle(
        clubId: Int,
        fixture: LeagueFixture,
        score: Score,
        gate: MatchGate,
    ): WeeklyCash {
        require(fixture.involves(clubId))
        val isHome = fixture.homeId == clubId
        val scored = if (isHome) score.home else score.away
        val conceded = if (isHome) score.away else score.home
        val bonus = when {
            scored > conceded -> winBonus
            scored == conceded -> drawBonus
            else -> 0.0
        }
        val ticketRevenue = if (isHome) gate.ticketRevenue else 0L
        val advertisingRevenue = if (isHome) gate.advertisingRevenue else 0L
        // The DOS settlement compares the zero-initialized marker even in round zero.
        val televisionRevenue = if ((lastTelevisedMatchday ?: 1) == fixture.matchday) TelevisionRights.REVENUE else 0L
        val operatingExpense = sqrt(sqrt(operatingBase / 1000.0)) * 217.0 * venue.capacity
        val interest = credit * 12.0 / 5200.0
        val installment = credit / repaymentWeeks
        val next = copy(
            cash = cash + ticketRevenue + advertisingRevenue + televisionRevenue - operatingExpense - bonus - interest - installment,
            priorCash = cash,
            credit = credit - installment,
            repaymentWeeks = (repaymentWeeks - 1).coerceAtLeast(1),
            purchased = 0,
            sold = 0,
        )
        return WeeklyCash(this, next, ticketRevenue, advertisingRevenue, operatingExpense, bonus, interest, installment,
            televisionRevenue, televisionRevenue != 0L)
    }

    private fun requireCreditStep(amount: Long) {
        require(amount > 0 && amount % 100_000_000L == 0L) { "Credit changes in 100 million lire steps" }
    }
}

enum class PriceControl(internal val step: Int, internal val limits: IntRange) {
    TICKETS(5_000, 15_000..45_000),
    ADVERTISING(500_000, 1_000_000..4_000_000),
}

enum class ResultBonus { WIN, DRAW }

enum class Adjustment(internal val delta: Int) { DECREASE(-1), INCREASE(1) }

data class MatchFinanceDecisions(
    val venue: VenuePrices? = null,
    val winBonus: Double = 0.0,
    val drawBonus: Double = 0.0,
) {
    init {
        if (venue != null) {
            require(venue.ticketPrice in 15_000..45_000 && venue.ticketPrice % 5_000 == 0)
            require(venue.advertisingPrice in 1_000_000..4_000_000 && venue.advertisingPrice % 500_000 == 0)
        }
        require(listOf(winBonus, drawBonus).all { it.isFinite() && it >= 0 })
    }

    internal fun adjustPrice(control: PriceControl, direction: Adjustment, currentVenue: VenuePrices): MatchFinanceDecisions {
        val prices = venue ?: currentVenue
        fun adjust(value: Int) = (value + control.step * direction.delta).coerceIn(control.limits)
        return copy(venue = when (control) {
            PriceControl.TICKETS -> prices.copy(ticketPrice = adjust(prices.ticketPrice))
            PriceControl.ADVERTISING -> prices.copy(advertisingPrice = adjust(prices.advertisingPrice))
        })
    }

    internal fun adjustBonus(bonus: ResultBonus, direction: Adjustment, operatingBase: Double): MatchFinanceDecisions {
        val current = when (bonus) {
            ResultBonus.WIN -> winBonus
            ResultBonus.DRAW -> drawBonus
        }
        val step = operatingBase / 1_000.0 + 200_000_000.0 / 17
        val updated = when (direction) {
            Adjustment.DECREASE -> (current - step).coerceAtLeast(0.0)
            // The original checks the threshold before adding a full step.
            Adjustment.INCREASE -> if (current < operatingBase / 30.0) current + step else current
        }
        return when (bonus) {
            ResultBonus.WIN -> copy(winBonus = updated)
            ResultBonus.DRAW -> copy(drawBonus = updated)
        }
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
    val televisionRevenue: Long = 0,
    internal val reconcileTelevisionOnArrival: Boolean = false,
    internal val previousSeason: Boolean = false,
) {
    // The next hub rebuilds the previous week's balance without its broadcast credit.
    internal fun reconcile(account: ClubFinance): WeeklyCash =
        copy(current = account.copy(cash = account.cash - televisionRevenue), reconcileTelevisionOnArrival = false)

    internal fun openSeason(account: ClubFinance): ClubFinance =
        account.copy(cash = (account.priorCash + account.sold) - (account.purchased + interest + installment))
}

internal object TelevisionRights {
    const val REVENUE = 850_000_000L

    fun applies(account: ClubFinance, matchday: Int, random: GameRandom, rankIndex: () -> Int): Boolean {
        if (matchday == 1 || account.televisionAwards >= 5) return false
        val previous = account.lastTelevisedMatchday
        if (previous != null) return matchday > previous + 3 && random.bounded(rankIndex() + 6) == 0
        val early = random.bounded(6) == 0
        val later = matchday >= 6 && random.bounded(3) == 0
        return early || later || matchday >= 10
    }

    fun record(account: ClubFinance, matchday: Int): ClubFinance =
        account.copy(televisionAwards = account.televisionAwards + 1, lastTelevisedMatchday = matchday)
}
