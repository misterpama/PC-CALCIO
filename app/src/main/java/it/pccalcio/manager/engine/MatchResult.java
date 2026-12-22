package it.pccalcio.manager.engine;

import java.util.ArrayList;
import java.util.List;

public final class MatchResult {
    public final int fixtureIndex;
    public final int teamA;
    public final int teamB;
    public final int scoreA;
    public final int scoreB;
    public final long initialSeed;
    public final long finalSeed;
    public final List<GoalEvent> goals = new ArrayList<>();
    public final List<DisciplineEvent> discipline = new ArrayList<>();
    public final List<InjuryEvent> injuries = new ArrayList<>();

    public MatchResult(
            int fixtureIndex,
            int teamA,
            int teamB,
            int scoreA,
            int scoreB,
            long initialSeed,
            long finalSeed
    ) {
        this.fixtureIndex = fixtureIndex;
        this.teamA = teamA;
        this.teamB = teamB;
        this.scoreA = scoreA;
        this.scoreB = scoreB;
        this.initialSeed = initialSeed;
        this.finalSeed = finalSeed;
    }
}
