package io.ghx.vpn;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import io.ghx.vpn.ui.BaseActivity;
import io.ghx.vpn.ui.L10n;
import io.ghx.vpn.ui.Ui;
import io.ghx.vpn.ui.WallpaperStore;
import java.lang.ref.WeakReference;
import java.util.concurrent.Future;

/** Explicit app-only appearance changes. No broad storage grant and no system wallpaper writes. */
public final class WallpaperActivity extends BaseActivity {
    private static final int PICK_IMAGE = 409;
    private TextView status, choose, reset;
    private Switch aero;
    private SeekBar slider;
    private boolean busy;
    private Future<?> task;
    private WallpaperStore.ImportRequest importing;
    private String t(String zh, String en) { return L10n.t(this, zh, en); }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state); setContentView(build());
    }
    private View build() {
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true);
        LinearLayout root = Ui.column(this); int p = Ui.dp(this, 16); root.setPadding(p, p, p, p); scroll.addView(root);
        TextView back = action(t("‹ 返回", "‹ Back")); back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { finish(); } }); root.addView(back);
        root.addView(Ui.text(this, t("Aero 与壁纸", "Aero & wallpaper"), 23, Ui.TEXT));
        TextView note = Ui.text(this, t("清晰壁纸、透明卡片、细边高光。只调整应用壁纸透明度，不模糊，不修改系统壁纸。", "Sharp wallpaper, translucent cards and subtle highlights. Image-only transparency, no blur or system wallpaper changes."), 12, Ui.TEXT_MID);
        note.setPadding(0, p / 2, 0, p); root.addView(note);
        LinearLayout preview = Ui.card(this); preview.setMinimumHeight(Ui.dp(this, 120));
        preview.addView(Ui.text(this, t("轻盈 · 简洁", "Light · Simple"), 21, Ui.TEXT));
        TextView hint = Ui.text(this, t("当前页面即为效果预览", "This page previews your appearance"), 13, Ui.TEXT_MID); hint.setPadding(0, p, 0, 0); preview.addView(hint); root.addView(preview);
        aero = new Switch(this); aero.setText(t("Aero 透明卡片", "Aero translucent cards")); aero.setTextColor(Ui.TEXT); aero.setMinHeight(Ui.dp(this, 64)); aero.setChecked(WallpaperStore.aero(this));
        aero.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() { @Override public void onCheckedChanged(android.widget.CompoundButton v, boolean checked) {
            WallpaperStore.aero(WallpaperActivity.this, checked); recreateForAppearance();
        } }); root.addView(aero);
        final TextView transparency = Ui.text(this, t("壁纸透明度 · ", "Wallpaper transparency · ") + WallpaperStore.transparency(this) + "%", 14, Ui.TEXT); root.addView(transparency);
        root.addView(Ui.text(this, t("0% 显示图片，100% 只保留应用主题底色。只调整壁纸，不模糊，不降低文字或按钮透明度。", "0% shows the image; 100% leaves only the app theme background. Only the wallpaper fades: no blur or fading of text and buttons."), 12, Ui.TEXT_MID));
        slider = new SeekBar(this); slider.setMax(100); slider.setProgress(WallpaperStore.transparency(this));
        slider.setContentDescription(t("应用壁纸透明度", "App wallpaper transparency"));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int value, boolean fromUser) {
                transparency.setText(t("壁纸透明度 · ", "Wallpaper transparency · ") + value + "%");
                // Accessibility/keyboard changes do not always emit onStopTrackingTouch.
                if (fromUser) {
                    WallpaperStore.transparency(WallpaperActivity.this, value);
                    android.view.ViewGroup content = findViewById(android.R.id.content);
                    if (content != null && content.getChildCount() > 0 && content.getChildAt(0) instanceof io.ghx.vpn.ui.ScreenShell)
                        ((io.ghx.vpn.ui.ScreenShell) content.getChildAt(0)).previewTransparency(value);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { recreateForAppearance(); }
        }); root.addView(slider, new LinearLayout.LayoutParams(-1, Ui.dp(this, 48)));
        choose = action(t("选择自定义壁纸", "Choose wallpaper")); choose.setBackground(Ui.surface(this, 14));
        choose.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            if (busy) return;
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try { startActivityForResult(intent, PICK_IMAGE); }
            catch (RuntimeException e) { status.setText(t("没有可用的图片选择器", "No image picker available")); }
        } }); root.addView(choose); Ui.margin(this, choose, 0, 14, 0, 10);
        reset = action(t("恢复默认背景", "Restore default background")); reset.setBackground(Ui.surface(this, 14));
        reset.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            if (busy) return;
            AlertDialog d = new AlertDialog.Builder(WallpaperActivity.this).setTitle(t("恢复默认背景？", "Restore default background?"))
                    .setMessage(t("只移除应用内保存的壁纸副本，不会删除相册或文件中的原图。", "Remove only the app's wallpaper copy, never the original image."))
                    .setNegativeButton(t("取消", "Cancel"), null).setPositiveButton(t("恢复", "Restore"), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface d, int which) { WallpaperStore.reset(WallpaperActivity.this); recreateForAppearance(); }
                    }).show(); Ui.tintDialog(d);
        } }); root.addView(reset);
        status = Ui.text(this, WallpaperStore.custom(this) ? t("正在使用自定义壁纸", "Using a custom wallpaper") : t("正在使用默认柔和渐变", "Using the default soft gradient"), 12, Ui.TEXT_MID);
        status.setPadding(0, p, 0, p); root.addView(status);
        root.addView(Ui.text(this, t("支持系统可解码图片，最大 24 MiB。自动适配居中裁切并缩小保存；取消选择不会改变原壁纸。", "Images up to 24 MiB. Saved as a reduced, private copy and center-cropped for each screen; cancelling keeps your wallpaper."), 12, Ui.TEXT_DIM));
        final Switch motion=new Switch(this);motion.setText(t("界面动画","Interface animations"));motion.setTextColor(Ui.TEXT);motion.setMinHeight(Ui.dp(this,64));
        motion.setChecked(io.ghx.vpn.ui.Motion.preference(this));
        motion.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener(){@Override public void onCheckedChanged(android.widget.CompoundButton v,boolean on){
            io.ghx.vpn.ui.Motion.preference(WallpaperActivity.this,on);recreateForAppearance();
        }});root.addView(motion);
        root.addView(Ui.text(this,t("页面渐入、按压反馈和状态过渡；尊重系统关闭动画与省电模式。","Page entry, press feedback and state transitions; respects reduced motion and battery saver."),12,Ui.TEXT_MID));
        return scroll;
    }
    private TextView action(String label) { TextView v = Ui.text(this, label, 14, Ui.ACCENT_TEXT); v.setGravity(Gravity.CENTER_VERTICAL); v.setMinHeight(Ui.dp(this, 52)); v.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0); return v; }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_IMAGE || result != RESULT_OK || data == null || data.getData() == null || busy) return;
        busy = true; choose.setEnabled(false); reset.setEnabled(false); aero.setEnabled(false); slider.setEnabled(false); status.setText(t("正在处理图片…", "Processing image…"));
        final android.net.Uri uri = data.getData(); final Context app = getApplicationContext();
        final WeakReference<WallpaperActivity> owner = new WeakReference<WallpaperActivity>(this);
        importing = new WallpaperStore.ImportRequest(); final WallpaperStore.ImportRequest requestImage = importing;
        task = WallpaperStore.IMPORTS.submit(new Runnable() { @Override public void run() {
            String failure = null;
            try { WallpaperStore.importImage(app, uri, requestImage); }
            catch (Exception | OutOfMemoryError e) { failure = L10n.t(app, "无法使用此图片；请选择较小的 JPG / PNG / WebP。原壁纸保持不变。", "Cannot use this image; choose a smaller JPG / PNG / WebP. Your previous wallpaper is unchanged."); }
            final String error = failure;
            new Handler(Looper.getMainLooper()).post(new Runnable() { @Override public void run() {
                WallpaperActivity a = owner.get(); if (a == null || a.isFinishing() || a.isDestroyed()) return;
                a.busy = false; a.choose.setEnabled(true); a.reset.setEnabled(true); a.aero.setEnabled(true); a.slider.setEnabled(true);
                if (error == null) a.recreateForAppearance(); else a.status.setText(error);
            } });
        } });
    }
    @Override protected void onDestroy() {
        if (importing != null) importing.cancel();
        if (task != null && !task.isDone()) task.cancel(true);
        super.onDestroy();
    }
}
