package io.ghx.vpn.ui;

/** Bounded local-image decode / blur policy, independent of Android and VPN state. */
public final class WallpaperPolicy {
    public static final long MAX_BYTES = 24L * 1024 * 1024;
    public static final int MAX_EDGE = 1600;
    private WallpaperPolicy() { }
    public static int blur(int value) { return Math.max(0, Math.min(30, value)); }
    public static void dimensions(int width, int height) {
        if (width <= 0 || height <= 0 || width > 40000 || height > 40000
                || (long) width * height > 120000000L) throw new IllegalArgumentException("图片尺寸无效或过大");
    }
    public static int sample(int width, int height, int edge) {
        dimensions(width, height); int sample = 1;
        while ((long) Math.max(width, height) > (long) Math.max(64, edge) * sample) sample *= 2;
        return sample;
    }
    /** Three-pass box blur on a small backdrop, never on text or controls. */
    public static void soften(int[] pixels, int width, int height, int radius) {
        if (width <= 0 || height <= 0 || (long) width * height != pixels.length)
            throw new IllegalArgumentException("Invalid pixels");
        radius = blur(radius); if (radius == 0) return;
        int[] temp = new int[pixels.length];
        for (int pass = 0; pass < 3; pass++) {
            axis(pixels, temp, width, height, radius, true);
            axis(temp, pixels, width, height, radius, false);
        }
    }
    private static void axis(int[] in, int[] out, int width, int height, int r, boolean horizontal) {
        int lines = horizontal ? height : width, length = horizontal ? width : height, size = 2 * r + 1;
        for (int line = 0; line < lines; line++) {
            int red = 0, green = 0, blue = 0;
            for (int k = -r; k <= r; k++) {
                int c = in[index(line, clamp(k, length), width, horizontal)];
                red += (c >> 16) & 255; green += (c >> 8) & 255; blue += c & 255;
            }
            for (int i = 0; i < length; i++) {
                out[index(line, i, width, horizontal)] = 0xff000000 | (red / size << 16) | (green / size << 8) | blue / size;
                int a = in[index(line, clamp(i - r, length), width, horizontal)];
                int b = in[index(line, clamp(i + r + 1, length), width, horizontal)];
                red += ((b >> 16) & 255) - ((a >> 16) & 255);
                green += ((b >> 8) & 255) - ((a >> 8) & 255); blue += (b & 255) - (a & 255);
            }
        }
    }
    private static int clamp(int n, int length) { return Math.max(0, Math.min(length - 1, n)); }
    private static int index(int line, int pos, int width, boolean horizontal) { return horizontal ? line * width + pos : pos * width + line; }
}
