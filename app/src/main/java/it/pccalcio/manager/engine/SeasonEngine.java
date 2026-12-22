package it.pccalcio.manager.engine;

import java.util.ArrayList;
import java.util.List;

public final class SeasonEngine {
    private SeasonEngine() {
    }

    public static SeasonStatus status(CareerState state) {
        if (state.roundIndex < 34) {
            return new SeasonStatus(
                    SeasonStatus.Phase.REGULAR_SEASON,
                    null,
                    null,
                    null,
                    null,
                    null
            );
        }
        List<StandingsRow> standings = ManagerEngine.standings(state, 34);
        List<StandingsRow> leaders = new ArrayList<>();
        for (StandingsRow row : standings) {
            if (row.points == standings.get(0).points) {
                leaders.add(row);
            }
        }
        if (leaders.size() == 1) {
            return new SeasonStatus(
                    SeasonStatus.Phase.COMPLETE,
                    leaders.get(0).teamId,
                    null,
                    null,
                    null,
                    "champion"
            );
        }
        if (leaders.size() != 2) {
            throw new IllegalStateException(
                    "PC Calcio playoff selection is ambiguous for more than two leaders"
            );
        }
        Fixture playoff = state.fixtures.get(34 * 9);
        if (!playoff.played()) {
            return new SeasonStatus(
                    SeasonStatus.Phase.PLAYOFF_REQUIRED,
                    null,
                    leaders.get(0).teamId,
                    leaders.get(1).teamId,
                    playoff.index,
                    null
            );
        }
        int champion;
        String resolution;
        if (playoff.scoreA > playoff.scoreB) {
            champion = playoff.teamA;
            resolution = "playoff";
        } else if (playoff.scoreB > playoff.scoreA) {
            champion = playoff.teamB;
            resolution = "playoff";
        } else {
            champion = playoff.teamA;
            resolution = "first_team_wins_penalties_5_4";
        }
        return new SeasonStatus(
                SeasonStatus.Phase.COMPLETE,
                champion,
                playoff.teamA,
                playoff.teamB,
                playoff.index,
                resolution
        );
    }

    public static void preparePlayoff(CareerState state) {
        SeasonStatus status = status(state);
        if (status.phase != SeasonStatus.Phase.PLAYOFF_REQUIRED) {
            return;
        }
        Fixture playoff = state.fixtures.get(status.playoffFixtureIndex);
        playoff.teamA = status.playoffTeamA;
        playoff.teamB = status.playoffTeamB;
        playoff.scoreA = null;
        playoff.scoreB = null;
    }

    public static void startNextSeason(CareerState state) {
        SeasonStatus status = status(state);
        if (status.phase != SeasonStatus.Phase.COMPLETE) {
            throw new IllegalStateException(
                    "The next season is available only after a completed season"
            );
        }
        state.roundIndex = 0;
        for (Fixture fixture : state.fixtures) {
            fixture.scoreA = null;
            fixture.scoreB = null;
        }
        for (Team team : state.teams.subList(0, 18)) {
            for (Player player : team.players) {
                player.availability = 0;
                player.disciplinePoints = 0;
            }
        }
    }
}
