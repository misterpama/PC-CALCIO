package it.pccalcio.manager.engine;

public final class Fixture {
    public final int index;
    public final int round;
    public final int fixture;
    public int teamA;
    public int teamB;
    public Integer scoreA;
    public Integer scoreB;

    public Fixture(int index, int round, int fixture, int teamA, int teamB) {
        this.index = index;
        this.round = round;
        this.fixture = fixture;
        this.teamA = teamA;
        this.teamB = teamB;
    }

    public boolean played() {
        return scoreA != null && scoreB != null;
    }

    public Fixture copy() {
        Fixture copy = new Fixture(index, round, fixture, teamA, teamB);
        copy.scoreA = scoreA;
        copy.scoreB = scoreB;
        return copy;
    }
}
