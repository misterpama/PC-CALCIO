package it.pccalcio.manager.data;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import it.pccalcio.manager.engine.CareerState;
import it.pccalcio.manager.engine.Fixture;
import it.pccalcio.manager.engine.Player;
import it.pccalcio.manager.engine.Team;

public final class CareerRepository {
    private static final String SAVE_FILE = "career-slot-0.json";
    private static final String SAVE_TEMP_FILE = "career-slot-0.tmp";

    private final Context context;

    public CareerRepository(Context context) {
        this.context = context.getApplicationContext();
    }

    public void save(CareerState state) throws IOException, JSONException {
        byte[] serialized = serialize(state).toString(0).getBytes(StandardCharsets.UTF_8);
        try (FileOutputStream output = context.openFileOutput(
                SAVE_TEMP_FILE, Context.MODE_PRIVATE
        )) {
            output.write(serialized);
            output.flush();
            output.getFD().sync();
        }
        Path temporary = context.getFileStreamPath(SAVE_TEMP_FILE).toPath();
        Path target = context.getFileStreamPath(SAVE_FILE).toPath();
        try {
            Files.move(
                    temporary,
                    target,
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE
            );
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public CareerState load() throws IOException, JSONException {
        try (FileInputStream input = context.openFileInput(SAVE_FILE);
             BufferedReader reader = new BufferedReader(
                     new InputStreamReader(input, StandardCharsets.UTF_8)
             )) {
            StringBuilder text = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                text.append(line);
            }
            return SeasonAssetLoader.parseState(new JSONObject(text.toString()));
        }
    }

    public boolean exists() {
        return context.getFileStreamPath(SAVE_FILE).exists();
    }

    public void quarantineCorruptSave() throws IOException {
        java.io.File save = context.getFileStreamPath(SAVE_FILE);
        java.io.File corrupt = context.getFileStreamPath("career-slot-0.corrupt.json");
        if (save.exists()) {
            Files.move(
                    save.toPath(),
                    corrupt.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
            );
        }
    }

    private static JSONObject serialize(CareerState state) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("format", "pc-calcio-android-career");
        root.put("version", 1);
        root.put("season", "1994/95");
        root.put("roundIndex", state.roundIndex);
        root.put("managedTeamId", state.managedTeamId);
        root.put("randomSeed", state.randomSeed);
        JSONArray teams = new JSONArray();
        for (Team team : state.teams) {
            JSONObject teamJson = new JSONObject();
            teamJson.put("id", team.id);
            teamJson.put("name", team.name);
            teamJson.put("stadiumName", team.stadiumName);
            teamJson.put("stadiumCapacity", team.stadiumCapacity);
            teamJson.put("abbreviation", team.abbreviation);
            teamJson.put("rank", team.rank);
            teamJson.put("previousRank", team.previousRank);
            teamJson.put("managed", team.managed);
            teamJson.put("cash", team.cash);
            teamJson.put("previousCash", team.previousCash);
            teamJson.put("clubValue", team.clubValue);
            teamJson.put("credit", team.credit);
            teamJson.put("previousCredit", team.previousCredit);
            teamJson.put("winBonus", team.winBonus);
            teamJson.put("drawBonus", team.drawBonus);
            teamJson.put("transferIncome", team.transferIncome);
            teamJson.put("transferExpense", team.transferExpense);
            teamJson.put("ticketPrice", team.ticketPrice);
            teamJson.put("seasonTicketPrice", team.seasonTicketPrice);
            teamJson.put("repaymentWeeks", team.repaymentWeeks);
            teamJson.put("roundBonusRound", team.roundBonusRound);
            teamJson.put("trainingFocus", new JSONArray(team.trainingFocus));
            teamJson.put("tactic", new JSONArray(team.tactic));
            JSONArray players = new JSONArray();
            for (Player player : team.players) {
                JSONObject playerJson = new JSONObject();
                playerJson.put("id", player.id);
                playerJson.put("fullName", player.fullName);
                playerJson.put("surname", player.surname);
                playerJson.put("role", player.role);
                playerJson.put("nationality", player.nationality);
                playerJson.put("ownerTeamId", player.ownerTeamId);
                playerJson.put("basePosition", player.basePosition);
                playerJson.put("position", player.position);
                playerJson.put("availability", player.availability);
                playerJson.put("unavailableFromRound", player.unavailableFromRound);
                playerJson.put("unavailableDuration", player.unavailableDuration);
                playerJson.put("disciplinePoints", player.disciplinePoints);
                playerJson.put("value", player.value);
                playerJson.put("attributes", new JSONArray(player.attributes));
                players.put(playerJson);
            }
            teamJson.put("players", players);
            teams.put(teamJson);
        }
        root.put("teams", teams);
        JSONArray fixtures = new JSONArray();
        for (Fixture fixture : state.fixtures) {
            JSONObject fixtureJson = new JSONObject();
            fixtureJson.put("index", fixture.index);
            fixtureJson.put("round", fixture.round);
            fixtureJson.put("fixture", fixture.fixture);
            fixtureJson.put("teamA", fixture.teamA);
            fixtureJson.put("teamB", fixture.teamB);
            fixtureJson.put("scoreA", fixture.scoreA == null ? JSONObject.NULL : fixture.scoreA);
            fixtureJson.put("scoreB", fixture.scoreB == null ? JSONObject.NULL : fixture.scoreB);
            fixtures.put(fixtureJson);
        }
        root.put("fixtures", fixtures);
        return root;
    }
}
