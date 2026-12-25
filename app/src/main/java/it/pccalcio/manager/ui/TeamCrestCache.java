package it.pccalcio.manager.ui;

import android.content.Context;
import android.graphics.Bitmap;

import java.util.Locale;

public final class TeamCrestCache {
    private final ManagerVisualAssets visuals;

    public TeamCrestCache(Context context) {
        visuals = new ManagerVisualAssets(context.getAssets());
    }

    public Bitmap get(int teamId) {
        String id = String.format(Locale.ROOT, "club.badge.%02d", teamId);
        return visuals.hasImage(id) ? visuals.image(id) : null;
    }
}
