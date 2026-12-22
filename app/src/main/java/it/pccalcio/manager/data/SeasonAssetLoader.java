package it.pccalcio.manager.data;

import android.content.res.AssetManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import it.pccalcio.manager.engine.CareerState;
import it.pccalcio.manager.engine.Fixture;
import it.pccalcio.manager.engine.Player;
import it.pccalcio.manager.engine.Team;

public final class SeasonAssetLoader {
    private SeasonAssetLoader() {
    }

    public static CareerState load199495(AssetManager assets) throws IOException, JSONException {
        return parseState(new JSONObject(readText(assets.open("seasons/1994-95.json"))));
    }

    public static CareerState parseState(JSONObject root) throws JSONException {
        CareerState state = new CareerState();
        state.roundIndex = root.getInt("roundIndex");
        state.managedTeamId = root.getInt("managedTeamId");
        state.randomSeed = root.getLong("randomSeed");

        JSONArray teamsJson = root.getJSONArray("teams");
        for (int teamIndex = 0; teamIndex < teamsJson.length(); teamIndex++) {
            JSONObject teamJson = teamsJson.getJSONObject(teamIndex);
            Team team = new Team(teamJson.getInt("id"), teamJson.getString("name"));
            team.stadiumName = teamJson.optString("stadiumName");
            team.stadiumCapacity = teamJson.optInt("stadiumCapacity");
            team.abbreviation = teamJson.optString("abbreviation");
            team.rank = teamJson.optInt("rank");
            team.previousRank = teamJson.optInt("previousRank");
            team.managed = teamJson.optBoolean("managed");
            team.cash = teamJson.optDouble("cash");
            team.previousCash = teamJson.optDouble("previousCash", team.cash);
            team.clubValue = teamJson.optDouble("clubValue");
            team.credit = teamJson.optDouble("credit");
            team.previousCredit = teamJson.optDouble("previousCredit", team.credit);
            team.winBonus = teamJson.optDouble("winBonus");
            team.drawBonus = teamJson.optDouble("drawBonus");
            team.transferIncome = teamJson.optDouble("transferIncome");
            team.transferExpense = teamJson.optDouble("transferExpense");
            team.ticketPrice = teamJson.optDouble("ticketPrice");
            team.seasonTicketPrice = teamJson.optDouble("seasonTicketPrice");
            team.repaymentWeeks = teamJson.optInt("repaymentWeeks");
            team.roundBonusRound = teamJson.optInt("roundBonusRound");
            team.trainingFocus = readIntArray(teamJson.getJSONArray("trainingFocus"));
            team.tactic = readIntArray(teamJson.getJSONArray("tactic"));
            JSONArray playersJson = teamJson.getJSONArray("players");
            for (int playerIndex = 0; playerIndex < playersJson.length(); playerIndex++) {
                JSONObject playerJson = playersJson.getJSONObject(playerIndex);
                team.players.add(new Player(
                        playerJson.getInt("id"),
                        playerJson.getString("fullName"),
                        playerJson.optString("surname"),
                        playerJson.optInt("role"),
                        playerJson.optInt("nationality"),
                        playerJson.optInt("ownerTeamId"),
                        playerJson.optInt("basePosition"),
                        playerJson.optInt("position"),
                        playerJson.optInt("availability"),
                        playerJson.optInt("unavailableFromRound"),
                        playerJson.optInt("unavailableDuration"),
                        playerJson.optInt("disciplinePoints"),
                        playerJson.optDouble("value"),
                        readIntArray(playerJson.getJSONArray("attributes"))
                ));
            }
            state.teams.add(team);
        }

        JSONArray fixturesJson = root.getJSONArray("fixtures");
        for (int fixtureIndex = 0; fixtureIndex < fixturesJson.length(); fixtureIndex++) {
            JSONObject fixtureJson = fixturesJson.getJSONObject(fixtureIndex);
            Fixture fixture = new Fixture(
                    fixtureJson.getInt("index"),
                    fixtureJson.getInt("round"),
                    fixtureJson.getInt("fixture"),
                    fixtureJson.getInt("teamA"),
                    fixtureJson.getInt("teamB")
            );
            if (!fixtureJson.isNull("scoreA")) {
                fixture.scoreA = fixtureJson.getInt("scoreA");
            }
            if (!fixtureJson.isNull("scoreB")) {
                fixture.scoreB = fixtureJson.getInt("scoreB");
            }
            state.fixtures.add(fixture);
        }
        return state;
    }

    public static Map<String, int[]> loadTacticPresets(AssetManager assets)
            throws IOException, JSONException {
        JSONObject root = new JSONObject(readText(assets.open("tactics/presets.json")));
        JSONObject presets = root.getJSONObject("presets");
        JSONArray names = presets.names();
        Map<String, int[]> result = new LinkedHashMap<>();
        if (names == null) {
            return result;
        }
        for (int index = 0; index < names.length(); index++) {
            String name = names.getString(index);
            result.put(name, readIntArray(presets.getJSONArray(name)));
        }
        return result;
    }

    private static int[] readIntArray(JSONArray values) throws JSONException {
        int[] result = new int[values.length()];
        for (int index = 0; index < values.length(); index++) {
            result[index] = values.getInt(index);
        }
        return result;
    }

    private static String readText(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int length;
        while ((length = input.read(buffer)) >= 0) {
            output.write(buffer, 0, length);
        }
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }
}
