package io.ghx.vpn.uitest;

import android.app.Activity;
import android.app.Application;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.LocaleList;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import io.ghx.vpn.MainActivity;
import io.ghx.vpn.NodesActivity;
import io.ghx.vpn.SubsActivity;
import io.ghx.vpn.SettingsActivity;
import io.ghx.vpn.WallpaperActivity;
import io.ghx.vpn.OverridesActivity;
import io.ghx.vpn.core.Prefs;
import io.ghx.vpn.ui.*;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;

/** Separate test package, plain Application, no INTERNET permission/native libs/services. Rendering skips lifecycle; dialogs runs settings-only lifecycle. */
public final class RenderAudit extends Instrumentation {
    private int rendered;
    private Throwable failure;
    private File output;
    private String suite = "all";
    private volatile String stage = "starting";
    @Override public void onCreate(Bundle state) { super.onCreate(state); if(state!=null)suite=state.getString("suite","all"); start(); }
    void progress(String message) { stage=message; android.util.Log.i("RenderAudit",message); Bundle b=new Bundle(); b.putString("stream",message+"\n"); sendStatus(1,b); }
    private static Object call(Object target, String name) throws Exception {
        Method method=target.getClass().getDeclaredMethod(name);method.setAccessible(true);return method.invoke(target);
    }
    private static void field(Object target,String name,Object value)throws Exception{
        Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);f.set(target,value);
    }
    private void sync(Runnable task) throws Exception {
        final java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
        final Runnable work=task;
        new android.os.Handler(android.os.Looper.getMainLooper()).post(new Runnable(){@Override public void run(){try{work.run();}finally{done.countDown();}}});
        if(!done.await(15,java.util.concurrent.TimeUnit.SECONDS)){
            StringBuilder trace=new StringBuilder("Main thread timeout at "+stage+"\n");
            for(StackTraceElement frame:android.os.Looper.getMainLooper().getThread().getStackTrace())trace.append(frame).append('\n');
            throw new AssertionError(trace.toString());
        }
    }
    @Override public void onStart() {
        android.os.PowerManager power=(android.os.PowerManager)getTargetContext().getSystemService(Context.POWER_SERVICE);
        android.os.PowerManager.WakeLock awake=power.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK,"Qinglian:offline-audit");
        awake.acquire(120000L);
        final java.util.Timer watchdog=new java.util.Timer(true);
        watchdog.schedule(new java.util.TimerTask(){@Override public void run(){
            StringBuilder dump=new StringBuilder("Render watchdog: \n");
            for(java.util.Map.Entry<Thread,StackTraceElement[]> entry:Thread.getAllStackTraces().entrySet()) {
                dump.append(entry.getKey().getName()).append('\n');
                for(StackTraceElement frame:entry.getValue())dump.append("  ").append(frame).append('\n');
            }
            try(FileOutputStream out=new FileOutputStream(new File(getTargetContext().getExternalFilesDir(null),"watchdog.txt"))){out.write(dump.toString().getBytes("UTF-8"));}catch(Exception ignored){}
        }},30000L);
        Bundle result=new Bundle();
        try {
            output=new File(getTargetContext().getExternalFilesDir(null),"previews");output.mkdirs();
            WallpaperStore.reset(getTargetContext()); WallpaperStore.aero(getTargetContext(),true); WallpaperStore.transparency(getTargetContext(),35);
            if(suite.equals("crypto")) {
                if(!getTargetContext().getPackageName().equals("io.ghx.vpn.uitest") || getTargetContext().checkSelfPermission(android.Manifest.permission.INTERNET)==android.content.pm.PackageManager.PERMISSION_GRANTED)throw new AssertionError("Isolation required");
                int count=io.ghx.vpn.audit.AgeAudit.run();
                int vectors=io.ghx.vpn.audit.CctvAgeAudit.run(new io.ghx.vpn.audit.CctvAgeAudit.Source(){public java.io.InputStream open(String name)throws java.io.IOException{return getTargetContext().getAssets().open("age-cctv/"+name);}});
                progress("Independent age vectors: "+vectors);
                String record="synthetic-audit-"+java.util.UUID.randomUUID(),value="synthetic private value";
                String sealed=io.ghx.vpn.core.SecretStore.seal(record,value);
                if(sealed.contains(value)||!value.equals(io.ghx.vpn.core.SecretStore.open(record,sealed)))throw new AssertionError("Keystore roundtrip");
                boolean refused=false;try{io.ghx.vpn.core.SecretStore.open(record+"-other",sealed);}catch(IllegalStateException expected){refused=true;}
                if(!refused)throw new AssertionError("Keystore record AAD");
                result.putString("stream","PASS: "+count+" real age checks and Android Keystore roundtrip/AAD. Isolated APK only; no network, production data, native core or VPN.\n");finish(Activity.RESULT_OK,result);return;
            }
            if(suite.equals("effects")) {
                final int[] count={0};
                sync(new Runnable(){public void run(){try{
                    Context c=getTargetContext();Application app=newApplication(Application.class,c);
                    ActivityInfo info=new ActivityInfo();info.applicationInfo=c.getApplicationInfo();info.name=Activity.class.getName();info.packageName=c.getPackageName();
                    Activity a=newActivity(Activity.class,c,null,app,new Intent().setComponent(new android.content.ComponentName(c,Activity.class)),info,"effects",null,null,null);a.setTheme(io.ghx.vpn.R.style.LitLink_Theme_Dark);
                    count[0]=EffectsAudit.run(a);
                }catch(Throwable t){failure=t;}}});
                if(failure!=null)throw new Exception("Effects audit failed",failure);
                result.putString("stream","PASS: "+count[0]+" detached Android glass pixel/motion state checks; no production lifecycle, network or VPN.\n");finish(Activity.RESULT_OK,result);return;
            }
            if(suite.equals("subscriptions")) {
                int count=SubscriptionDialogAudit.run(this);
                result.putString("stream","PASS: "+count+" isolated subscription and numeric dialog checks; synthetic data only, no network or VPN.\n");finish(Activity.RESULT_OK,result);return;
            }
            if(suite.equals("dialogs")) {
                progress("Isolated editor/dialog audit");
                int count=OverrideAudit.dialogs(this);
                result.putString("stream","PASS: "+count+" isolated activity/editor checks. No production application/data, network, JNI or VPN.\n");
                finish(Activity.RESULT_OK,result);return;
            }
            if(suite.equals("overrides")) {
                progress("Override preference audit");
                int count=OverrideAudit.run(getTargetContext());
                progress("PASS "+count+" isolated preference checks");
                for(final int width:new int[]{320,392,600})for(final String variant:new String[]{"","home","appearance","subscriptions","about","dns"}){
                    progress("Override/category "+width+" "+variant);
                    sync(new Runnable(){@Override public void run(){try{render(variant.isEmpty()||variant.equals("dns")?OverridesActivity.class:SettingsActivity.class,width,850,width==600?1.5f:1f,width!=600,width==600?"en":"zh",variant);}catch(Throwable t){failure=t;}}});
                    if(failure!=null)throw new Exception("Override render failed",failure);
                }
                result.putString("stream","PASS: "+count+" override preference checks; "+rendered+" isolated override/category layouts. No production data/core/VPN.\n"+output);
                finish(Activity.RESULT_OK,result);return;
            }
            if(!suite.startsWith("wallpaper")) {
            final int[][] sizes="scaled".equals(suite)?new int[0][]:"tablet600".equals(suite)?new int[][]{{600,960}}:"landscape".equals(suite)?new int[][]{{960,600}}:"wide".equals(suite)?new int[][]{{1280,800}}:"phone".equals(suite)?new int[][]{{320,760},{392,850}}:"tablet".equals(suite)?new int[][]{{600,960},{960,600},{1280,800}}:new int[][]{{320,760},{392,850},{600,960},{960,600},{1280,800}};
            for(final int[] size:sizes) for(final Class<?> cls:new Class<?>[]{MainActivity.class,NodesActivity.class,SubsActivity.class,SettingsActivity.class,WallpaperActivity.class,OverridesActivity.class}) {
                progress(cls.getSimpleName()+" "+size[0]+"x"+size[1]);
                sync(new Runnable(){@Override public void run(){try{render(cls,size[0],size[1],1f,true,"zh");}catch(Throwable t){failure=t;}}});
                if(failure!=null)throw new Exception("Render failed",failure);
            }
            if("scaled".equals(suite)||"all".equals(suite)) {
            progress("Scaled English layouts");
            sync(new Runnable(){@Override public void run(){try{render(MainActivity.class,392,850,1.5f,false,"en");render(SettingsActivity.class,600,960,1.5f,false,"en");}catch(Throwable t){failure=t;}}});
            if(failure!=null)throw new Exception("Scaled render failed",failure);
            }
            }
            if(!suite.startsWith("wallpaper")&&!"all".equals(suite)) {
                result.putString("stream","PASS: rendered "+rendered+" isolated Android layouts (phone/tablet/large text). No app lifecycle, network, JNI or VPN.\n"+output);
                watchdog.cancel(); if(awake.isHeld())awake.release(); finish(Activity.RESULT_OK,result); return;
            }
            progress("Wallpaper provider import audit");
            WallpaperAudit.reporter=this;
            final int wallpaperChecks=WallpaperAudit.run(getTargetContext(),!"wallpaper-basic".equals(suite));
            sync(new Runnable(){@Override public void run(){try{render(WallpaperActivity.class,392,850,1f,true,"zh");render(MainActivity.class,960,600,1f,false,"zh");}catch(Throwable t){failure=t;}}});
            if(failure!=null)throw new Exception("Wallpaper render failed",failure);
            result.putString("stream","Wallpaper import checks: "+wallpaperChecks+". Rendered "+rendered+" synthetic Android layouts; no activity lifecycle, app data, network, JNI or VPN.\n"+output);
            finish(Activity.RESULT_OK,result);
        }catch(Throwable t){result.putString("stream",android.util.Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,result);}
        finally { watchdog.cancel(); if(awake.isHeld())awake.release(); }
    }
    private void render(Class<?> cls,int width,int height,float font,boolean dark,String language)throws Exception{ render(cls,width,height,font,dark,language,""); }
    private void render(Class<?> cls,int width,int height,float font,boolean dark,String language,String variant)throws Exception{
        Configuration config=new Configuration(getTargetContext().getResources().getConfiguration());
        config.densityDpi=160;config.screenWidthDp=width;config.screenHeightDp=height;config.smallestScreenWidthDp=Math.min(width,height);
        config.fontScale=font;config.orientation=width>height?Configuration.ORIENTATION_LANDSCAPE:Configuration.ORIENTATION_PORTRAIT;
        config.setLocales(new LocaleList("en".equals(language)?Locale.ENGLISH:Locale.SIMPLIFIED_CHINESE));
        config.uiMode=(config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)|(dark?Configuration.UI_MODE_NIGHT_YES:Configuration.UI_MODE_NIGHT_NO);
        final Context configured=getTargetContext().createConfigurationContext(config);
        final Configuration viewport=new Configuration(config);
        // Preserve this synthetic viewport when BaseActivity adds a locale/theme override.
        Context context=new android.content.ContextWrapper(configured) {
            @Override public Context createConfigurationContext(Configuration override) {
                Configuration merged=new Configuration(viewport); merged.updateFrom(override);
                return getTargetContext().createConfigurationContext(merged);
            }
        };
        Appearance.setLanguage(context,language);Appearance.setTheme(context,dark?"dark":"light");Appearance.applyPalette(context);
        Application app=newApplication(Application.class,context);
        ActivityInfo info=new ActivityInfo();info.applicationInfo=context.getApplicationInfo();info.name=cls.getName();info.packageName=context.getPackageName();
        Activity a=newActivity(cls,context,null,app,new Intent(context,cls),info,"UI audit",null,null,null);
        if(Math.abs(a.getResources().getConfiguration().fontScale-font)>.01f)throw new AssertionError("Font config lost: "+a.getResources().getConfiguration().fontScale);
        a.setTheme(dark?io.ghx.vpn.R.style.LitLink_Theme_Dark:io.ghx.vpn.R.style.LitLink_Theme_Light);
        if(cls==MainActivity.class||cls==SettingsActivity.class)field(a,"prefs",new Prefs(context));
        if(cls==SettingsActivity.class)field(a,"page",variant.equals("home")?"":variant);
        if(cls==OverridesActivity.class){field(a,"store",new io.ghx.vpn.core.OverrideStore(context));if(variant.equals("dns"))field(a,"data",io.ghx.vpn.core.ConfigOverrides.empty().with("dns.enable","false"));}
        android.util.Log.i("RenderStep",cls.getSimpleName()+" "+language+" build");
        View body=(View)call(a,"build");
        if(cls==MainActivity.class)call(a,"refreshMode");
        if(cls==NodesActivity.class){
            Field grid=cls.getDeclaredField("grid");grid.setAccessible(true);ViewGroup g=(ViewGroup)grid.get(a);
            Method cell=cls.getDeclaredMethod("cell",io.ghx.vpn.sub.Node.class,boolean.class);cell.setAccessible(true);
            for(int i=0;i<9;i++){
                io.ghx.vpn.sub.Node node=new io.ghx.vpn.sub.Node("trojan", "示例代理 "+(i+1)+" · Sample", "example.invalid", 443);
                g.addView((View)cell.invoke(a,node,i==1));
            }
        }
        if(cls==SubsActivity.class){
            Field list=cls.getDeclaredField("list");list.setAccessible(true);ViewGroup g=(ViewGroup)list.get(a);
            Method card=cls.getDeclaredMethod("card",io.ghx.vpn.core.Profile.class,boolean.class);card.setAccessible(true);
            for(int i=0;i<3;i++){io.ghx.vpn.core.Profile p=new io.ghx.vpn.core.Profile("synthetic-"+i,"示例订阅 "+(i+1),"https://example.invalid",2);g.addView((View)card.invoke(a,p,i==0));}
        }
        android.util.Log.i("RenderStep","shell");
        ScreenShell shell=new ScreenShell(a,body);
        shell.setBackdrops(WallpaperStore.layers(context,dark,Ui.ACCENT));
        android.util.Log.i("RenderStep","measure");
        int widthPx=Ui.dp(a,width),heightPx=Ui.dp(a,height);
        shell.measure(View.MeasureSpec.makeMeasureSpec(widthPx,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(heightPx,View.MeasureSpec.EXACTLY));shell.layout(0,0,widthPx,heightPx);
        if(cls==OverridesActivity.class&&variant.equals("dns"))((android.widget.ScrollView)body).scrollTo(0,Ui.dp(a,1580));
        android.util.Log.i("RenderStep","draw");
        Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);canvas.scale(width/(float)widthPx,height/(float)heightPx);shell.draw(canvas);
        String name=cls.getSimpleName()+"-"+variant+"-"+width+"x"+height+"-"+language+"-"+font+".png";
        try(FileOutputStream out=new FileOutputStream(new File(output,name))){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();assertWidths(shell);rendered++;
    }
    private void assertWidths(View view){
        if(view.getMeasuredWidth()<0||view.getMeasuredHeight()<0)throw new AssertionError("Negative size");
        if(view.getVisibility()!=View.VISIBLE)return;
        if(view instanceof TextView){
            TextView text=(TextView)view;
            if(text.getText().length()>0&&text.getMeasuredWidth()==0)throw new AssertionError("Zero-width text: "+text.getText());
        }
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)assertWidths(group.getChildAt(i));}
    }
}
