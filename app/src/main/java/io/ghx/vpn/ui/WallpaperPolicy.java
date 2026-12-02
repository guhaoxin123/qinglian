package io.ghx.vpn.ui;

/** Bounded local-image decode and transparency policy, independent of Android and VPN state. */
public final class WallpaperPolicy {
    public static final long MAX_BYTES = 24L * 1024 * 1024;
    public static final int MAX_EDGE = 1600;
    private WallpaperPolicy() { }
    public static int transparency(int value) { return Math.max(0, Math.min(100, value)); }
    /** 0% transparency keeps the image; 100% reveals only the app's theme background. */
    public static int imageAlpha(int percent) { return ((100 - transparency(percent)) * 255 + 50) / 100; }
    public static void dimensions(int width, int height) {
        if (width <= 0 || height <= 0 || width > 40000 || height > 40000
                || (long) width * height > 120000000L) throw new IllegalArgumentException("图片尺寸无效或过大");
    }
    public static int sample(int width, int height, int edge) {
        dimensions(width, height); int sample = 1;
        while ((long) Math.max(width, height) > (long) Math.max(64, edge) * sample) sample *= 2;
        return sample;
    }
}
