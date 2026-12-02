package io.ghx.vpn.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.media.ExifInterface;
import android.net.Uri;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** App-private normalized image only. No storage permission, system-wallpaper or core operations. */
public final class WallpaperStore {
    public static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    // A slow document provider must not stall rendering of the existing wallpaper.
    public static final ExecutorService IMPORTS = Executors.newSingleThreadExecutor();
    private static final Object LOCK = new Object();
    private static Bitmap cached;
    private static String cachedKey;
    private static boolean importsInitialized;
    private static File importFile(Context c) throws IOException {
        synchronized (LOCK) {
            if (!importsInitialized) {
                // First import in this process: only our orphaned private copies from a killed process.
                File[] old = c.getCacheDir().listFiles();
                if (old != null) for (File file : old) {
                    String name = file.getName();
                    if (name.startsWith("wallpaper-import-") && name.endsWith(".image") && file.isFile()) file.delete();
                }
                importsInitialized = true;
            }
            return File.createTempFile("wallpaper-import-", ".image", c.getCacheDir());
        }
    }
    private WallpaperStore() { }
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("litlink_backdrop", Context.MODE_PRIVATE); }
    private static File image(Context c) { return new File(c.getFilesDir(), "appearance-wallpaper.png"); }
    public static boolean aero(Context c) { return prefs(c).getBoolean("aero", true); }
    public static void aero(Context c, boolean value) { prefs(c).edit().putBoolean("aero", value).apply(); }
    // Old blur preferences are intentionally ignored; no automatic image or data migration.
    public static int transparency(Context c) { return WallpaperPolicy.transparency(prefs(c).getInt("transparency", 35)); }
    public static void transparency(Context c, int value) { prefs(c).edit().putInt("transparency", WallpaperPolicy.transparency(value)).apply(); }
    public static boolean custom(Context c) { return prefs(c).getBoolean("custom", false) && image(c).isFile(); }
    public static String signature(Context c) { return aero(c) + ":" + transparency(c) + ":" + custom(c) + ":" + prefs(c).getLong("revision", 0); }
    public static void reset(Context c) {
        synchronized (LOCK) {
            // Only the app's normalized copy; never the user's original selected image.
            new AtomicFile(image(c)).delete();
            prefs(c).edit().putBoolean("custom", false).putLong("revision", System.nanoTime()).apply();
            cachedKey = null; cached = null;
        }
    }
    public static final class ImportRequest {
        private final android.os.CancellationSignal signal = new android.os.CancellationSignal();
        private volatile android.content.res.AssetFileDescriptor descriptor;
        private volatile InputStream input;
        private volatile boolean cancelled;
        public void cancel() {
            boolean first = !cancelled; cancelled = true;
            // Closing a remote provider may block: never do that on the UI thread.
            if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                if (first) { Thread close = new Thread(new Runnable() {
                    @Override public void run() { closeResources(); }
                }, "wallpaper-cancel"); close.setDaemon(true); close.start(); }
            } else closeResources();
        }
        private void closeResources() {
            try { if (input != null) input.close(); } catch (IOException | RuntimeException ignored) { }
            try { if (descriptor != null) descriptor.close(); } catch (IOException | RuntimeException ignored) { }
            try { signal.cancel(); } catch (RuntimeException ignored) { }
        }
        public void check() throws IOException {
            if (cancelled || Thread.currentThread().isInterrupted()) throw new IOException("图片读取已取消或超时");
        }
        InputStream open(Context c, Uri uri) throws IOException {
            check(); descriptor = c.getContentResolver().openAssetFileDescriptor(uri, "r", signal);
            check(); if (descriptor == null) throw new IOException("无法打开图片");
            input = descriptor.createInputStream(); check(); return input;
        }
    }
    public static void importImage(Context context, Uri uri, final ImportRequest request) throws Exception {
        if (uri == null || !"content".equals(uri.getScheme())) throw new IOException("请选择系统文件选择器中的图片");
        Context c = context.getApplicationContext();
        File source = importFile(c);
        Bitmap decoded = null;
        java.util.concurrent.ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
        timer.schedule(new Runnable() { @Override public void run() { request.cancel(); } }, 45, java.util.concurrent.TimeUnit.SECONDS);
        try {
            long size = 0, deadline = System.nanoTime() + 45000000000L;
            try (InputStream in = request.open(c, uri); FileOutputStream out = new FileOutputStream(source)) {
                if (in == null) throw new IOException("无法打开图片");
                byte[] buffer = new byte[16384]; int n;
                while ((n = in.read(buffer)) != -1) {
                    if (Thread.currentThread().isInterrupted() || System.nanoTime() > deadline) throw new IOException("图片读取已取消或超时");
                    request.check();
                    size += n; if (size > WallpaperPolicy.MAX_BYTES) throw new IOException("图片超过 24 MiB，请选择较小的图片");
                    out.write(buffer, 0, n);
                }
            }
            request.check();
            BitmapFactory.Options bounds = new BitmapFactory.Options(); bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(source.getAbsolutePath(), bounds);
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = WallpaperPolicy.sample(bounds.outWidth, bounds.outHeight, WallpaperPolicy.MAX_EDGE);
            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
            decoded = BitmapFactory.decodeFile(source.getAbsolutePath(), options);
            if (decoded == null) throw new IOException("图片无法解码，请使用 JPG / PNG / WebP");
            int orientation = 1;
            try (FileInputStream in = new FileInputStream(source)) { orientation = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1); }
            catch (IOException ignored) { }
            Matrix transform = new Matrix();
            switch (orientation) {
                case 2: transform.setScale(-1, 1); break;
                case 3: transform.setRotate(180); break;
                case 4: transform.setScale(1, -1); break;
                case 5: transform.setRotate(90); transform.postScale(-1, 1); break;
                case 6: transform.setRotate(90); break;
                case 7: transform.setRotate(-90); transform.postScale(-1, 1); break;
                case 8: transform.setRotate(-90); break;
            }
            if (!transform.isIdentity()) {
                Bitmap rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.getWidth(), decoded.getHeight(), transform, true);
                if (rotated != decoded) { decoded.recycle(); decoded = rotated; }
            }
            request.check();
            synchronized (LOCK) {
                AtomicFile target = new AtomicFile(image(c)); FileOutputStream out = null;
                try {
                    out = target.startWrite();
                    if (!decoded.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IOException("图片保存失败");
                    request.check();
                    target.finishWrite(out); out = null;
                    prefs(c).edit().putBoolean("custom", true).putLong("revision", System.nanoTime()).apply();
                    cachedKey = null; cached = null;
                } finally { if (out != null) target.failWrite(out); }
            }
        } finally { timer.shutdownNow(); request.cancel(); if (decoded != null) decoded.recycle(); source.delete(); }
    }
    public static final class Backdrops {
        public final Bitmap sharp;
        Backdrops(Bitmap sharp) { this.sharp=sharp; }
    }
    public static Backdrops layers(Context c, boolean dark, int accent) {
        return new Backdrops(backdrop(c,dark,accent));
    }
    public static Bitmap backdrop(Context c, boolean dark, int accent) {
        synchronized (LOCK) {
            if (prefs(c).getBoolean("custom", false)) {
                try (FileInputStream recovered = new AtomicFile(image(c)).openRead()) { /* Recover an interrupted atomic save. */ }
                catch (IOException ignored) { }
            }
            // Transparency/card style do not alter pixels or require another decode.
            String key = custom(c) + ":" + prefs(c).getLong("revision", 0) + ":" + dark + ":" + accent;
            if (key.equals(cachedKey) && cached != null) return cached;
            Bitmap bitmap = null;
            if (custom(c)) {
                try {
                    BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
                    BitmapFactory.decodeFile(image(c).getAbsolutePath(), o);
                    o.inSampleSize = WallpaperPolicy.sample(o.outWidth, o.outHeight, WallpaperPolicy.MAX_EDGE);
                    o.inJustDecodeBounds = false; o.inMutable = true; o.inPreferredConfig = Bitmap.Config.ARGB_8888;
                    bitmap = BitmapFactory.decodeFile(image(c).getAbsolutePath(), o);
                } catch (RuntimeException ignored) { }
            }
            if (bitmap == null) {
                bitmap = Bitmap.createBitmap(480, 720, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bitmap); Paint paint = new Paint(3);
                int base = dark ? 0xff07131f : 0xffdfedf7;
                paint.setShader(new LinearGradient(0, 0, 480, 720,
                        new int[]{ColorMath.blend(base, accent, dark ? .25f : .18f), base, ColorMath.blend(base, 0xff218b98, dark ? .35f : .18f)}, null, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, 480, 720, paint); paint.setShader(null);
                paint.setShader(new android.graphics.RadialGradient(430, 140, 310, new int[]{dark ? 0xff277eaa : 0xff83c6e2, 0x00277eaa}, null, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, 480, 720, paint);
                paint.setShader(new android.graphics.RadialGradient(50, 620, 360, new int[]{dark ? 0xff145665 : 0xffb0e4de, 0x00145665}, null, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, 480, 720, paint); paint.setShader(null);
                android.graphics.Path ribbon = new android.graphics.Path();
                ribbon.moveTo(-100, 500); ribbon.cubicTo(140, 130, 310, 600, 570, 100);
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(75);
                paint.setColor(dark ? 0x103fd3e8 : 0x45ffffff); canvas.drawPath(ribbon, paint);
                paint.setStrokeWidth(1.5f); paint.setColor(dark ? 0x245bd8f5 : 0x65ffffff); canvas.drawPath(ribbon, paint);
            }
            cachedKey = key; cached = bitmap; return bitmap;
        }
    }
}
