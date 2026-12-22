package it.pccalcio.manager.engine;

public final class InjuryEvent {
    public final int teamId;
    public final int playerId;
    public final String playerName;
    public final int roundIndex;
    public final int durationRounds;

    public InjuryEvent(
            int teamId, int playerId, String playerName, int roundIndex, int durationRounds
    ) {
        this.teamId = teamId;
        this.playerId = playerId;
        this.playerName = playerName;
        this.roundIndex = roundIndex;
        this.durationRounds = durationRounds;
    }
}
