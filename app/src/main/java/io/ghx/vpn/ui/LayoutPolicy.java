package io.ghx.vpn.ui;

/** Pure width policy: uses the actual content viewport, including split-screen resizing. */
public final class LayoutPolicy {
    private LayoutPolicy() { }
    public static int railWidth(int windowDp) { return windowDp >= 600 ? 76 : 64; }
    public static int columns(int widthDp, float fontScale, int minimumDp, int maximum) {
        float scale = Math.max(1f, Math.min(2f, fontScale));
        int min = Math.max(120, Math.round(minimumDp * scale));
        return Math.max(1, Math.min(maximum, (Math.max(0, widthDp) + 12) / (min + 12)));
    }
    public static int contentLimit(boolean primary) { return primary ? 1240 : 860; }
}
