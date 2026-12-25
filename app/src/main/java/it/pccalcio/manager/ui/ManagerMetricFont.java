package it.pccalcio.manager.ui;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

final class ManagerMetricFont {
    private record Metrics(int left, int rise, int width, int height, int advance) {}

    private final Map<Integer, Metrics> metrics = new HashMap<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Rect ink = new Rect();
    private final int spaceAdvance;

    ManagerMetricFont(Typeface face, JSONObject profile, int spaceAdvance) throws JSONException {
        this.spaceAdvance = spaceAdvance;
        paint.setTypeface(face);
        // Measure the platform outline at a larger size before fitting logical-pixel bounds.
        paint.setTextSize(64f);
        Iterator<String> keys = profile.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            JSONArray values = profile.getJSONArray(key);
            metrics.put(Integer.parseInt(key), new Metrics(
                    values.getInt(0), values.getInt(1), values.getInt(2),
                    values.getInt(3), values.getInt(4)));
        }
    }

    float advance(String text) {
        return drawOrMeasure(null, text, 0, 0);
    }

    void draw(Canvas canvas, String text, float x, float baseline, int color) {
        paint.setColor(color);
        drawOrMeasure(canvas, text, x, baseline);
    }

    private float drawOrMeasure(Canvas canvas, String text, float x, float baseline) {
        float cursor = x;
        for (int i = 0; i < text.length();) {
            int code = text.codePointAt(i);
            i += Character.charCount(code);
            if (code == ' ') {
                cursor += spaceAdvance;
                continue;
            }
            String glyph = new String(Character.toChars(code));
            Metrics exact = code < 128 ? metrics.get(code) : null;
            paint.getTextBounds(glyph, 0, glyph.length(), ink);
            Metrics target = exact != null ? exact : fallback(glyph);
            if (canvas != null && !ink.isEmpty() && target.width() > 0 && target.height() > 0) {
                float sx = (float) target.width() / ink.width();
                float sy = (float) target.height() / ink.height();
                int saved = canvas.save();
                canvas.translate(cursor + target.left(), baseline - target.rise());
                canvas.scale(sx, sy);
                canvas.drawText(glyph, -ink.left, -ink.top, paint);
                canvas.restoreToCount(saved);
            }
            cursor += target.advance();
        }
        return cursor - x;
    }

    private Metrics fallback(String glyph) {
        Metrics cap = metrics.get((int) 'A');
        float scale = (cap == null ? 9f : cap.height()) /
                (paint.getFontMetrics().descent - paint.getFontMetrics().ascent);
        return new Metrics(Math.round(ink.left * scale), Math.round(-ink.top * scale),
                Math.round(ink.width() * scale), Math.round(ink.height() * scale),
                Math.max(1, Math.round(paint.measureText(glyph) * scale)));
    }
}
