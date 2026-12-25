package it.pccalcio.manager.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Bundle;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

public final class VisualAssetsCheck extends Instrumentation {
    private String gameplay;
    private boolean captureScreens;

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        gameplay = arguments.getString("gameplay", "");
        captureScreens = "true".equals(arguments.getString("captureScreens"));
        start();
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            ManagerVisualAssets assets = new ManagerVisualAssets(getTargetContext().getAssets());
            checkImages(assets);
            JSONArray samples = assets.layout("typography.layout").getJSONArray("textSamples");
            for (int i = 0; i < samples.length(); i++) {
                checkText(assets, samples.getJSONObject(i));
            }
            String check = switch (gameplay) {
                case "true" -> {
                    new ManagerTouchCheck(this, captureScreens).run();
                    yield "; live touch, tactics, purchase, sale listing, credit, and match report";
                }
                case "reload" -> {
                    new ManagerTouchCheck(this, captureScreens).reload();
                    yield "; cold launch, archive metadata, two-manager handoff, and home ticket prices";
                }
                case "finale" -> {
                    new ManagerTouchCheck(this, captureScreens).finale(true);
                    yield "; managed playoff, final standings, and next-season rollover";
                }
                case "winner" -> {
                    new ManagerTouchCheck(this, captureScreens).finale(false);
                    yield "; cancel and confirm lineup preflight, and outright playoff winner";
                }
                case "away-playoff" -> {
                    new ManagerTouchCheck(this, captureScreens).awayPlayoff();
                    yield "; away-only playoff kickoff and exact neutral report figures";
                }
                case "notices" -> {
                    new ManagerTouchCheck(this, captureScreens).notices();
                    yield "; television and lineup notices after a live match";
                }
                case "sale-bid" -> {
                    new ManagerTouchCheck(this, captureScreens).saleBid();
                    yield "; accept and refuse the same live bid from a prepared archive";
                }
                case "regular-report" -> {
                    ManagerTouchCheck touch = new ManagerTouchCheck(this, captureScreens);
                    touch.newsCopy();
                    touch.regularReport();
                    yield "; Brescia–Juventus 3–3, venue figures, and both injury contexts before and after reload";
                }
                case "regular-finale" -> {
                    new ManagerTouchCheck(this, captureScreens).regularFinale();
                    yield "; outright Juventus title, podium, final standings and rollover from day 34";
                }
                case "career-start" -> {
                    new ManagerTouchCheck(this, captureScreens).newCareer(373, false);
                    yield "; fresh live career through matchday 17 and saved checkpoint";
                }
                case "career-resume" -> {
                    new ManagerTouchCheck(this, captureScreens).resumeCareer();
                    yield "; cold reload, live end of a complete single-manager season, and rollover";
                }
                case "career-shared" -> {
                    new ManagerTouchCheck(this, captureScreens).newCareer(418, true);
                    yield "; fresh two-manager career, shared fixtures, managed playoff, and rollover";
                }
                default -> "";
            };
            result.putString("stream", "\nOK: pitch, 22 markers, 18 badges, 9 hub tiles, and "
                    + samples.length() + " font-fit samples" + check + "\n");
            finish(Activity.RESULT_OK, result);
        } catch (Exception | AssertionError e) {
            result.putString("stream", "\nManager check failed: " + android.util.Log.getStackTraceString(e) + "\n");
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private static void checkImages(ManagerVisualAssets assets) throws JSONException {
        Bitmap pitch = assets.image("tattiche.pitch");
        require(pitch.getWidth() == 302 && pitch.getHeight() == 182, "Pitch bounds");
        for (int i = 1; i <= 11; i++) {
            String suffix = String.format(Locale.ROOT, "%02d", i);
            Bitmap defense = assets.image("tattiche.marker.defense." + suffix);
            Bitmap attack = assets.image("tattiche.marker.attack." + suffix);
            require(defense.getWidth() == 20 && defense.getHeight() == 20, "Defense bounds");
            require(attack.getWidth() == 16 && attack.getHeight() == 19, "Attack bounds");
        }
        for (int i = 0; i < 18; i++) {
            String id = String.format(Locale.ROOT, "club.badge.%02d", i);
            Bitmap badge = assets.image(id);
            require(badge.getWidth() == 48 && badge.getHeight() == (i == 3 ? 65 : 64),
                    "Badge bounds: " + id);
        }
        JSONObject hubTiles = assets.layout("hub.layout").getJSONObject("rectangles");
        var keys = hubTiles.keys();
        while (keys.hasNext()) {
            String id = keys.next();
            JSONArray bounds = hubTiles.getJSONArray(id);
            Bitmap tile = assets.image(id);
            require(tile.getWidth() == bounds.getInt(2) && tile.getHeight() == bounds.getInt(3),
                    "Hub tile bounds: " + id);
        }
    }

    private static void checkText(ManagerVisualAssets assets, JSONObject sample) throws Exception {
        String text = sample.getString("text");
        JSONArray original = sample.getJSONArray("inkBounds");
        ManagerMetricFont font = assets.font(sample.getString("font"));
        int width = original.getInt(2);
        int height = original.getInt(3);
        Bitmap bitmap = Bitmap.createBitmap(width + 16, 64, Bitmap.Config.ARGB_8888);
        try {
            font.draw(new Canvas(bitmap), text, 4, 32, Color.WHITE);
            Rect ink = inkBounds(bitmap);
            require(Math.abs(ink.width() - width) <= 2 && Math.abs(ink.height() - height) <= 1,
                    text + ": expected " + width + "x" + height + ", got "
                            + ink.width() + "x" + ink.height());
            require(Math.abs(ink.bottom - 32) <= 1, text + " baseline: " + ink.bottom);
            require(font.advance(text) >= width - 2 && font.advance(text) <= width + 5,
                    text + " advance: " + font.advance(text));
        } finally {
            bitmap.recycle();
        }
    }

    private static Rect inkBounds(Bitmap bitmap) {
        Rect bounds = new Rect();
        for (int y = 0; y < bitmap.getHeight(); y++) {
            for (int x = 0; x < bitmap.getWidth(); x++) {
                if (Color.alpha(bitmap.getPixel(x, y)) >= 64) {
                    bounds.union(x, y, x + 1, y + 1);
                }
            }
        }
        return bounds;
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
