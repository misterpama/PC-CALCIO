package it.pccalcio.manager.ui;

public final class LogicalLayout {
    public static final int LOGICAL_WIDTH = 640;
    public static final int LOGICAL_HEIGHT = 480;

    public final float left;
    public final float top;
    public final float width;
    public final float height;
    public final float scale;

    private LogicalLayout(float left, float top, float width, float height, float scale) {
        this.left = left;
        this.top = top;
        this.width = width;
        this.height = height;
        this.scale = scale;
    }

    public static LogicalLayout fit(
            int screenWidth,
            int screenHeight,
            int insetLeft,
            int insetTop,
            int insetRight,
            int insetBottom
    ) {
        if (screenWidth <= 0 || screenHeight <= 0) {
            throw new IllegalArgumentException("Screen dimensions must be positive");
        }
        int safeLeft = Math.max(0, insetLeft);
        int safeTop = Math.max(0, insetTop);
        int safeRight = Math.max(safeLeft, screenWidth - Math.max(0, insetRight));
        int safeBottom = Math.max(safeTop, screenHeight - Math.max(0, insetBottom));
        int safeWidth = Math.max(1, safeRight - safeLeft);
        int safeHeight = Math.max(1, safeBottom - safeTop);
        float scale = Math.min(
                safeWidth / (float) LOGICAL_WIDTH,
                safeHeight / (float) LOGICAL_HEIGHT
        );
        float contentWidth = LOGICAL_WIDTH * scale;
        float contentHeight = LOGICAL_HEIGHT * scale;
        float left = safeLeft + (safeWidth - contentWidth) / 2f;
        float top = safeTop + (safeHeight - contentHeight) / 2f;
        return new LogicalLayout(left, top, contentWidth, contentHeight, scale);
    }

    public float minimumLogicalTouchSize(float minimumTouchPixels) {
        return minimumTouchPixels / Math.max(scale, 0.001f);
    }
}
