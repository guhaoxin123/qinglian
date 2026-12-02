package io.ghx.vpn.ui;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import io.ghx.vpn.MainActivity;
import io.ghx.vpn.NodesActivity;
import io.ghx.vpn.SubsActivity;
import io.ghx.vpn.SettingsActivity;
import java.lang.ref.WeakReference;

/** Fixed narrow left rail, centered bounded content, sharp wallpaper with image-only transparency. */
public final class ScreenShell extends ViewGroup {
    private final ImageView wallpaper;
    private final View content;
    private final LinearLayout rail;
    private final Activity activity;
    private final boolean primary;
    private int railPixels, contentPixels, contentLeft;
    private boolean attached, entering;
    public void setBackdrops(WallpaperStore.Backdrops layers) {
        wallpaper.setImageBitmap(layers.sharp);
        // Only the image fades. Content, text, buttons, cards and the window stay unchanged.
        previewTransparency(WallpaperStore.transparency(getContext()));
    }
    public void previewTransparency(int value) {
        wallpaper.setImageAlpha(WallpaperPolicy.imageAlpha(value));
        invalidate();
    }
    public ScreenShell(final Activity a, View body) {
        super(a); activity = a; content = body;
        primary = a instanceof MainActivity || a instanceof NodesActivity || a instanceof SubsActivity;
        setBackgroundColor(Ui.BG);
        wallpaper = new ImageView(a); wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);
        wallpaper.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); addView(wallpaper);
        transparent(body);
        // Stable translucent reading surface protects labels outside cards on arbitrary images.
        // This is a background tint, never View alpha; text and controls remain fully opaque.
        body.setBackgroundColor(Ui.alpha(Ui.BG, Ui.DARK ? .78f : .84f)); addView(body);
        rail = Ui.column(a); rail.setPadding(Ui.dp(a, 6), Ui.dp(a, 12), Ui.dp(a, 6), Ui.dp(a, 8));
        rail.setBackground(Ui.surface(a, 0));
        ScrollView scroll = new ScrollView(a); scroll.setVerticalScrollBarEnabled(false);
        LinearLayout items = Ui.column(a); scroll.addView(items);
        final int page = a instanceof MainActivity ? 0 : a instanceof NodesActivity ? 1 : a instanceof SubsActivity ? 2 : 3;
        for (int i = 0; i < 4; i++) {
            final int target = i; boolean selected = i == page;
            LinearLayout item = Ui.column(a); item.setGravity(Gravity.CENTER); item.setMinimumHeight(Ui.dp(a, 82));
            FrameLayout pill = new FrameLayout(a); if (selected) pill.setBackground(Ui.gradient(a, Ui.ACCENT, Ui.ACCENT_2, 15));
            NavIcon icon = new NavIcon(a, i, selected ? Ui.ON_ACCENT : Ui.TEXT_MID);
            pill.addView(icon, new FrameLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24), Gravity.CENTER));
            item.addView(pill, new LinearLayout.LayoutParams(Ui.dp(a, 50), Ui.dp(a, 36)));
            String label = i == 0 ? L10n.t(a, "仪表盘", "Home") : i == 1 ? L10n.t(a, "代理", "Proxy") : i == 2 ? L10n.t(a, "配置", "Profiles") : L10n.t(a, "设置", "Settings");
            TextView text = Ui.text(a, label, 11, selected ? Ui.TEXT : Ui.TEXT_DIM); text.setGravity(Gravity.CENTER);
            text.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 8)); item.addView(text);
            item.setSelected(selected); item.setFocusable(true); item.setContentDescription(label);
            text.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            item.setOnClickListener(new OnClickListener() { @Override public void onClick(View v) { navigate(target); } });
            items.addView(item, new LinearLayout.LayoutParams(-1, -2));
        }
        rail.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        addView(rail);
    }
    private void navigate(int target) {
        Class<?> cls = target == 0 ? MainActivity.class : target == 1 ? NodesActivity.class : target == 2 ? SubsActivity.class : SettingsActivity.class;
        if (activity.getClass() == cls) { if (activity instanceof SettingsActivity) ((SettingsActivity) activity).showHome(); return; }
        Intent intent = new Intent(activity, cls).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activity.startActivity(intent); activity.overridePendingTransition(0, 0);
        if (!(activity instanceof MainActivity)) activity.finish();
    }
    private void transparent(View view) {
        if (view.getBackground() instanceof ColorDrawable && ((ColorDrawable) view.getBackground()).getColor() == Ui.BG)
            view.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        if (view instanceof ViewGroup) { ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) transparent(group.getChildAt(i)); }
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow(); attached = true; entering = true;
        final Context app = getContext().getApplicationContext(); final boolean dark = Ui.DARK; final int accent = Ui.ACCENT;
        final WeakReference<ScreenShell> ref = new WeakReference<ScreenShell>(this);
        WallpaperStore.WORKER.execute(new Runnable() { @Override public void run() {
            try { final WallpaperStore.Backdrops layers = WallpaperStore.layers(app, dark, accent);
                new Handler(Looper.getMainLooper()).post(new Runnable() { @Override public void run() {
                    ScreenShell shell = ref.get(); if (shell != null && shell.attached) shell.setBackdrops(layers);
                } });
            } catch (RuntimeException | OutOfMemoryError ignored) { /* Solid themed fallback remains readable. */ }
        } });
    }
    @Override protected void onDetachedFromWindow() { attached = false; entering = false; Motion.stopTree(this); wallpaper.setImageDrawable(null); super.onDetachedFromWindow(); }
    @Override protected void onWindowVisibilityChanged(int visibility) { super.onWindowVisibilityChanged(visibility); if(visibility != VISIBLE) Motion.stopTree(this); }
    @Override protected void onMeasure(int ws, int hs) {
        int w = MeasureSpec.getSize(ws), h = MeasureSpec.getSize(hs);
        railPixels = Ui.dp(getContext(), LayoutPolicy.railWidth(Math.round(w / Ui.density(getContext()))));
        railPixels = Math.min(w, railPixels);
        int available = Math.max(0, w - railPixels);
        contentPixels = Math.min(available, Ui.dp(getContext(), LayoutPolicy.contentLimit(primary)));
        contentLeft = railPixels + (available - contentPixels) / 2;
        wallpaper.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        rail.measure(MeasureSpec.makeMeasureSpec(railPixels, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        content.measure(MeasureSpec.makeMeasureSpec(contentPixels, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        setMeasuredDimension(w, h);
    }
    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l, h = b - t; wallpaper.layout(0, 0, w, h);
        rail.layout(0, 0, railPixels, h); content.layout(contentLeft, 0, contentLeft + contentPixels, h);
        Motion.bindTree(this);
        if (entering) { entering=false; Motion.enter(content); }
    }
    @Override protected LayoutParams generateDefaultLayoutParams() { return new LayoutParams(-1, -1); }
    private static final class NavIcon extends View {
        private final Paint paint = new Paint(3); private final int kind, color;
        NavIcon(Context c, int kind, int color) { super(c); this.kind = kind; this.color = color; setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
        @Override protected void onDraw(Canvas canvas) {
            canvas.save(); canvas.scale(getWidth() / 24f, getHeight() / 24f); paint.setColor(color); paint.setStyle(Paint.Style.FILL);
            if (kind == 0) {
                for (int y = 0; y < 2; y++) for (int x = 0; x < 2; x++) canvas.drawRoundRect(3 + x * 10, 3 + y * 10, 11 + x * 10, 11 + y * 10, 1.5f, 1.5f, paint);
            } else if (kind == 1) {
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2.2f); canvas.drawCircle(12, 12, 8.3f, paint);
                paint.setStyle(Paint.Style.FILL); canvas.drawCircle(12, 12, 2.7f, paint);
            } else if (kind == 2) {
                Path folder = new Path(); folder.moveTo(2, 6); folder.quadTo(2, 4, 4, 4); folder.lineTo(9, 4); folder.lineTo(11, 6);
                folder.lineTo(20, 6); folder.quadTo(22, 6, 22, 8); folder.lineTo(22, 19); folder.quadTo(22, 21, 20, 21);
                folder.lineTo(4, 21); folder.quadTo(2, 21, 2, 19); folder.close(); canvas.drawPath(folder, paint);
            } else {
                paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(2);
                canvas.drawCircle(12, 12, 6.5f, paint); canvas.drawCircle(12, 12, 2.5f, paint);
                for (int i = 0; i < 8; i++) { canvas.save(); canvas.rotate(i * 45, 12, 12);
                    canvas.drawLine(12, 2, 12, 5.5f, paint); canvas.restore(); }
            }
            canvas.restore();
        }
    }
}
