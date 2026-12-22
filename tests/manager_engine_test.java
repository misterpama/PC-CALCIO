import it.pccalcio.manager.engine.CareerState;
import it.pccalcio.manager.engine.DisciplineEvent;
import it.pccalcio.manager.engine.Fixture;
import it.pccalcio.manager.engine.GoalEvent;
import it.pccalcio.manager.engine.ManagerEngine;
import it.pccalcio.manager.engine.MatchResult;
import it.pccalcio.manager.engine.Player;
import it.pccalcio.manager.engine.StandingsRow;
import it.pccalcio.manager.engine.Team;
import it.pccalcio.manager.engine.SeasonEngine;
import it.pccalcio.manager.engine.SeasonStatus;
import java.util.Arrays;

public final class manager_engine_test {
    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static Player starter(int id, int position, int average) {
        return new Player(
                id,
                "P" + id,
                "P" + id,
                0,
                0,
                0,
                position,
                position,
                0,
                0,
                0,
                0,
                1_000_000d,
                new int[] {average, average, average, average}
        );
    }

    private static Team milan() {
        Team team = new Team(0, "Milan");
        team.managed = true;
        team.stadiumCapacity = 85_847;
        team.cash = 23_197_000_000d;
        team.previousCash = team.cash;
        team.clubValue = 23_197_000_000d;
        team.ticketPrice = 25_000d;
        team.seasonTicketPrice = 1_000_000d;
        team.roundBonusRound = 0;
        int[][] starters = {
                {0, 1, 81}, {3, 2, 80}, {7, 3, 87}, {10, 4, 82},
                {4, 5, 78}, {5, 6, 81}, {12, 7, 80}, {13, 8, 86},
                {19, 9, 75}, {15, 10, 82}, {20, 11, 78},
        };
        for (int[] values : starters) {
            addById(team, values[0], values[1], values[2]);
        }
        padPlayers(team, 23);
        return team;
    }

    private static Team genoa() {
        Team team = new Team(10, "Genoa");
        int[][] starters = {
                {0, 1, 80}, {6, 2, 74}, {3, 3, 77}, {5, 4, 75},
                {7, 5, 74}, {14, 6, 78}, {12, 7, 78}, {9, 8, 77},
                {17, 9, 78}, {18, 10, 81}, {13, 11, 76},
        };
        for (int[] values : starters) {
            addById(team, values[0], values[1], values[2]);
        }
        padPlayers(team, 19);
        return team;
    }

    private static void addById(Team team, int id, int position, int average) {
        padPlayers(team, id);
        team.players.set(id, starter(id, position, average));
    }

    private static void padPlayers(Team team, int lastId) {
        while (team.players.size() <= lastId) {
            int id = team.players.size();
            team.players.add(starter(id, 99, 0));
        }
    }

    public static void main(String[] args) {
        CareerState state = new CareerState();
        state.teams.add(milan());
        for (int index = 1; index < 10; index++) {
            state.teams.add(new Team(index, "T" + index));
        }
        state.teams.add(genoa());
        for (int index = 11; index < 18; index++) {
            state.teams.add(new Team(index, "T" + index));
        }
        state.fixtures.add(new Fixture(0, 1, 1, 0, 10));
        state.fixtures.add(new Fixture(1, 1, 2, 0, 10));
        state.fixtures.add(new Fixture(2, 1, 3, 0, 10));
        state.fixtures.add(new Fixture(3, 1, 4, 0, 10));

        MatchResult result = ManagerEngine.simulate(state, 3, 1234L);
        check(result.scoreA == 5 && result.scoreB == 2, "Original score differential");
        check(result.finalSeed == 3769362099L, "Original final RNG seed differential");
        check(result.goals.size() == 7, "Original goal-event count");
        check(result.goals.get(0).playerId == 19, "Original first scorer");
        check(result.goals.get(0).minute == 37, "Original first goal minute");
        check(result.discipline.size() == 2, "Original discipline-event count");
        DisciplineEvent card = result.discipline.get(0);
        check(card.teamId == 10 && card.playerId == 5 && card.minute == 17,
                "Original discipline event");
        state.teams.get(0).players.get(3).role = 1;
        try {
            ManagerEngine.swapLineupPlayers(state, 0, 0, 3);
            throw new AssertionError("Goalkeeper validation must reject swap");
        } catch (IllegalStateException expected) {
            check(state.teams.get(0).players.get(0).position == 1,
                    "Rejected formation swap must roll back goalkeeper");
            check(state.teams.get(0).players.get(3).position == 2,
                    "Rejected formation swap must roll back outfield player");
        }

        ManagerEngine.apply(state, result);
        check(state.fixtures.get(3).played(), "Result must persist to fixture");
        check(state.randomSeed == result.finalSeed, "Career RNG must advance");
        check(state.roundIndex == 0, "Round must not advance with partial fixtures");
        check(
                Math.abs(state.teams.get(0).cash - 24_930_340_858.852337d) < 0.01d,
                "Original Milan match finance differential"
        );
        StandingsRow tableLeader = ManagerEngine.standings(state, 1).get(0);
        check(tableLeader.teamId == 0 && tableLeader.points == 3,
                "Standings must apply 3 points for a win");

        state.managedTeamId = 1;
        Team seller = state.teams.get(1);
        seller.managed = true;
        seller.cash = 1_000_000d;
        for (int index = 0; index < 12; index++) {
            seller.players.add(starter(index, index == 0 ? 1 : 99, 70));
        }
        Player sold = seller.players.get(0);
        double buyerCash = state.teams.get(0).cash;
        state.teams.get(0).cash = 10_000_000d;
        ManagerEngine.transferPlayer(state, 1, 0, 0, 2_000_000d);
        check(seller.cash == 3_000_000d, "Seller cash must receive transfer price");
        check(state.teams.get(0).players.get(
                        state.teams.get(0).players.size() - 1
                ).fullName.equals(sold.fullName), "Buyer must receive player");
        state.managedTeamId = 0;

        ManagerEngine.adjustTrainingFocus(state, 0, 0, 1);
        check(state.teams.get(0).trainingFocus[0] == 26,
                "Training focus mutation");
        int[] tactic = new int[88];
        tactic[0] = 3;
        ManagerEngine.applyTactic(state, 0, tactic);
        check(state.teams.get(0).tactic[0] == 3, "Tactic mutation");
        ManagerEngine.updateTicketPrices(state, 45_000d, 4_000_000d);
        check(state.teams.get(0).ticketPrice == 45_000d, "Ticket price mutation");

        CareerState tiedSeason = tiedSeason();
        check(SeasonEngine.status(tiedSeason).phase == SeasonStatus.Phase.PLAYOFF_REQUIRED,
                "Top-two regular season tie must create playoff");
        SeasonEngine.preparePlayoff(tiedSeason);
        Fixture playoff = tiedSeason.fixtures.get(306);
        playoff.scoreA = 0;
        playoff.scoreB = 0;
        SeasonStatus playoffStatus = SeasonEngine.status(tiedSeason);
        check(playoffStatus.phase == SeasonStatus.Phase.COMPLETE,
                "Drawn playoff must resolve");
        check(playoffStatus.resolution.equals("first_team_wins_penalties_5_4"),
                "Original playoff penalty resolution");
        SeasonEngine.startNextSeason(tiedSeason);
        check(tiedSeason.roundIndex == 0, "Next season must reset round index");
    }

    private static CareerState tiedSeason() {
        CareerState state = new CareerState();
        for (int teamId = 0; teamId < 18; teamId++) {
            state.teams.add(new Team(teamId, "T" + teamId));
        }
        int[] rotation = new int[18];
        for (int index = 0; index < rotation.length; index++) {
            rotation[index] = index;
        }
        int fixtureIndex = 0;
        for (int round = 0; round < 17; round++) {
            for (int match = 0; match < 9; match++) {
                int teamA = rotation[match];
                int teamB = rotation[rotation.length - match - 1];
                Fixture fixture = new Fixture(fixtureIndex, round + 1, match + 1, teamA, teamB);
                fixture.scoreA = (teamA == 0 || teamB == 0 || teamA == 1 || teamB == 1) ? 1 : 0;
                fixture.scoreB = fixture.scoreA;
                if (teamA == 0 || teamB == 0) {
                    fixture.scoreA = teamA == 0 ? 1 : 0;
                    fixture.scoreB = teamB == 0 ? 1 : 0;
                }
                if (teamA == 1 || teamB == 1) {
                    fixture.scoreA = teamA == 1 ? 1 : 0;
                    fixture.scoreB = teamB == 1 ? 1 : 0;
                }
                if ((teamA == 0 && teamB == 1) || (teamA == 1 && teamB == 0)) {
                    fixture.scoreA = 0;
                    fixture.scoreB = 0;
                }
                state.fixtures.add(fixture);
                fixtureIndex++;
            }
            int[] next = rotation.clone();
            next[0] = rotation[0];
            next[1] = rotation[rotation.length - 1];
            System.arraycopy(rotation, 1, next, 2, rotation.length - 2);
            rotation = next;
        }
        int firstLegFixtures = state.fixtures.size();
        for (int index = 0; index < firstLegFixtures; index++) {
            Fixture first = state.fixtures.get(index);
            Fixture second = new Fixture(
                    fixtureIndex,
                    18 + index / 9,
                    index % 9 + 1,
                    first.teamB,
                    first.teamA
            );
            second.scoreA = first.scoreB;
            second.scoreB = first.scoreA;
            state.fixtures.add(second);
            fixtureIndex++;
        }
        for (int index = 306; index < 315; index++) {
            state.fixtures.add(new Fixture(index, 35, index - 305, 0, 1));
        }
        state.roundIndex = 34;
        return state;
    }
}
