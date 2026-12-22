package it.pccalcio.manager.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;

import org.json.JSONException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import it.pccalcio.manager.data.CareerRepository;
import it.pccalcio.manager.data.SeasonAssetLoader;
import it.pccalcio.manager.engine.CareerSession;
import it.pccalcio.manager.engine.CareerState;
import it.pccalcio.manager.engine.Fixture;
import it.pccalcio.manager.engine.ManagerEngine;
import it.pccalcio.manager.engine.MatchResult;
import it.pccalcio.manager.engine.Player;
import it.pccalcio.manager.engine.StandingsRow;
import it.pccalcio.manager.engine.Team;

public final class ManagerSurfaceView extends View {
    private static final float MINIMUM_TOUCH_DP = 48f;

    private final LogicalViewport viewport = new LogicalViewport();
    private final Paint background = new Paint();
    private final Paint panel = new Paint();
    private final Paint darkPanel = new Paint();
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint mutedText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bitmapPaint = new Paint();
    private final List<TouchControl> controls = new ArrayList<>();
    private final Rect safeInsets = new Rect();
    private CareerSession session;
    private CareerRepository repository;
    private Screen screen = Screen.HUB;
    private DialogType dialog = DialogType.NONE;
    private String statusMessage = "";
    private Integer selectedPlayerId;
    private int resultRoundIndex;
    private Map<String, int[]> tacticPresets = new LinkedHashMap<>();
    private final TeamCrestCache crestCache;

    public ManagerSurfaceView(Context context) {
        this(context, null);
    }

    public ManagerSurfaceView(Context context, AttributeSet attributes) {
        super(context, attributes);
        background.setColor(Color.BLACK);
        panel.setColor(Color.rgb(0, 86, 84));
        darkPanel.setColor(Color.rgb(0, 35, 54));
        text.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.BOLD));
        text.setColor(Color.WHITE);
        text.setTextSize(16f);
        mutedText.setTypeface(Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL));
        mutedText.setColor(Color.rgb(220, 236, 214));
        mutedText.setTextSize(13f);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(2f);
        border.setColor(Color.rgb(228, 188, 56));
        bitmapPaint.setFilterBitmap(false);
        crestCache = new TeamCrestCache(context);
        setKeepScreenOn(true);
        setFocusable(true);
        loadInitialSeason();
    }

    private void loadInitialSeason() {
        try {
            CareerState state = SeasonAssetLoader.load199495(
                    getContext().getAssets()
            );
            repository = new CareerRepository(getContext());
            if (repository.exists()) {
                try {
                    state = repository.load();
                } catch (IOException | JSONException saveFailure) {
                    repository.quarantineCorruptSave();
                    statusMessage = "Salvataggio non valido: caricata la stagione iniziale";
                }
            } else {
                screen = Screen.TEAM_SELECT;
            }
            session = new CareerSession(state);
            resultRoundIndex = state.roundIndex;
            tacticPresets = SeasonAssetLoader.loadTacticPresets(
                    getContext().getAssets()
            );
        } catch (IOException | JSONException exception) {
            throw new IllegalStateException(
                    "Cannot load the 1994/95 season asset", exception
            );
        }
    }

    @Override
    public WindowInsets onApplyWindowInsets(WindowInsets insets) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            android.graphics.Insets cutout = insets.getInsets(
                    WindowInsets.Type.displayCutout()
                            | WindowInsets.Type.systemBars()
            );
            safeInsets.set(cutout.left, cutout.top, cutout.right, cutout.bottom);
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                && insets.getDisplayCutout() != null) {
            safeInsets.set(
                    Math.max(insets.getSystemWindowInsetLeft(),
                            insets.getDisplayCutout().getSafeInsetLeft()),
                    Math.max(insets.getSystemWindowInsetTop(),
                            insets.getDisplayCutout().getSafeInsetTop()),
                    Math.max(insets.getSystemWindowInsetRight(),
                            insets.getDisplayCutout().getSafeInsetRight()),
                    Math.max(insets.getSystemWindowInsetBottom(),
                            insets.getDisplayCutout().getSafeInsetBottom())
            );
        } else {
            safeInsets.set(
                    insets.getSystemWindowInsetLeft(),
                    insets.getSystemWindowInsetTop(),
                    insets.getSystemWindowInsetRight(),
                    insets.getSystemWindowInsetBottom()
            );
        }
        requestLayout();
        return insets;
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        viewport.layout(width, height, safeInsets);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float[] point = {event.getX(), event.getY()};
        viewport.toLogical().mapPoints(point);
        boolean insideScreen =
                point[0] >= 0f
                        && point[0] < LogicalViewport.LOGICAL_WIDTH
                        && point[1] >= 0f
                        && point[1] < LogicalViewport.LOGICAL_HEIGHT;
        if (!insideScreen) {
            return true;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            TouchControl nearestControl = null;
            float nearestDistance = Float.MAX_VALUE;
            for (TouchControl control : controls) {
                RectF touch = viewport.expandedTouchRect(
                        control.bounds,
                        MINIMUM_TOUCH_DP * getResources().getDisplayMetrics().density
                );
                if (touch.contains(point[0], point[1])) {
                    float dx = point[0] - control.bounds.centerX();
                    float dy = point[1] - control.bounds.centerY();
                    float distance = dx * dx + dy * dy;
                    if (distance < nearestDistance) {
                        nearestDistance = distance;
                        nearestControl = control;
                    }
                }
            }
            if (nearestControl != null) {
                performAction(nearestControl);
                performClick();
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    private void performAction(TouchControl control) {
        if (session == null) {
            return;
        }
        Action action = control.action;
        if (action == Action.SELECT_TEAM) {
            selectManagedTeam(control.value);
            return;
        }
        if (action == Action.CONFIRM_YES) {
            if (dialog == DialogType.SAVE) {
                saveCareer();
            } else if (dialog == DialogType.ABANDON) {
                ((android.app.Activity) getContext()).finishAffinity();
                return;
            } else if (dialog == DialogType.SELL_WARNING) {
                dialog = DialogType.NONE;
                screen = Screen.SELL;
                invalidate();
                return;
            }
            dialog = DialogType.NONE;
            screen = Screen.HUB;
            invalidate();
            return;
        }
        if (action == Action.CONFIRM_NO) {
            dialog = DialogType.NONE;
            screen = Screen.HUB;
            invalidate();
            return;
        }
        if (action == Action.PLAY) {
            resultRoundIndex = session.state().roundIndex;
            List<MatchResult> results = session.playCurrentRound();
            statusMessage = results.isEmpty()
                    ? "Nessuna partita da giocare"
                    : "Giornata completata";
            screen = Screen.RESULTS;
        } else if (action == Action.SAVE) {
            dialog = DialogType.SAVE;
            screen = Screen.DIALOG;
            invalidate();
            return;
        } else if (action == Action.MENU) {
            dialog = DialogType.ABANDON;
            screen = Screen.DIALOG;
            invalidate();
            return;
        } else if (action == Action.SELL) {
            dialog = DialogType.SELL_WARNING;
            screen = Screen.DIALOG;
            invalidate();
            return;
        } else if (action == Action.RETURN) {
            screen = Screen.HUB;
            selectedPlayerId = null;
            statusMessage = "";
        } else if (action == Action.SELECT_PLAYER) {
            List<Player> players = session.state().teams
                    .get(session.state().managedTeamId).players;
            if (control.value < players.size()) {
                int playerId = players.get(control.value).id;
                if (selectedPlayerId == null) {
                    selectedPlayerId = playerId;
                } else if (selectedPlayerId == playerId) {
                    selectedPlayerId = null;
                } else {
                    try {
                        ManagerEngine.swapLineupPlayers(
                                session.state(),
                                session.state().managedTeamId,
                                selectedPlayerId,
                                playerId
                        );
                        selectedPlayerId = null;
                        statusMessage = "Formazione aggiornata";
                    } catch (IllegalStateException exception) {
                        statusMessage = exception.getMessage();
                    }
                }
            }
        } else if (action == Action.APPLY_TACTIC && control.name != null) {
            ManagerEngine.applyTactic(
                    session.state(),
                    session.state().managedTeamId,
                    tacticPresets.get(control.name)
            );
            statusMessage = "Tattica " + control.name + " selezionata";
        } else if (action == Action.TRAINING_MINUS || action == Action.TRAINING_PLUS) {
            try {
                ManagerEngine.adjustTrainingFocus(
                        session.state(),
                        session.state().managedTeamId,
                        control.value,
                        action == Action.TRAINING_MINUS ? -1 : 1
                );
                statusMessage = "Allenamento aggiornato";
            } catch (IllegalStateException | IllegalArgumentException exception) {
                statusMessage = exception.getMessage();
            }
        } else if (action == Action.BUY_PLAYER) {
            int sellerTeamId = control.value / 1000;
            int playerId = control.value % 1000;
            Team buyer = session.state().teams.get(session.state().managedTeamId);
            Player player = session.state().teams.get(sellerTeamId).players.get(playerId);
            try {
                if (buyer.players.size() >= 38) {
                    throw new IllegalStateException("Rosa completa");
                }
                ManagerEngine.transferPlayer(
                        session.state(),
                        sellerTeamId,
                        playerId,
                        session.state().managedTeamId,
                        player.value
                );
                statusMessage = "Acquisto completato";
            } catch (IllegalStateException | IllegalArgumentException exception) {
                statusMessage = exception.getMessage();
            }
        } else if (action == Action.SELL_PLAYER) {
            int sellerTeamId = control.value / 1000;
            int playerId = control.value % 1000;
            Team seller = session.state().teams.get(sellerTeamId);
            Player player = seller.players.get(playerId);
            if (seller.players.size() <= 20) {
                statusMessage = "La squadra ha pochi giocatori";
            } else {
                int buyerTeamId = (sellerTeamId + 1) % 18;
                try {
                    ManagerEngine.transferPlayer(
                            session.state(), sellerTeamId, playerId, buyerTeamId, player.value
                    );
                    statusMessage = "Giocatore venduto";
                } catch (IllegalStateException | IllegalArgumentException exception) {
                    statusMessage = exception.getMessage();
                }
            }
        } else if (action == Action.TICKET_MINUS || action == Action.TICKET_PLUS) {
            Team team = session.state().teams.get(session.state().managedTeamId);
            double next = team.ticketPrice + (action == Action.TICKET_PLUS ? 5000 : -5000);
            try {
                ManagerEngine.updateTicketPrices(
                        session.state(), next, team.seasonTicketPrice
                );
                statusMessage = "Prezzo aggiornato";
            } catch (IllegalArgumentException exception) {
                statusMessage = exception.getMessage();
            }
        } else if (action == Action.SEASON_MINUS || action == Action.SEASON_PLUS) {
            Team team = session.state().teams.get(session.state().managedTeamId);
            double next = team.seasonTicketPrice
                    + (action == Action.SEASON_PLUS ? 500000 : -500000);
            try {
                ManagerEngine.updateTicketPrices(
                        session.state(), team.ticketPrice, next
                );
                statusMessage = "Prezzo aggiornato";
            } catch (IllegalArgumentException exception) {
                statusMessage = exception.getMessage();
            }
        } else {
            screen = screenFor(action);
        }
        invalidate();
    }

    private void saveCareer() {
        try {
            repository.save(session.state());
            statusMessage = "Campionato memorizzato";
        } catch (IOException | JSONException exception) {
            statusMessage = "Errore durante la memorizzazione";
        }
    }

    private void selectManagedTeam(int teamId) {
        session.state().managedTeamId = teamId;
        for (Team team : session.state().teams) {
            team.managed = team.id == teamId;
        }
        screen = Screen.HUB;
        statusMessage = "Campionato Manager";
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        canvas.drawRect(0, 0, getWidth(), getHeight(), background);
        int checkpoint = canvas.save();
        canvas.concat(viewport.toScreen());
        controls.clear();
        switch (screen) {
            case TEAM_SELECT:
                drawTeamSelect(canvas);
                break;
            case DIALOG:
                drawConfirmationDialog(canvas);
                break;
            case FORMATION:
                drawFormation(canvas);
                break;
            case TACTICS:
                drawTactics(canvas);
                break;
            case OPPONENTS:
                drawOpponents(canvas);
                break;
            case STANDINGS:
                drawStandings(canvas);
                break;
            case RESULTS:
                drawResults(canvas);
                break;
            case BUY:
                drawMarket(canvas, false);
                break;
            case SELL:
                drawMarket(canvas, true);
                break;
            case CASH:
                drawCash(canvas);
                break;
            case DECISIONS:
                drawDecisions(canvas);
                break;
            case NEWS:
                drawNews(canvas);
                break;
            default:
                drawManagerHub(canvas);
                break;
        }
        canvas.drawRect(1, 1, 639, 479, border);
        if (!statusMessage.isEmpty()) {
            mutedText.setTextSize(12f);
            canvas.drawText(statusMessage, 12f, 470f, mutedText);
        }
        canvas.restoreToCount(checkpoint);
    }

    private void drawManagerHub(Canvas canvas) {
        canvas.drawColor(Color.rgb(191, 195, 189));
        Team team = session.state().teams.get(session.state().managedTeamId);
        Fixture fixture = session.state().currentManagedFixture();
        canvas.drawRect(0, 0, 640, 45, panel);
        drawText(canvas, "Campionato Manager", 24, 29);
        drawRightAligned(canvas, team.name, 260, 29, 104);
        if (fixture != null) {
            Team opponent = session.state().teams.get(
                    fixture.teamA == team.id ? fixture.teamB : fixture.teamA
            );
            drawRightAligned(canvas, opponent.name, 374, 29, 104);
            drawText(canvas, "GIORNATA " + (session.state().roundIndex + 1), 490, 29);
        }

        drawPanel(canvas, 20, 60, 228, 96, "Tutto di:");
        drawText(canvas, "TEST", 34, 96);
        drawText(canvas, team.name, 34, 132);
        drawCrest(canvas, team.id, 176, 69, 56, 72);

        drawPanel(canvas, 266, 60, 354, 176, "ALLENATORE");
        drawHubTile(canvas, 288, 104, 136, 46, "FORMAZIONE", Action.FORMATION);
        drawHubTile(canvas, 438, 104, 154, 46, "TATTICHE", Action.TACTICS);
        drawHubTile(canvas, 288, 162, 136, 46, "AVVERSARI", Action.OPPONENTS);
        drawHubTile(canvas, 438, 162, 154, 46, "CLASSIFICA", Action.STANDINGS);

        drawPanel(canvas, 20, 255, 282, 160, "CALCIOMERCATO");
        drawHubTile(canvas, 45, 302, 106, 72, "COMPRARE", Action.BUY);
        drawHubTile(canvas, 171, 302, 106, 72, "VENDERE", Action.SELL);

        drawPanel(canvas, 328, 255, 292, 160, "FINANZE");
        drawHubTile(canvas, 354, 302, 106, 72, "CASSA", Action.CASH);
        drawHubTile(canvas, 488, 302, 106, 72, "DECISIONI", Action.DECISIONS);

        drawHubTile(
                canvas, 266, 207, 354, 29, "RISULTATI GIORNATA", Action.RESULTS
        );

        MatchResult result = session.lastManagedResult();
        if (result != null) {
            drawText(
                    canvas,
                    result.scoreA + " - " + result.scoreB,
                    438,
                    293
            );
        }

        drawBottomControl(canvas, 8, 385, 148, 70, "MENU", Action.MENU);
        drawBottomControl(canvas, 164, 385, 148, 70, "MEMORIZZA", Action.SAVE);
        drawBottomControl(canvas, 320, 385, 148, 70, "NOTIZIE", Action.NEWS);
        drawBottomControl(canvas, 476, 385, 156, 70, "GIOCA", Action.PLAY);
    }

    private void drawHubTile(
            Canvas canvas,
            float x,
            float y,
            float width,
            float height,
            String label,
            Action action
    ) {
        canvas.drawRect(x, y, x + width, y + height, darkPanel);
        canvas.drawRect(x, y, x + width, y + height, border);
        drawCenteredText(canvas, label, x, y + height / 2f + 5f, width);
        addControl(action, x, y, width, height);
    }

    private void drawCrest(
            Canvas canvas, int teamId, float x, float y, float width, float height
    ) {
        Bitmap crest = crestCache.get(teamId);
        if (crest != null) {
            canvas.drawBitmap(
                    crest,
                    null,
                    new RectF(x, y, x + width, y + height),
                    bitmapPaint
            );
        }
    }

    private void drawRightAligned(
            Canvas canvas, String value, float x, float y, float width
    ) {
        text.setTextSize(14f);
        canvas.drawText(value, x + width - text.measureText(value), y, text);
    }

    private Screen screenFor(Action action) {
        switch (action) {
            case FORMATION:
                return Screen.FORMATION;
            case TACTICS:
                return Screen.TACTICS;
            case OPPONENTS:
                return Screen.OPPONENTS;
            case STANDINGS:
                return Screen.STANDINGS;
            case RESULTS:
                return Screen.RESULTS;
            case BUY:
                return Screen.BUY;
            case SELL:
                return Screen.SELL;
            case CASH:
                return Screen.CASH;
            case DECISIONS:
                return Screen.DECISIONS;
            case NEWS:
                return Screen.NEWS;
            default:
                return Screen.HUB;
        }
    }

    private void drawTeamSelect(Canvas canvas) {
            drawTableScreenHeader(canvas, "SELEZIONA UNA SQUADRA");
            for (int teamId = 0; teamId < 18; teamId++) {
                int column = teamId % 6;
                int row = teamId / 6;
                float x = 18f + column * 103f;
                float y = 66f + row * 122f;
                canvas.drawRect(x, y, x + 92, y + 112, panel);
                canvas.drawRect(x, y, x + 92, y + 112, border);
                drawCrest(canvas, teamId, x + 22, y + 8, 48, 64);
                String name = session.state().teams.get(teamId).name;
                drawCenteredText(canvas, shorten(name, 12), x, y + 96, 92);
                addListControl(Action.SELECT_TEAM, teamId, x, y, 92, 112);
            }
    }

    private void drawConfirmationDialog(Canvas canvas) {
            drawManagerHub(canvas);
            canvas.drawRect(112, 132, 528, 350, darkPanel);
            canvas.drawRect(112, 132, 528, 350, border);
            String[] lines;
            String title;
            switch (dialog) {
                case SAVE:
                    title = "MEMORIZZAZIONE CAMPIONATO";
                    lines = new String[] {
                            "Desideri memorizzare il campionato?",
                            "L'archivio corrente sarà aggiornato."
                    };
                    break;
                case SELL_WARNING:
                    title = "ATTENZIONE";
                    lines = new String[] {
                            "Ci sono delle defezioni nell'undici titolare.",
                            "Vuoi continuare?"
                    };
                    break;
                case ABANDON:
                    title = "ABBANDONO DEL CAMPIONATO";
                    lines = new String[] {
                            "Sei sicuro che vuoi abbandonare",
                            "il campionato attuale?"
                    };
                    break;
                default:
                    title = "CONFERMA";
                    lines = new String[] {"Confermi l'operazione?"};
                    break;
            }
            drawCenteredText(canvas, title, 112, 166, 416);
            for (int index = 0; index < lines.length; index++) {
                drawCenteredText(canvas, lines[index], 112, 211 + index * 28, 416);
            }
            drawBottomControl(canvas, 170, 284, 116, 42, "SI", Action.CONFIRM_YES);
            drawBottomControl(canvas, 354, 284, 116, 42, "NO", Action.CONFIRM_NO);
    }

    private void drawFormation(Canvas canvas) {
        drawTableScreenHeader(canvas, "FORMAZIONE");
        Team team = session.state().teams.get(session.state().managedTeamId);
        text.setTextSize(12f);
        canvas.drawText("N.  GIOCATORE                         V/R/A/Q  POS", 18f, 62f, text);
        List<Player> players = team.players;
        for (int index = 0; index < Math.min(players.size(), 20); index++) {
            Player player = players.get(index);
            float y = 77f + index * 18f;
            boolean selected = selectedPlayerId != null && selectedPlayerId == player.id;
            if (selected) {
                canvas.drawRect(12f, y - 12f, 420f, y + 5f, panel);
            }
            String summary = String.format(
                    "%2d  %-30s %2d %2d",
                    player.id + 1,
                    shorten(player.fullName, 30),
                    player.averageRating(),
                    player.position
            );
            canvas.drawText(summary, 18f, y, mutedText);
            addListControl(Action.SELECT_PLAYER, index, 12, y - 13, 408, 18);
        }
        drawPanel(canvas, 442, 52, 186, 320, "CAMPO");
        for (Player player : players) {
            if (player.position >= 1 && player.position <= 11) {
                float x = 530f + ((player.position - 1) % 3 - 1) * 45f;
                float y = 100f + (player.position - 1) / 3f * 61f;
                canvas.drawCircle(x, y, 15f, border);
                drawCenteredText(canvas, String.valueOf(player.position), x - 15f, y + 5f, 30f);
            }
        }
        drawReturn(canvas);
    }

    private void drawTactics(Canvas canvas) {
        drawTableScreenHeader(canvas, "TATTICHE");
        int index = 0;
        for (String tactic : tacticPresets.keySet()) {
            float x = 18f + (index % 3) * 104f;
            float y = 60f + (index / 3) * 48f;
            drawPanel(canvas, x, y, 96, 38, tactic);
            addNamedControl(Action.APPLY_TACTIC, tactic, x, y, 96, 38);
            index++;
        }
        Team team = session.state().teams.get(session.state().managedTeamId);
        drawPanel(canvas, 18, 168, 300, 196, "ALLENAMENTO SPECIFICO");
        String[] labels = {"DIFESA", "CENTROCAMPO", "ATTACCO"};
        for (int area = 0; area < 3; area++) {
            float y = 218f + area * 48f;
            drawText(canvas, labels[area], 34, y);
            drawText(canvas, String.valueOf(team.trainingFocus[area]), 178, y);
            drawCompactControl(canvas, "-", Action.TRAINING_MINUS, area, 226, y - 26);
            drawCompactControl(canvas, "+", Action.TRAINING_PLUS, area, 274, y - 26);
        }
        drawPanel(canvas, 338, 168, 284, 196, "TATTICA ATTUALE");
        int[] matrix = team.tactic;
        int[] xPositions = {0, -38, 38, -58, 0, 58, -66, -22, 22, 66, 0};
        for (int position = 0; position < 11; position++) {
            int base = position * 8;
            int xOffset = xPositions[position];
            float x = 480f + xOffset;
            float y = 210f + matrix[base + 1] * 10f;
            canvas.drawCircle(x, y, 12f, border);
            drawCenteredText(canvas, String.valueOf(position + 1), x - 12f, y + 5f, 24f);
        }
        drawReturn(canvas);
    }

    private void drawStandings(Canvas canvas) {
        drawTableScreenHeader(canvas, "CLASSIFICA");
        List<StandingsRow> rows = ManagerEngine.standings(
                session.state(), Math.max(1, session.state().roundIndex)
        );
        drawText(canvas, "   SQUADRA                 G  V  P  S  GF GS  PT", 18, 62);
        for (int index = 0; index < rows.size(); index++) {
            StandingsRow row = rows.get(index);
            String line = String.format(
                    "%2d %-22s %2d %2d %2d %2d %3d %3d %3d",
                    row.position,
                    shorten(row.teamName, 22),
                    row.played,
                    row.wins,
                    row.draws,
                    row.losses,
                    row.goalsFor,
                    row.goalsAgainst,
                    row.points
            );
            canvas.drawText(line, 18f, 82f + index * 18f, mutedText);
        }
        drawReturn(canvas);
    }

    private void drawResults(Canvas canvas) {
        drawTableScreenHeader(canvas, "PARTITE DELLA GIORNATA");
        int round = Math.max(0, Math.min(resultRoundIndex, 34));
        int first = round * 9;
        for (int index = 0; index < 9; index++) {
            Fixture fixture = session.state().fixtures.get(first + index);
            Team teamA = session.state().teams.get(fixture.teamA);
            Team teamB = session.state().teams.get(fixture.teamB);
            String score = fixture.played()
                    ? fixture.scoreA + " - " + fixture.scoreB
                    : "-";
            drawText(
                    canvas,
                    String.format("%-18s %5s %18s", teamA.name, score, teamB.name),
                    58,
                    76 + index * 34
            );
        }
        drawReturn(canvas);
    }

    private void drawMarket(Canvas canvas, boolean selling) {
        drawTableScreenHeader(canvas, selling ? "VENDITA GIOCATORI" : "CALCIOMERCATO");
        Team team = session.state().teams.get(session.state().managedTeamId);
        drawText(canvas, "CASSA: " + compactMoney(team.cash), 330, 60);
        List<MarketRow> rows = marketRows(selling);
        drawText(canvas, "GIOCATORE                     VOTO       VALORE", 18, 84);
        for (int index = 0; index < Math.min(rows.size(), 19); index++) {
            MarketRow row = rows.get(index);
            float y = 104f + index * 17f;
            canvas.drawText(
                    String.format(
                            "%-30s %3d %13s",
                            shorten(row.player.fullName, 30),
                            row.player.averageRating(),
                            compactMoney(row.player.value)
                    ),
                    18f,
                    y,
                    mutedText
            );
            addListControl(
                    selling ? Action.SELL_PLAYER : Action.BUY_PLAYER,
                    row.teamId * 1000 + row.player.id,
                    12,
                    y - 13,
                    615,
                    17
            );
        }
        drawReturn(canvas);
    }

    private void drawOpponents(Canvas canvas) {
        drawTableScreenHeader(canvas, "AVVERSARI");
        Fixture fixture = session.state().currentManagedFixture();
        if (fixture == null) {
            drawText(canvas, "Nessun avversario disponibile", 30, 90);
            drawReturn(canvas);
            return;
        }
        int opponentId = fixture.teamA == session.state().managedTeamId
                ? fixture.teamB
                : fixture.teamA;
        Team opponent = session.state().teams.get(opponentId);
        drawPanel(canvas, 18, 55, 180, 312, opponent.name);
        drawText(canvas, opponent.stadiumName, 30, 92);
        drawText(canvas, "POSIZIONE " + opponent.rank, 30, 118);
        drawText(canvas, "CASSA " + compactMoney(opponent.cash), 30, 144);
        drawText(canvas, "FORMAZIONE", 230, 70);
        int row = 0;
        for (Player player : opponent.players) {
            if (row >= 20) {
                break;
            }
            canvas.drawText(
                    String.format(
                            "%2d %-28s %2d",
                            player.position,
                            shorten(player.fullName, 28),
                            player.averageRating()
                    ),
                    230f,
                    90f + row++ * 17f,
                    mutedText
            );
        }
        drawReturn(canvas);
    }

    private void drawCash(Canvas canvas) {
        drawTableScreenHeader(canvas, "CASSA");
        Team team = session.state().teams.get(session.state().managedTeamId);
        drawText(canvas, "CASSA PRECEDENTE", 48, 94);
        drawText(canvas, compactMoney(team.cash), 360, 94);
        drawText(canvas, "CREDITO ATTUALE", 48, 132);
        drawText(canvas, compactMoney(team.credit), 360, 132);
        drawText(canvas, "BIGLIETTERIA", 48, 170);
        drawText(canvas, compactMoney(team.ticketPrice), 360, 170);
        drawText(canvas, "ABBONAMENTI", 48, 208);
        drawText(canvas, compactMoney(team.seasonTicketPrice), 360, 208);
        drawText(canvas, "POSIZIONE", 48, 258);
        drawText(canvas, String.valueOf(team.rank), 360, 258);
        drawReturn(canvas);
    }

    private void drawDecisions(Canvas canvas) {
        drawTableScreenHeader(canvas, "DECISIONI");
        Team team = session.state().teams.get(session.state().managedTeamId);
        drawText(canvas, "BIGLIETTERIA", 40, 88);
        drawText(canvas, compactMoney(team.ticketPrice), 240, 88);
        drawCompactControl(canvas, "-", Action.TICKET_MINUS, 0, 420, 62);
        drawCompactControl(canvas, "+", Action.TICKET_PLUS, 0, 468, 62);
        drawText(canvas, "ABBONAMENTO", 40, 144);
        drawText(canvas, compactMoney(team.seasonTicketPrice), 240, 144);
        drawCompactControl(canvas, "-", Action.SEASON_MINUS, 0, 420, 118);
        drawCompactControl(canvas, "+", Action.SEASON_PLUS, 0, 468, 118);
        drawText(canvas, "CREDITO ATTUALE", 40, 200);
        drawText(canvas, compactMoney(team.credit), 240, 200);
        drawText(canvas, "SETTIMANE RESTITUZIONE " + team.repaymentWeeks, 40, 240);
        drawReturn(canvas);
    }

    private void drawNews(Canvas canvas) {
        drawTableScreenHeader(canvas, "PC CALCIO - NOTIZIE");
        drawText(canvas, "GIORNATA " + (session.state().roundIndex + 1), 42, 84);
        String[] lines = {
                "Mercato: nessuna nuova offerta.",
                "Classifica: risultati aggiornati alla giornata.",
                "Infortuni: controlla la formazione prima di Gioca.",
        };
        for (int index = 0; index < lines.length; index++) {
            canvas.drawText(lines[index], 42f, 132f + index * 38f, mutedText);
        }
        drawReturn(canvas);
    }

    private void drawTableScreenHeader(Canvas canvas, String title) {
        canvas.drawRect(0, 0, 640, 480, darkPanel);
        drawPanel(canvas, 8, 7, 624, 38, title);
    }

    private void drawReturn(Canvas canvas) {
        drawBottomControl(canvas, 486, 418, 138, 42, "RITORNA", Action.RETURN);
    }

    private void drawCompactControl(
            Canvas canvas, String label, Action action, int value, float x, float y
    ) {
        canvas.drawRect(x, y, x + 40, y + 32, panel);
        canvas.drawRect(x, y, x + 40, y + 32, border);
        drawCenteredText(canvas, label, x, y + 22, 40);
        addNumberedControl(action, value, x, y, 40, 32);
    }

    private String compactMoney(double value) {
        return String.format("%,.0f", value);
    }

    private String shorten(String value, int maximum) {
        return value.length() <= maximum ? value : value.substring(0, maximum - 1);
    }

    private List<MarketRow> marketRows(boolean selling) {
        List<MarketRow> rows = new ArrayList<>();
        if (selling) {
            for (Player player : session.state().teams.get(session.state().managedTeamId).players) {
                rows.add(new MarketRow(session.state().managedTeamId, player));
            }
            return rows;
        }
        for (Team team : session.state().teams.subList(0, 18)) {
            if (team.id == session.state().managedTeamId) {
                continue;
            }
            for (Player player : team.players) {
                if (player.availability == 0) {
                    rows.add(new MarketRow(team.id, player));
                }
            }
        }
        rows.sort((left, right) -> Double.compare(right.player.value, left.player.value));
        return rows;
    }

    private void drawPanel(Canvas canvas, float x, float y, float width, float height, String title) {
        canvas.drawRect(x, y, x + width, y + height, panel);
        canvas.drawRect(x, y, x + width, y + height, border);
        text.setTextSize(15f);
        canvas.drawText(title, x + 12f, y + 24f, text);
        canvas.drawRect(x, y + 31f, x + width, y + 33f, border);
    }

    private void drawBottomControl(
            Canvas canvas,
            float x,
            float y,
            float width,
            float height,
            String label,
            Action action
    ) {
        canvas.drawRect(x, y, x + width, y + height, panel);
        canvas.drawRect(x, y, x + width, y + height, border);
        drawCenteredText(canvas, label, x, y + height / 2f + 6f, width);
        addControl(action, x, y, width, height);
    }

    private void drawText(Canvas canvas, String value, float x, float y) {
        text.setTextSize(14f);
        canvas.drawText(value, x, y, text);
    }

    private void drawCenteredText(Canvas canvas, String value, float x, float y, float width) {
        text.setTextSize(14f);
        canvas.drawText(value, x + Math.max(8f, (width - text.measureText(value)) / 2f), y, text);
    }

    private void addControl(Action action, float x, float y, float width, float height) {
        controls.add(new TouchControl(
                action, 0, null, new RectF(x, y, x + width, y + height), false
        ));
    }

    private void addNumberedControl(
            Action action, int value, float x, float y, float width, float height
    ) {
        controls.add(new TouchControl(
                action, value, null, new RectF(x, y, x + width, y + height), false
        ));
    }

    private void addListControl(
            Action action, int value, float x, float y, float width, float height
    ) {
        controls.add(new TouchControl(
                action, value, null, new RectF(x, y, x + width, y + height), true
        ));
    }

    private void addNamedControl(
            Action action, String name, float x, float y, float width, float height
    ) {
        controls.add(new TouchControl(
                action, 0, name, new RectF(x, y, x + width, y + height), false
        ));
    }

    private enum Action {
        FORMATION,
        TACTICS,
        OPPONENTS,
        STANDINGS,
        RESULTS,
        BUY,
        SELL,
        CASH,
        DECISIONS,
        MENU,
        SAVE,
        NEWS,
        PLAY,
        SELECT_TEAM,
        RETURN,
        SELECT_PLAYER,
        APPLY_TACTIC,
        TRAINING_MINUS,
        TRAINING_PLUS,
        BUY_PLAYER,
        SELL_PLAYER,
        TICKET_MINUS,
        TICKET_PLUS,
        SEASON_MINUS,
        SEASON_PLUS,
        CONFIRM_YES,
        CONFIRM_NO,
    }

    private static final class TouchControl {
        private final Action action;
        private final int value;
        private final String name;
        private final RectF bounds;
        private final boolean listRow;

        private TouchControl(
                Action action, int value, String name, RectF bounds, boolean listRow
        ) {
            this.action = action;
            this.value = value;
            this.name = name;
            this.bounds = bounds;
            this.listRow = listRow;
        }
    }

    private enum Screen {
        TEAM_SELECT,
        DIALOG,
        HUB,
        FORMATION,
        TACTICS,
        OPPONENTS,
        STANDINGS,
        RESULTS,
        BUY,
        SELL,
        CASH,
        DECISIONS,
        NEWS,
    }

    private enum DialogType {
        NONE,
        SAVE,
        SELL_WARNING,
        ABANDON,
    }

    private static final class MarketRow {
        private final int teamId;
        private final Player player;

        private MarketRow(int teamId, Player player) {
            this.teamId = teamId;
            this.player = player;
        }
    }
}
