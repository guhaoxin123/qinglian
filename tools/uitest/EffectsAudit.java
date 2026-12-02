package io.ghx.vpn.ui;
import android.app.Activity;import android.graphics.*;import android.view.*;import android.widget.*;
/** Detached Android pixel/state assertions; no production lifecycle. */
public final class EffectsAudit {
 static int checks;static void check(boolean v,String n){checks++;if(!v)throw new AssertionError(n);}
 static Bitmap render(ScreenShell s,int w,int h){s.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));s.layout(0,0,w,h);Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);s.draw(new Canvas(b));return b;}
 static int sample(ScreenShell s,int w,int h,int x,int y){Bitmap b=render(s,w,h);int c=b.getPixel(x,y);b.recycle();return c;}
 public static int run(Activity a)throws Exception {
  checks=0;check(a.getPackageName().equals("io.ghx.vpn.uitest"),"isolated package");check(a.checkSelfPermission(android.Manifest.permission.INTERNET)!=android.content.pm.PackageManager.PERMISSION_GRANTED,"no network permission");int w=Ui.dp(a,392),h=Ui.dp(a,850);
  for(boolean dark:new boolean[]{true,false}){
   Appearance.setTheme(a,dark?"dark":"light");Appearance.applyPalette(a);WallpaperStore.aero(a,true);WallpaperStore.transparency(a,35);
   WallpaperStore.Backdrops defaults=WallpaperStore.layers(a,dark,Ui.ACCENT);check(defaults.sharp!=null,"sharp layer exists");check(Math.max(defaults.sharp.getWidth(),defaults.sharp.getHeight())<=WallpaperPolicy.MAX_EDGE,"bounded sharp image");
   FrameLayout body=new FrameLayout(a);View card=new View(a);card.setBackground(Ui.surface(a,20));FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(Ui.dp(a,200),Ui.dp(a,120));cp.leftMargin=Ui.dp(a,20);cp.topMargin=Ui.dp(a,80);body.addView(card,cp);
   TextView label=Ui.text(a,"Opaque text",14,Ui.TEXT);FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2);lp.leftMargin=Ui.dp(a,30);lp.topMargin=Ui.dp(a,300);body.addView(label,lp);
   ScreenShell shell=new ScreenShell(a,body);Bitmap image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(image);Paint p=new Paint();p.setColor(0xff00e040);c.drawRect(0,0,w,h/2,p);p.setColor(0xff2030ff);c.drawRect(0,h/2,w,h,p);shell.setBackdrops(new WallpaperStore.Backdrops(image));
   Bitmap first=render(shell,w,h);first.recycle();ImageView wall=(ImageView)shell.getChildAt(0);int sx=body.getLeft()+card.getLeft()+card.getWidth()/2,cy=card.getTop()+card.getHeight()/2;
   check(wall.getImageAlpha()==WallpaperPolicy.imageAlpha(35),"saved transparency applied");check(card.getBackground() instanceof GlassDrawable,"Aero uses tint overlay");
   int x=w-Ui.dp(a,8),y=Ui.dp(a,240),before=0;
   for(int t:new int[]{0,35,50,100}){
    shell.previewTransparency(t);check(wall.getImageAlpha()==WallpaperPolicy.imageAlpha(t),"preview image alpha");
    check(shell.getAlpha()==1f&&body.getAlpha()==1f&&card.getAlpha()==1f&&label.getAlpha()==1f,"controls stay opaque");check(label.getCurrentTextColor()==Ui.TEXT,"text color unaffected");
    int color=sample(shell,w,h,x,y);if(t==0)before=color;else check(color!=before,"wallpaper actually fades");if(t==100){
     check(Math.abs(Color.red(color)-Color.red(Ui.BG))<=1&&Math.abs(Color.green(color)-Color.green(Ui.BG))<=1&&Math.abs(Color.blue(color)-Color.blue(Ui.BG))<=1,"100 percent theme base, allowing 8-bit compositing rounding: "+Integer.toHexString(color)+" vs "+Integer.toHexString(Ui.BG));
     wall.setImageDrawable(null);check(sample(shell,w,h,x,y)==color,"100 percent exactly matches absent wallpaper");wall.setImageBitmap(image);
    }
   }
   shell.previewTransparency(0);int top=sample(shell,w,h,sx,cy);cp.topMargin=Ui.dp(a,600);card.setLayoutParams(cp);int bottom=sample(shell,w,h,sx,Ui.dp(a,660));check(top!=bottom,"card shows wallpaper at its actual position");
   card.setTranslationY(-Ui.dp(a,500));int moved=sample(shell,w,h,sx,Ui.dp(a,160));check(Math.abs(Color.green(moved)-Color.green(top))<=2&&Math.abs(Color.blue(moved)-Color.blue(top))<=2,"translation remains aligned without shader");card.setTranslationY(0);
   Bitmap edge=render(shell,w,h);check(edge.getPixel(x,h/2-2)==edge.getPixel(x,h/2-12)&&edge.getPixel(x,h/2+2)==edge.getPixel(x,h/2+12),"sharp boundary has no blur halo");check(edge.getPixel(x,h/2-2)!=edge.getPixel(x,h/2+2),"sharp boundary retained");edge.recycle();
   for(int solid:new int[]{Color.WHITE,Color.BLACK}){
    image.eraseColor(solid);shell.setBackdrops(new WallpaperStore.Backdrops(image));shell.previewTransparency(0);int color=sample(shell,w,h,sx,Ui.dp(a,660));
    check(ColorMath.contrast(color,Ui.TEXT)>=4.5,"primary card contrast");check(ColorMath.contrast(color,Ui.TEXT_MID)>=4.5,"secondary card contrast");
    color=sample(shell,w,h,x,y);check(ColorMath.contrast(color,Ui.TEXT)>=4.5,"outside card primary contrast");check(ColorMath.contrast(color,Ui.TEXT_MID)>=4.5,"outside card secondary contrast");
   }
   shell.setBackdrops(new WallpaperStore.Backdrops(null));int fallback=sample(shell,w,h,sx,Ui.dp(a,660));check(ColorMath.contrast(fallback,Ui.TEXT)>=4.5,"fallback readable");image.recycle();WallpaperStore.aero(a,false);check(!(Ui.surface(a,20) instanceof GlassDrawable),"Aero off");shell.previewTransparency(50);check(wall.getImageAlpha()==128,"transparency independent of Aero");WallpaperStore.aero(a,true);
  }
  LinearLayout controls=Ui.column(a);final int[] clicks={0};TextView button=new TextView(a);button.setOnClickListener(new View.OnClickListener(){public void onClick(View v){clicks[0]++;}});controls.addView(button);EditText edit=new EditText(a);Switch toggle=new Switch(a);SeekBar seek=new SeekBar(a);controls.addView(edit);controls.addView(toggle);controls.addView(seek);
  Motion.preference(a,false);Motion.bindTree(controls);check(!Motion.enabled(a),"preference disables");check(button.getStateListAnimator()==null,"no press animation when disabled");button.performClick();check(clicks[0]==1,"click listener retained");Motion.preference(a,true);Motion.bindTree(controls);Object bound=button.getStateListAnimator();Motion.bindTree(controls);check(bound==button.getStateListAnimator(),"idempotent binding");check(edit.getTag(io.ghx.vpn.R.id.motion_bound)==null&&toggle.getTag(io.ghx.vpn.R.id.motion_bound)==null&&seek.getTag(io.ghx.vpn.R.id.motion_bound)==null,"native input behavior retained");check((bound!=null)==Motion.enabled(a),"system animation policy respected");
  Motion.enter(controls);Motion.changed(button);check(button.getAlpha()==1f&&button.getTranslationY()==0f,"detached views stable");button.setAlpha(.2f);button.setTranslationY(19);button.setScaleX(.8f);button.setScaleY(.8f);Motion.stopTree(controls);check(button.getAlpha()==1f&&button.getTranslationY()==0f&&button.getScaleX()==1f&&button.getScaleY()==1f,"stop resets transforms");check(!io.ghx.vpn.core.Session.isCoreReady(),"core not initialized");return checks;
 }
}
