package io.ghx.vpn.ui;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;
import android.widget.AbsSeekBar;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.ScrollView;
import io.ghx.vpn.R;

/** Short, finite decoration only. No delayed clicks, touch interception, timers or core access. */
public final class Motion {
    private static final PathInterpolator EASE = new PathInterpolator(.2f, 0f, 0f, 1f);
    private Motion() { }
    public static boolean preference(Context c) { return c.getSharedPreferences(Appearance.PREFS_NAME,0).getBoolean("motion",true); }
    public static void preference(Context c, boolean on) { c.getSharedPreferences(Appearance.PREFS_NAME,0).edit().putBoolean("motion",on).apply(); }
    public static boolean enabled(Context c) {
        if (!preference(c)) return false;
        try {
            if (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled()) return false;
            if (Settings.Global.getFloat(c.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE,1f) == 0f
                    || Settings.Global.getFloat(c.getContentResolver(), Settings.Global.TRANSITION_ANIMATION_SCALE,1f) == 0f) return false;
            PowerManager power = (PowerManager)c.getSystemService(Context.POWER_SERVICE);
            return power == null || !power.isPowerSaveMode();
        } catch (RuntimeException unavailable) { return false; }
    }
    public static void bindTree(View root) { bindTree(root, enabled(root.getContext())); }
    private static void bindTree(View v, boolean on) {
        if (v.isClickable() && !(v instanceof CompoundButton) && !(v instanceof EditText) && !(v instanceof AbsSeekBar)) {
            Object bound = v.getTag(R.id.motion_bound);
            if (!Boolean.valueOf(on).equals(bound)) {
                v.setTag(R.id.motion_bound, Boolean.valueOf(on));
                v.setStateListAnimator(null); v.setScaleX(1f); v.setScaleY(1f);
                if (v.getForeground() == null) v.setForeground(new RippleDrawable(ColorStateList.valueOf(Ui.alpha(Ui.ACCENT_TEXT,.13f)),null,Ui.rounded(v.getContext(), Color.WHITE,20)));
                if (on) {
                    StateListAnimator state = new StateListAnimator();
                    state.addState(new int[]{android.R.attr.state_pressed,android.R.attr.state_enabled},scale(v,.985f,90));
                    state.addState(new int[]{},scale(v,1f,180)); v.setStateListAnimator(state);
                }
            }
        }
        if (v instanceof ViewGroup) { ViewGroup g=(ViewGroup)v; for(int i=0;i<g.getChildCount();i++) bindTree(g.getChildAt(i),on); }
    }
    private static AnimatorSet scale(View v,float value,long time) {
        AnimatorSet a=new AnimatorSet(); a.playTogether(ObjectAnimator.ofFloat(v,View.SCALE_X,value),ObjectAnimator.ofFloat(v,View.SCALE_Y,value));
        a.setDuration(time); a.setInterpolator(EASE); return a;
    }
    public static void enter(View body) {
        if (!body.isAttachedToWindow() || !enabled(body.getContext())) return;
        View root=body;
        if (body instanceof ScrollView && ((ScrollView)body).getChildCount()>0) root=((ScrollView)body).getChildAt(0);
        if (root instanceof ViewGroup) {
            ViewGroup g=(ViewGroup)root; int order=0;
            for(int i=0;i<g.getChildCount() && order<7;i++) {
                View v=g.getChildAt(i);
                if(v.getVisibility()!=View.VISIBLE || v.getBottom()<body.getScrollY() || v.getTop()>body.getScrollY()+body.getHeight()) continue;
                reveal(v,order++ * 22L);
            }
        } else reveal(root,0);
    }
    private static void reveal(View v,long delay) {
        v.animate().cancel(); v.setAlpha(.35f); v.setTranslationY(Ui.dp(v.getContext(),10));
        v.animate().alpha(1f).translationY(0).setStartDelay(delay).setDuration(240).setInterpolator(EASE).start();
    }
    public static void changed(View v) {
        if (!v.isAttachedToWindow() || !enabled(v.getContext())) return;
        v.animate().cancel(); v.setAlpha(.6f); v.setTranslationY(Ui.dp(v.getContext(),3));
        v.animate().alpha(1f).translationY(0).setStartDelay(0).setDuration(180).setInterpolator(EASE).start();
    }
    public static void stopTree(View v) {
        v.animate().cancel();
        if(v.getStateListAnimator()!=null) v.getStateListAnimator().jumpToCurrentState();
        v.setAlpha(1f); v.setTranslationY(0f); v.setScaleX(1f); v.setScaleY(1f);
        if(v instanceof ViewGroup) {ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)stopTree(g.getChildAt(i));}
    }
}
