package it.pccalcio.manager.engine;

import java.util.ArrayList;
import java.util.List;

public final class CareerState {
    public int roundIndex;
    public long randomSeed = 1234L;
    public int managedTeamId;
    public final List<Team> teams = new ArrayList<>();
    public final List<Fixture> fixtures = new ArrayList<>();

    public CareerState copy() {
        CareerState copy = new CareerState();
        copy.roundIndex = roundIndex;
        copy.randomSeed = randomSeed;
        copy.managedTeamId = managedTeamId;
        for (Team team : teams) {
            copy.teams.add(team.copy());
        }
        for (Fixture fixture : fixtures) {
            copy.fixtures.add(fixture.copy());
        }
        return copy;
    }

    public Fixture currentManagedFixture() {
        int first = roundIndex * 9;
        int last = Math.min(first + 9, fixtures.size());
        for (int index = first; index < last; index++) {
            Fixture fixture = fixtures.get(index);
            if (!fixture.played()
                    && (fixture.teamA == managedTeamId || fixture.teamB == managedTeamId)) {
                return fixture;
            }
        }
        return null;
    }
}
