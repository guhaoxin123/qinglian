package io.ghx.vpn.ui;
import android.app.*;import android.content.DialogInterface;import android.os.Bundle;
/** Unsaved editors are discarded on destruction; sensitive input is never persisted as a draft. */
final class DialogLifetime implements Application.ActivityLifecycleCallbacks,DialogInterface.OnDismissListener {
 private final Activity owner;private final AlertDialog dialog;private final Runnable clear;private boolean released;
 private DialogLifetime(Activity owner,AlertDialog dialog,Runnable clear){this.owner=owner;this.dialog=dialog;this.clear=clear;}
 static void bind(Activity owner,AlertDialog dialog,Runnable clear){DialogLifetime life=new DialogLifetime(owner,dialog,clear);owner.getApplication().registerActivityLifecycleCallbacks(life);dialog.setOnDismissListener(life);}
 @Override public void onDismiss(DialogInterface ignored){release();}
 private void release(){if(released)return;released=true;owner.getApplication().unregisterActivityLifecycleCallbacks(this);if(clear!=null)clear.run();}
 @Override public void onActivityDestroyed(Activity a){if(a==owner){try{dialog.dismiss();}finally{release();}}}
 @Override public void onActivityCreated(Activity a,Bundle b){}@Override public void onActivityStarted(Activity a){}@Override public void onActivityResumed(Activity a){}@Override public void onActivityPaused(Activity a){}@Override public void onActivityStopped(Activity a){}@Override public void onActivitySaveInstanceState(Activity a,Bundle b){}
}
