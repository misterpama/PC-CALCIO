package it.pccalcio.manager.ui;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

final class ManagerVisualAssets {
    private record Entry(String type, String path) {}

    private final AssetManager assets;
    private final Map<String, Entry> entries = new HashMap<>();
    private final Map<String, Bitmap> images = new HashMap<>();
    private final Map<String, ManagerMetricFont> fonts = new HashMap<>();

    ManagerVisualAssets(AssetManager assets) {
        this.assets = assets;
        try {
            JSONObject manifest = readJson("visual/manifest.json");
            JSONArray resources = manifest.getJSONArray("resources");
            for (int i = 0; i < resources.length(); i++) {
                JSONObject resource = resources.getJSONObject(i);
                if ("recreated".equals(resource.getString("status"))) {
                    String id = resource.getString("id");
                    Entry old = entries.put(id, new Entry(
                            resource.getString("type"), resource.getString("recreatedPath")));
                    if (old != null) {
                        throw new IllegalStateException("Duplicate visual resource: " + id);
                    }
                }
            }
        } catch (IOException | JSONException e) {
            throw new IllegalStateException("Unable to load Manager visual manifest", e);
        }
    }

    boolean hasImage(String id) {
        Entry entry = entries.get(id);
        return entry != null && "image".equals(entry.type());
    }

    Bitmap image(String id) {
        Entry entry = requireEntry(id, "image");
        return images.computeIfAbsent(id, key -> {
            try (InputStream input = assets.open(entry.path())) {
                Bitmap image = BitmapFactory.decodeStream(input);
                if (image == null) {
                    throw new IllegalStateException("Unable to decode visual resource: " + key);
                }
                return image;
            } catch (IOException e) {
                throw new IllegalStateException("Unable to open visual resource: " + key, e);
            }
        });
    }

    JSONObject layout(String id) {
        Entry entry = requireEntry(id, "layout");
        try {
            return readJson(entry.path());
        } catch (IOException | JSONException e) {
            throw new IllegalStateException("Unable to read visual layout: " + id, e);
        }
    }

    ManagerMetricFont font(String id) {
        Entry entry = requireEntry(id, "font");
        return fonts.computeIfAbsent(id, key -> {
            try {
                JSONObject profile = readJson(entry.path());
                String family = profile.getString("family");
                int weight = profile.getInt("weight");
                Typeface face = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                        ? Typeface.create(Typeface.create(family, Typeface.NORMAL), weight, false)
                        : Typeface.create(family, weight >= 600 ? Typeface.BOLD : Typeface.NORMAL);
                return new ManagerMetricFont(face, profile.getJSONObject("metrics"),
                        profile.getInt("spaceAdvance"));
            } catch (IOException | JSONException e) {
                throw new IllegalStateException("Unable to read font profile: " + key, e);
            }
        });
    }

    private Entry requireEntry(String id, String type) {
        Entry entry = entries.get(id);
        if (entry == null || !type.equals(entry.type())) {
            throw new IllegalArgumentException("Unknown " + type + " resource: " + id);
        }
        return entry;
    }

    private JSONObject readJson(String path) throws IOException, JSONException {
        try (InputStream input = assets.open(path)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }
            return new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8));
        }
    }
}
