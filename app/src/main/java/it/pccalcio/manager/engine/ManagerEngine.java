package it.pccalcio.manager.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ManagerEngine {
    private ManagerEngine() {
    }

    public static MatchResult simulate(CareerState state, int fixtureIndex, long seed) {
        Fixture fixture = requireFixture(state, fixtureIndex);
        if (fixture.played()) {
            throw new IllegalStateException("Fixture already played");
        }

        Team teamA = state.teams.get(fixture.teamA);
        Team teamB = state.teams.get(fixture.teamB);
        PcRandom random = new PcRandom(seed);

        int scoreA = random.bounded(3) >> 1;
        scoreA += random.bounded(22) / 8;
        int scoreB = random.bounded(3) >> 1;
        scoreB += random.bounded(18) / 8;

        if (fixture.teamB > fixture.teamA) {
            scoreA += random.bounded(50) > 45 ? 1 : 0;
        } else if (fixture.teamA > fixture.teamB) {
            scoreB += random.bounded(50) > 45 ? 1 : 0;
        }
        if (fixture.teamA + 5 < fixture.teamB) {
            scoreA += random.bounded(50) > 40 ? 1 : 0;
        } else if (fixture.teamB + 5 < fixture.teamA) {
            scoreB += random.bounded(50) > 40 ? 1 : 0;
        }
        if (fixture.teamA + 10 < fixture.teamB) {
            scoreA += random.bounded(50) > 35 ? 1 : 0;
        } else if (fixture.teamB + 10 < fixture.teamA) {
            scoreB += random.bounded(50) > 35 ? 1 : 0;
        }
        if (fixture.teamA + 15 < fixture.teamB) {
            scoreA += random.bounded(50) > 30 ? 1 : 0;
        } else if (fixture.teamB + 15 < fixture.teamA) {
            scoreB += random.bounded(50) > 30 ? 1 : 0;
        }

        int ratingA = teamA.availableLineupRating();
        int ratingB = teamB.availableLineupRating();
        if (ratingA > ratingB) {
            scoreA += random.bounded(50) > 45 ? 1 : 0;
            int gap = ratingA - ratingB;
            if (gap > 10) {
                scoreA += random.bounded(50) > 40 ? 1 : 0;
            }
            if (gap > 20) {
                scoreA += random.bounded(50) > 30 ? 1 : 0;
            }
            if (gap > 30) {
                scoreA++;
            }
        }

        MatchResult result = new MatchResult(
                fixtureIndex,
                fixture.teamA,
                fixture.teamB,
                scoreA,
                scoreB,
                seed & 0xFFFF_FFFFL,
                0L
        );
        addGoals(result.goals, teamA, 0, scoreA, random);
        addGoals(result.goals, teamB, 1, scoreB, random);
        addDiscipline(result.discipline, teamA, random);
        addDiscipline(result.discipline, teamB, random);
        addInjuries(result.injuries, teamA, state.roundIndex, random);
        addInjuries(result.injuries, teamB, state.roundIndex, random);
        MatchResult completed = new MatchResult(
                result.fixtureIndex,
                result.teamA,
                result.teamB,
                result.scoreA,
                result.scoreB,
                result.initialSeed,
                random.seed()
        );
        completed.goals.addAll(result.goals);
        completed.discipline.addAll(result.discipline);
        completed.injuries.addAll(result.injuries);
        return completed;
    }

    public static void swapLineupPlayers(
            CareerState state, int teamId, int playerAId, int playerBId
    ) {
        Team team = state.teams.get(teamId);
        Player playerA = team.players.get(playerAId);
        Player playerB = team.players.get(playerBId);
        if (playerA.availability != 0 || playerB.availability != 0) {
            throw new IllegalStateException("Unavailable players cannot be swapped");
        }
        int positionA = playerA.position;
        int positionB = playerB.position;
        playerA.position = positionB;
        playerB.position = positionA;
        try {
            validateFormation(team);
        } catch (IllegalStateException exception) {
            playerA.position = positionA;
            playerB.position = positionB;
            throw exception;
        }
    }

    public static void applyTactic(CareerState state, int teamId, int[] tactic) {
        if (tactic.length != 88) {
            throw new IllegalArgumentException("A tactic contains exactly 88 words");
        }
        for (int value : tactic) {
            if (value < 0 || value > 15) {
                throw new IllegalArgumentException("Tactic values must be in 0..15");
            }
        }
        state.teams.get(teamId).tactic = tactic.clone();
    }

    public static void adjustTrainingFocus(
            CareerState state, int teamId, int area, int direction
    ) {
        Team team = state.teams.get(teamId);
        if (area < 0 || area > 2 || (direction != -1 && direction != 1)) {
            throw new IllegalArgumentException("Invalid training adjustment");
        }
        int total = team.trainingFocus[0] + team.trainingFocus[1] + team.trainingFocus[2];
        int next = team.trainingFocus[area] + direction;
        if (next < 12 || next > 43) {
            throw new IllegalStateException("Training focus must stay in 12..43");
        }
        if (direction > 0 && total >= 240) {
            throw new IllegalStateException("Training total is capped at 240");
        }
        if (direction < 0 && total <= 10) {
            throw new IllegalStateException("Training total cannot go below 10");
        }
        team.trainingFocus[area] = next;
    }

    public static void transferPlayer(
            CareerState state,
            int sellerTeamId,
            int playerId,
            int buyerTeamId,
            double price
    ) {
        if (sellerTeamId == buyerTeamId || price <= 0d) {
            throw new IllegalArgumentException("Invalid transfer");
        }
        Team seller = state.teams.get(sellerTeamId);
        Team buyer = state.teams.get(buyerTeamId);
        if (buyer.players.size() >= 38) {
            throw new IllegalStateException("Buyer roster limit reached");
        }
        if (seller.players.size() <= 11) {
            throw new IllegalStateException("Seller needs its complete starting eleven");
        }
        if (buyer.cash < price) {
            throw new IllegalStateException("Buyer does not have enough cash");
        }
        int removedPosition = seller.players.get(playerId).position;
        Player player = seller.players.remove(playerId);
        if (buyer.managed) {
            buyer.cash -= price;
            buyer.transferExpense += price;
        }
        if (seller.managed) {
            seller.cash += price;
            seller.transferIncome += price;
        }
        player.ownerTeamId = buyerTeamId;
        player.position = buyer.players.size() + 1;
        buyer.players.add(player);
        for (int index = 0; index < seller.players.size(); index++) {
            seller.players.get(index).id = index;
        }
        for (int index = 0; index < buyer.players.size(); index++) {
            buyer.players.get(index).id = index;
        }
        for (Player remaining : seller.players) {
            if (remaining.position > removedPosition) {
                remaining.position--;
            }
        }
    }

    public static void updateTicketPrices(
            CareerState state, double ticketPrice, double seasonTicketPrice
    ) {
        if (ticketPrice < 15_000d
                || ticketPrice > 45_000d
                || ticketPrice % 5_000d != 0d) {
            throw new IllegalArgumentException("Ticket price must use 5,000 steps");
        }
        if (seasonTicketPrice < 1_000_000d
                || seasonTicketPrice > 4_000_000d
                || seasonTicketPrice % 500_000d != 0d) {
            throw new IllegalArgumentException("Season price must use 500,000 steps");
        }
        Team team = state.teams.get(state.managedTeamId);
        team.ticketPrice = ticketPrice;
        team.seasonTicketPrice = seasonTicketPrice;
    }

    public static void apply(CareerState state, MatchResult result) {
        Fixture fixture = requireFixture(state, result.fixtureIndex);
        if (fixture.played()) {
            throw new IllegalStateException("Fixture already played");
        }
        if (fixture.teamA != result.teamA || fixture.teamB != result.teamB) {
            throw new IllegalStateException("Result belongs to a different fixture");
        }
        fixture.scoreA = result.scoreA;
        fixture.scoreB = result.scoreB;
        for (DisciplineEvent event : result.discipline) {
            Player player = state.teams.get(event.teamId).players.get(event.playerId);
            if (event.code == 1) {
                player.disciplinePoints = (player.disciplinePoints + 1) & 0xFF;
            } else if (event.code == 2 || event.code == 3) {
                player.availability = event.code == 2 ? 3 : 2;
                player.unavailableFromRound = state.roundIndex;
                player.unavailableDuration = 1;
            } else {
                throw new IllegalStateException("Unknown discipline code " + event.code);
            }
        }
        for (InjuryEvent event : result.injuries) {
            Player player = state.teams.get(event.teamId).players.get(event.playerId);
            player.availability = 1;
            player.unavailableFromRound = event.roundIndex;
            player.unavailableDuration = event.durationRounds;
        }
        applyMatchFinance(state, fixture);
        state.randomSeed = result.finalSeed;
        advanceRound(state);
    }

    public static List<StandingsRow> standings(CareerState state, int completedRounds) {
        int[] points = new int[state.teams.size()];
        int[] played = new int[state.teams.size()];
        int[] wins = new int[state.teams.size()];
        int[] draws = new int[state.teams.size()];
        int[] losses = new int[state.teams.size()];
        int[] goalsFor = new int[state.teams.size()];
        int[] goalsAgainst = new int[state.teams.size()];
        int fixtureLimit = Math.min(completedRounds * 9, state.fixtures.size());
        for (int index = 0; index < fixtureLimit; index++) {
            Fixture fixture = state.fixtures.get(index);
            if (!fixture.played()) {
                continue;
            }
            played[fixture.teamA]++;
            played[fixture.teamB]++;
            goalsFor[fixture.teamA] += fixture.scoreA;
            goalsAgainst[fixture.teamA] += fixture.scoreB;
            goalsFor[fixture.teamB] += fixture.scoreB;
            goalsAgainst[fixture.teamB] += fixture.scoreA;
            if (fixture.scoreA > fixture.scoreB) {
                if (index < 34 * 9) {
                    points[fixture.teamA] += 3;
                }
                wins[fixture.teamA]++;
                losses[fixture.teamB]++;
            } else if (fixture.scoreA < fixture.scoreB) {
                if (index < 34 * 9) {
                    points[fixture.teamB] += 3;
                }
                wins[fixture.teamB]++;
                losses[fixture.teamA]++;
            } else {
                if (index < 34 * 9) {
                    points[fixture.teamA]++;
                    points[fixture.teamB]++;
                }
                draws[fixture.teamA]++;
                draws[fixture.teamB]++;
            }
        }
        List<StandingsRow> rows = new ArrayList<>();
        for (Team team : state.teams.subList(0, 18)) {
            rows.add(new StandingsRow(
                    team.id,
                    team.name,
                    played[team.id],
                    wins[team.id],
                    draws[team.id],
                    losses[team.id],
                    goalsFor[team.id],
                    goalsAgainst[team.id],
                    points[team.id]
            ));
        }
        rows.sort((left, right) -> {
            int comparison = Integer.compare(right.points, left.points);
            if (comparison == 0) {
                comparison = Integer.compare(
                        right.goalsFor - right.goalsAgainst,
                        left.goalsFor - left.goalsAgainst
                );
            }
            if (comparison == 0) {
                comparison = Integer.compare(right.goalsFor, left.goalsFor);
            }
            if (comparison == 0) {
                comparison = left.teamName.compareTo(right.teamName);
            }
            return comparison;
        });
        for (int index = 0; index < rows.size(); index++) {
            rows.get(index).position = index + 1;
        }
        return rows;
    }

    private static void addGoals(
            List<GoalEvent> events, Team team, int side, int goals, PcRandom random
    ) {
        int minute = 25;
        for (int goal = 0; goal < goals; goal++) {
            SelectedPlayer selected = selectPlayer(team, random, 7, 5, null);
            minute += random.bounded(60) / (goals + 2) + 5;
            events.add(new GoalEvent(
                    side,
                    team.id,
                    selected.player.id,
                    selected.player.fullName,
                    minute,
                    selected.position
            ));
        }
    }

    private static void addDiscipline(
            List<DisciplineEvent> events, Team team, PcRandom random
    ) {
        int count = random.bounded(5);
        if (random.bounded(20) == 0) {
            count += 2;
        }
        int minute = 10;
        int specialCount = 0;
        for (int index = 0; index < count; index++) {
            SelectedPlayer selected = selectPlayer(team, random, 11, 1, null);
            minute += random.bounded(9) + 1;
            int code = 1;
            if (specialCount < 3) {
                if (random.bounded(10) == 0) {
                    code = random.bounded(3) == 0 ? 2 : 3;
                    specialCount++;
                }
            }
            events.add(new DisciplineEvent(
                    team.id,
                    selected.player.id,
                    selected.player.fullName,
                    minute,
                    code
            ));
        }
    }

    private static void addInjuries(
            List<InjuryEvent> events, Team team, int roundIndex, PcRandom random
    ) {
        int count = 0;
        for (int denominator : new int[] {7, 14, 21, 21}) {
            if (random.bounded(denominator) == 0) {
                count++;
            }
        }
        Set<Integer> excluded = new HashSet<>();
        for (int index = 0; index < count; index++) {
            SelectedPlayer selected = selectPlayer(team, random, 11, 1, excluded);
            excluded.add(selected.player.id);
            random.bounded(19);
            int duration = random.bounded(6) + 1;
            events.add(new InjuryEvent(
                    team.id,
                    selected.player.id,
                    selected.player.fullName,
                    roundIndex,
                    duration
            ));
        }
    }

    private static SelectedPlayer selectPlayer(
            Team team, PcRandom random, int bound, int firstPosition, Set<Integer> excluded
    ) {
        for (int attempt = 0; attempt < 1000; attempt++) {
            int position = random.bounded(bound) + firstPosition;
            for (Player player : team.players) {
                if (player.position == position
                        && player.availability == 0
                        && (excluded == null || !excluded.contains(player.id))) {
                    return new SelectedPlayer(player, position);
                }
            }
        }
        throw new IllegalStateException("No available result player for " + team.name);
    }

    private static void advanceRound(CareerState state) {
        if (state.roundIndex >= 34) {
            return;
        }
        int first = state.roundIndex * 9;
        for (int index = first; index < first + 9; index++) {
            if (!state.fixtures.get(index).played()) {
                return;
            }
        }
        recoverPlayers(state, state.roundIndex);
        for (Team team : state.teams.subList(0, 18)) {
            team.previousRank = team.rank;
        }
        state.roundIndex++;
        List<StandingsRow> standings = standings(state, state.roundIndex);
        for (StandingsRow row : standings) {
            state.teams.get(row.teamId).rank = row.position;
        }
    }

    private static void recoverPlayers(CareerState state, int roundIndex) {
        for (Team team : state.teams.subList(0, 18)) {
            for (Player player : team.players) {
                if (player.availability != 0
                        && roundIndex - player.unavailableFromRound
                        >= player.unavailableDuration) {
                    player.availability = 0;
                }

                if (player.availability == 0 && player.disciplinePoints >= 5) {
                    player.availability = 4;
                    player.unavailableFromRound = roundIndex;
                    player.unavailableDuration = 1;
                    player.disciplinePoints -= 5;
                }
            }
        }
    }

    private static void validateFormation(Team team) {
        boolean[] occupied = new boolean[12];
        int foreign = 0;
        for (Player player : team.players) {
            if (player.position >= 1 && player.position <= 11) {
                if (occupied[player.position]) {
                    throw new IllegalStateException("Two players occupy the same position");
                }

                occupied[player.position] = true;
                if (player.nationality != 0) {
                    foreign++;
                }
            }
        }
        for (int index = 1; index <= 11; index++) {
            if (!occupied[index]) {
                throw new IllegalStateException("The starting formation is incomplete");
            }
        }
        Player goalkeeper = null;
        for (Player player : team.players) {
            if (player.position == 1) {
                goalkeeper = player;
                break;
            }
        }
        if (goalkeeper == null || goalkeeper.role != 0) {
            throw new IllegalStateException("Position 1 must contain a goalkeeper");
        }
        if (foreign > 3) {
            throw new IllegalStateException("No more than three foreign starters");
        }
    }

    private static void applyMatchFinance(CareerState state, Fixture fixture) {
        for (int teamId : new int[] {fixture.teamA, fixture.teamB}) {
            Team team = state.teams.get(teamId);
            if (!team.managed || team.stadiumCapacity <= 0) {
                continue;
            }
            boolean home = teamId == fixture.teamA;
            int opponentId = home ? fixture.teamB : fixture.teamA;
            double ticketRevenue = 0d;
            double subscriptionRevenue = 0d;
            if (home) {
                double ticketAppeal = 75d + teamId - team.rank - opponentId;
                double ticketPercentage = revenuePercentage(
                        ticketAppeal,
                        team.ticketPrice,
                        new double[][] {
                                {45_000d, -30d},
                                {40_000d, -20d},
                                {35_000d, -10d},
                                {30_000d, 0d},
                                {25_000d, 12d},
                                {20_000d, 29d},
                                {0d, 55d},
                        }
                );
                double subscriptionAppeal = 85d - team.rank - opponentId;
                double subscriptionPercentage = revenuePercentage(
                        subscriptionAppeal,
                        team.seasonTicketPrice,
                        new double[][] {
                                {4_000_000d, -30d},
                                {3_500_000d, -20d},
                                {3_000_000d, -10d},
                                {2_500_000d, 0d},
                                {2_000_000d, 12d},
                                {1_500_000d, 29d},
                                {0d, 55d},
                        }
                );
                ticketRevenue = team.stadiumCapacity
                        * ticketPercentage / 100d * team.ticketPrice;
                subscriptionRevenue = team.seasonTicketPrice
                        * subscriptionPercentage * 30d / 100d;
            }
            int scoreFor = home ? fixture.scoreA : fixture.scoreB;
            int scoreAgainst = home ? fixture.scoreB : fixture.scoreA;
            double resultBonus = 0d;
            if (scoreFor > scoreAgainst) {
                resultBonus = team.winBonus;
            } else if (scoreFor == scoreAgainst) {
                resultBonus = team.drawBonus;
            }
            double operatingExpense = Math.sqrt(
                    Math.sqrt(team.clubValue / 1000d)
            ) * 217d * team.stadiumCapacity;
            double creditInterest = team.credit * 12d / 5200d;
            double roundBonus = team.roundBonusRound == state.roundIndex
                    ? 850_000_000d
                    : 0d;
            double installment = team.repaymentWeeks <= 0
                    ? team.credit
                    : Math.min(team.credit, team.credit / team.repaymentWeeks);
            double cashDelta = ticketRevenue
                    + subscriptionRevenue
                    + roundBonus
                    - operatingExpense
                    - resultBonus
                    - creditInterest
                    - installment;
            team.previousCash = team.cash;
            team.previousCredit = team.credit;
            team.cash += cashDelta;
            team.credit -= installment;
            team.transferIncome = 0d;
            team.transferExpense = 0d;
            if (team.repaymentWeeks > 1) {
                team.repaymentWeeks--;
            }
        }
    }

    private static double revenuePercentage(
            double appeal, double price, double[][] thresholds
    ) {
        double modifier = thresholds[thresholds.length - 1][1];
        for (double[] threshold : thresholds) {
            if (price >= threshold[0]) {
                modifier = threshold[1];
                break;
            }
        }
        double result = appeal + modifier;
        if (appeal > 59d && price >= thresholds[3][0]) {
            result = (appeal - 60d) * 3d + modifier + appeal;
        } else if (appeal > 59d && price <= thresholds[4][0]) {
            result = (appeal - 60d) * 3d + modifier * 2d + appeal;
        }
        return Math.min(100d, Math.max(0d, result));
    }

    private static Fixture requireFixture(CareerState state, int fixtureIndex) {
        if (fixtureIndex < 0 || fixtureIndex >= state.fixtures.size()) {
            throw new IndexOutOfBoundsException("fixtureIndex");
        }
        return state.fixtures.get(fixtureIndex);
    }

    private static final class SelectedPlayer {
        private final Player player;
        private final int position;

        private SelectedPlayer(Player player, int position) {
            this.player = player;
            this.position = position;
        }
    }
}
