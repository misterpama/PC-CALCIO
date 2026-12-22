package it.pccalcio.manager.engine;

public final class GoalEvent {
    public final int side;
    public final int teamId;
    public final int playerId;
    public final String playerName;
    public final int minute;
    public final int lineupPosition;

    public GoalEvent(
            int side,
            int teamId,
            int playerId,
            String playerName,
            int minute,
            int lineupPosition
    ) {
        this.side = side;
        this.teamId = teamId;
        this.playerId = playerId;
        this.playerName = playerName;
        this.minute = minute;
        this.lineupPosition = lineupPosition;
    }
}
