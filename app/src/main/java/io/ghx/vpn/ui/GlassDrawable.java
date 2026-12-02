package io.ghx.vpn.ui;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Translucent tint and highlight only: the sharp wallpaper shows through normally.
 * No bitmap resampling, blur, magnification, window capture, or control alpha changes. */
public final class GlassDrawable extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final float radius, hairline;
    private final boolean dark;
    private final int fill, selection;
    private Shader tint, rim, sheen;
    private int opacity = 255;
    public GlassDrawable(Context c, float radiusDp) { this(c, radiusDp, false); }
    public GlassDrawable(Context c, float radiusDp, boolean selected) {
        selection = selected ? Ui.ACCENT : 0;
        radius = Ui.dp(c, radiusDp); hairline = Math.max(1f, Ui.density(c) * .65f);
        dark = Ui.DARK; fill = Ui.CARD;
    }
    @Override protected void onBoundsChange(Rect b) {
        rect.set(b); rect.inset(hairline / 2f, hairline / 2f);
        tint = new LinearGradient(b.left, b.top, b.right, b.bottom,
                new int[]{Ui.alpha(fill, dark ? .82f : .84f), Ui.alpha(fill, dark ? .90f : .92f)}, null, Shader.TileMode.CLAMP);
        rim = new LinearGradient(b.left, b.top, b.right, b.bottom,
                new int[]{dark ? 0x75ffffff : 0xfaffffff, dark ? 0x12ffffff : 0x507a94b0, dark ? 0x3cabcfea : 0xbaffffff},
                new float[]{0f, .48f, 1f}, Shader.TileMode.CLAMP);
        sheen = new LinearGradient(b.left, b.top, b.left + b.width() * .7f, b.bottom,
                new int[]{dark ? 0x13ffffff : 0x36ffffff, 0x00ffffff, 0x00ffffff}, new float[]{0f,.38f,1f}, Shader.TileMode.CLAMP);
    }
    @Override public void draw(Canvas canvas) {
        if (rect.isEmpty()) return;
        paint.setStyle(Paint.Style.FILL); paint.setColor(Color.WHITE); paint.setAlpha(opacity);
        paint.setShader(tint); canvas.drawRoundRect(rect, radius, radius, paint);
        paint.setShader(sheen); canvas.drawRoundRect(rect, radius, radius, paint);
        paint.setStyle(Paint.Style.STROKE); paint.setStrokeWidth(hairline); paint.setShader(rim);
        canvas.drawRoundRect(rect, radius, radius, paint); paint.setShader(null);
        if (selection != 0) {
            paint.setColor(selection); paint.setAlpha(opacity); paint.setStrokeWidth(hairline * 1.8f);
            canvas.drawRoundRect(rect, radius, radius, paint);
        }
    }
    @Override public void getOutline(Outline out) { out.setRoundRect(getBounds(), radius); out.setAlpha(.45f); }
    @Override public void setAlpha(int alpha) { opacity = Math.max(0, Math.min(255, alpha)); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
