import it.pccalcio.manager.ui.LogicalLayout;

public final class android_layout_test {
    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) {
        LogicalLayout phone = LogicalLayout.fit(2400, 1080, 0, 0, 0, 0);
        check(Math.abs(phone.width / phone.height - 4f / 3f) < 0.0001f,
                "Viewport must preserve 4:3");
        check(Math.abs(phone.height - 1080f) < 0.001f,
                "A wide phone should use full height with side margins");
        check(phone.left > 0f, "A wide phone must be letterboxed on the sides");

        LogicalLayout cutout = LogicalLayout.fit(2400, 1080, 120, 0, 120, 0);
        check(Math.abs(cutout.width / cutout.height - 4f / 3f) < 0.0001f,
                "Cutout-safe viewport must preserve 4:3");
        check(cutout.left >= 120f, "Viewport must respect the left cutout");
        check(cutout.left + cutout.width <= 2280f + 0.001f,
                "Viewport must respect the right cutout");
        check(cutout.minimumLogicalTouchSize(144f) >= 64f,
                "Small logical controls must be expandable for touch");
    }
}
