package it.pccalcio.manager.engine;

public final class DisciplineEvent {
    public final int teamId;
    public final int playerId;
    public final String playerName;
    public final int minute;
    public final int code;

    public DisciplineEvent(
            int teamId, int playerId, String playerName, int minute, int code
    ) {
        this.teamId = teamId;
        this.playerId = playerId;
        this.playerName = playerName;
        this.minute = minute;
        this.code = code;
    }
}
