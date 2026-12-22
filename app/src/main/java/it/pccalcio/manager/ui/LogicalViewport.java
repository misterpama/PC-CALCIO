package it.pccalcio.manager.ui;

import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RectF;

public final class LogicalViewport {
    public static final int LOGICAL_WIDTH = 640;
    public static final int LOGICAL_HEIGHT = 480;

    private final RectF bounds = new RectF();
    private final Matrix toScreen = new Matrix();
    private final Matrix toLogical = new Matrix();
    private LogicalLayout layout;

    public void layout(int width, int height, Rect safeInsets) {
        layout = LogicalLayout.fit(
                width,
                height,
                safeInsets.left,
                safeInsets.top,
                safeInsets.right,
                safeInsets.bottom
        );
        bounds.set(
                layout.left,
                layout.top,
                layout.left + layout.width,
                layout.top + layout.height
        );

        toScreen.reset();
        toScreen.postScale(layout.scale, layout.scale);
        toScreen.postTranslate(bounds.left, bounds.top);
        toScreen.invert(toLogical);
    }

    public float scale() {
        return layout == null ? 0f : layout.scale;
    }

    public RectF bounds() {
        return bounds;
    }

    public Matrix toScreen() {
        return toScreen;
    }

    public Matrix toLogical() {
        return toLogical;
    }

    public RectF expandedTouchRect(RectF logicalRect, float minimumTouchDp) {
        if (layout == null) {
            return new RectF(logicalRect);
        }
        float minimumLogical = layout.minimumLogicalTouchSize(minimumTouchDp);
        float halfExtraWidth = Math.max(0f, minimumLogical - logicalRect.width()) / 2f;
        float halfExtraHeight = Math.max(0f, minimumLogical - logicalRect.height()) / 2f;
        RectF expanded = new RectF(
                logicalRect.left - halfExtraWidth,
                logicalRect.top - halfExtraHeight,
                logicalRect.right + halfExtraWidth,
                logicalRect.bottom + halfExtraHeight
        );
        expanded.intersect(0f, 0f, LOGICAL_WIDTH, LOGICAL_HEIGHT);
        return expanded;
    }
}
