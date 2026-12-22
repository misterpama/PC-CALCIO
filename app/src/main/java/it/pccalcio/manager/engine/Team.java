package it.pccalcio.manager.engine;

import java.util.ArrayList;
import java.util.List;

public final class Team {
    public final int id;
    public String name;
    public String stadiumName;
    public String abbreviation;
    public int rank;
    public int previousRank;
    public int stadiumCapacity;
    public double cash;
    public double previousCash;
    public double clubValue;
    public double credit;
    public double previousCredit;
    public double winBonus;
    public double drawBonus;
    public double transferIncome;
    public double transferExpense;
    public double ticketPrice;
    public double seasonTicketPrice;
    public int repaymentWeeks;
    public int roundBonusRound;
    public boolean managed;
    public int[] trainingFocus;
    public int[] tactic;
    public final List<Player> players = new ArrayList<>();

    public Team(int id, String name) {
        this.id = id;
        this.name = name;
        this.trainingFocus = new int[] {25, 25, 25};
        this.tactic = new int[88];
    }

    public int availableLineupRating() {
        int rating = 0;
        for (Player player : players) {
            if (player.position > 0 && player.position < 12 && player.availability == 0) {
                rating += player.averageRating();
            }
        }
        return rating;
    }

    public Team copy() {
        Team copy = new Team(id, name);
        copy.stadiumName = stadiumName;
        copy.abbreviation = abbreviation;
        copy.rank = rank;
        copy.previousRank = previousRank;
        copy.stadiumCapacity = stadiumCapacity;
        copy.cash = cash;
        copy.previousCash = previousCash;
        copy.clubValue = clubValue;
        copy.credit = credit;
        copy.previousCredit = previousCredit;
        copy.winBonus = winBonus;
        copy.drawBonus = drawBonus;
        copy.transferIncome = transferIncome;
        copy.transferExpense = transferExpense;
        copy.ticketPrice = ticketPrice;
        copy.seasonTicketPrice = seasonTicketPrice;
        copy.repaymentWeeks = repaymentWeeks;
        copy.roundBonusRound = roundBonusRound;
        copy.managed = managed;
        copy.trainingFocus = trainingFocus.clone();
        copy.tactic = tactic.clone();
        for (Player player : players) {
            copy.players.add(player.copy());
        }
        return copy;
    }
}
