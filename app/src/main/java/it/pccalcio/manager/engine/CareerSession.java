package it.pccalcio.manager.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CareerSession {
    private CareerState state;
    private MatchResult lastManagedResult;

    public CareerSession(CareerState state) {
        this.state = state.copy();
    }

    public CareerState state() {
        return state;
    }

    public MatchResult lastManagedResult() {
        return lastManagedResult;
    }

    public List<MatchResult> playCurrentRound() {
        if (state.roundIndex >= 34) {
            SeasonStatus seasonStatus = SeasonEngine.status(state);
            if (seasonStatus.phase == SeasonStatus.Phase.PLAYOFF_REQUIRED) {
                SeasonEngine.preparePlayoff(state);
                Fixture playoff = state.fixtures.get(34 * 9);
                MatchResult result = ManagerEngine.simulate(
                        state, playoff.index, state.randomSeed
                );
                ManagerEngine.apply(state, result);
                lastManagedResult = result;
                return Collections.singletonList(result);
            }
            return Collections.emptyList();
        }
        int first = state.roundIndex * 9;
        int last = first + 9;
        List<MatchResult> results = new ArrayList<>();
        for (int index = first; index < last; index++) {
            Fixture fixture = state.fixtures.get(index);
            if (fixture.played()) {
                continue;
            }
            MatchResult result = ManagerEngine.simulate(state, index, state.randomSeed);
            ManagerEngine.apply(state, result);
            results.add(result);
            if (fixture.teamA == state.managedTeamId || fixture.teamB == state.managedTeamId) {
                lastManagedResult = result;
            }
        }
        return results;
    }

    public SeasonStatus seasonStatus() {
        return SeasonEngine.status(state);
    }

    public CareerSession copy() {
        CareerSession copy = new CareerSession(state);
        copy.lastManagedResult = lastManagedResult;
        return copy;
    }
}
