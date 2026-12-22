package it.pccalcio.manager.engine;

public final class SeasonStatus {
    public enum Phase {
        REGULAR_SEASON,
        PLAYOFF_REQUIRED,
        COMPLETE,
    }

    public final Phase phase;
    public final Integer championTeamId;
    public final Integer playoffTeamA;
    public final Integer playoffTeamB;
    public final Integer playoffFixtureIndex;
    public final String resolution;

    public SeasonStatus(
            Phase phase,
            Integer championTeamId,
            Integer playoffTeamA,
            Integer playoffTeamB,
            Integer playoffFixtureIndex,
            String resolution
    ) {
        this.phase = phase;
        this.championTeamId = championTeamId;
        this.playoffTeamA = playoffTeamA;
        this.playoffTeamB = playoffTeamB;
        this.playoffFixtureIndex = playoffFixtureIndex;
        this.resolution = resolution;
    }
}
