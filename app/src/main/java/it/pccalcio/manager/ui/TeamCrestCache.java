package it.pccalcio.manager.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public final class TeamCrestCache {
    private final Context context;
    private final Map<Integer, Bitmap> cache = new HashMap<>();

    public TeamCrestCache(Context context) {
        this.context = context.getApplicationContext();
    }

    public Bitmap get(int teamId) {
        Bitmap cached = cache.get(teamId);
        if (cached != null) {
            return cached;
        }
        String name = String.format(
                Locale.ROOT, "crests/team-%02d.png", teamId
        );
        try (InputStream input = context.getAssets().open(name)) {
            Bitmap bitmap = BitmapFactory.decodeStream(input);
            if (bitmap != null) {
                cache.put(teamId, bitmap);
            }
            return bitmap;
        } catch (IOException ignored) {
            return null;
        }
    }
}
