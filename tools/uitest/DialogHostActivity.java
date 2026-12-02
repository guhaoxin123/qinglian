package io.ghx.vpn.uitest;
/** Plain, test-only host; no production Application or lifecycle. */
public final class DialogHostActivity extends android.app.Activity {
 @Override public void onCreate(android.os.Bundle saved){super.onCreate(saved);setTheme(io.ghx.vpn.R.style.LitLink_Theme_Dark);io.ghx.vpn.ui.Appearance.applyPalette(this);setContentView(new android.widget.FrameLayout(this));}
}
