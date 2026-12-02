package io.ghx.vpn.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import io.ghx.vpn.core.*;

/** Settings-only editor; remote content and selected nodes are never modified here. */
public final class ProfileEditor {
    public interface Saved { void saved(Profile profile); }
    public static AlertDialog show(final Activity a,final SubscriptionManager manager,final Profile profile,final Saved callback) {
        final boolean adding=profile==null;
        final int[] minutes={adding?new Prefs(a).autoUpdateMinutes():profile.autoUpdateMinutes};
        final AlertDialog[] child={null};
        ScrollView scroll=new ScrollView(a);LinearLayout box=Ui.column(a);int pad=Ui.dp(a,20);box.setPadding(pad,0,pad,pad);scroll.addView(box);
        final EditText name=field(a,box,L10n.t(a,"名称","Name"),adding?"":profile.name,InputType.TYPE_CLASS_TEXT);
        final EditText url=field(a,box,L10n.t(a,"订阅地址（本地配置可留空）","URL (optional for local profiles)"),adding?"":profile.url,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        final EditText identity=field(a,box,L10n.t(a,"Age 私钥（可选）","Age identity (optional)"),"",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        identity.setHint(!adding && profile.ageSecret!=null && !profile.ageSecret.isEmpty()?L10n.t(a,"已安全保存；留空保持不变","Stored securely; blank keeps existing key"):"AGE-SECRET-KEY-1…");
        identity.setSaveEnabled(false);if(android.os.Build.VERSION.SDK_INT>=26)identity.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        final CheckBox remove=new CheckBox(a);remove.setText(L10n.t(a,"移除已保存的 Age 私钥","Remove saved Age identity"));remove.setTextColor(Ui.TEXT);Ui.tintControl(remove);
        if(!adding && profile.ageSecret!=null && !profile.ageSecret.isEmpty())box.addView(remove);
        box.addView(Ui.text(a,L10n.t(a,"支持 age v1 X25519（二进制 / 文本装甲）。私钥仅在本机加密保存，不导出；解密后的订阅缓存仍保存在应用私有目录。Android 8+。","age v1 X25519 (binary/armor), Android 8+. Identity encrypted locally, never exported. Decrypted subscription cache remains in app-private storage."),12,Ui.TEXT_MID));
        final TextView period=Ui.chip(a,"",false);period.setPadding(0,pad,0,pad);
        period.setText(L10n.t(a,"自动更新（分钟）：","Auto update (minutes): ")+minutes[0]);box.addView(period);
        period.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){child[0]=IntervalDialog.show(a,minutes[0],new IntervalDialog.Saved(){@Override public void save(int value){minutes[0]=value;period.setText(L10n.t(a,"自动更新（分钟）：","Auto update (minutes): ")+value);}});}});
        box.addView(Ui.text(a,L10n.t(a,"0 = 关闭。保存不会重载 VPN；已有缓存保留，刷新成功后替换。设置中的全局暂停仍然有效。","0 = Off. Saving never reloads VPN; cached content is replaced only after successful refresh. Global update pause still applies."),12,Ui.TEXT_DIM));
        final AlertDialog d=new AlertDialog.Builder(a).setTitle(L10n.t(a,adding?"添加订阅":"编辑配置",adding?"Add subscription":"Edit profile"))
            .setView(scroll).setNegativeButton(L10n.t(a,"取消","Cancel"),null).setPositiveButton(L10n.t(a,"保存","Save"),null).create();
        d.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        DialogLifetime.bind(a,d,new Runnable(){@Override public void run(){identity.setText("");if(child[0]!=null)child[0].dismiss();}});
        d.show();Ui.tintDialog(d);
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){
            try {
                String entered=identity.getText().toString().trim();
                if(remove.isChecked() && !entered.isEmpty()){identity.setError(L10n.t(a,"移除与更换不能同时选择","Choose remove or replace, not both"));return;}
                String key=remove.isChecked()?"":entered.isEmpty()?(adding?"":null):entered;
                String label=name.getText().toString().trim();if(adding&&label.isEmpty())label=L10n.t(a,"订阅 ","Subscription ")+(manager.list().size()+1);
                Profile result=manager.editProfile(adding?null:profile.id,label,url.getText().toString(),key,minutes[0]);
                identity.setText("");d.dismiss();callback.saved(result);
            }catch(RuntimeException e){name.setError(L10n.message(a,e.getMessage()));}
        }});
        return d;
    }
    private static EditText field(Activity a,LinearLayout box,String label,String value,int type){
        TextView title=Ui.text(a,label,12,Ui.TEXT_MID);title.setPadding(0,Ui.dp(a,16),0,0);box.addView(title);
        EditText e=new EditText(a);e.setSingleLine(true);e.setInputType(type);e.setText(value==null?"":value);e.setTextColor(Ui.TEXT);e.setHintTextColor(Ui.TEXT_DIM);Ui.tintControl(e);box.addView(e);return e;
    }
}
