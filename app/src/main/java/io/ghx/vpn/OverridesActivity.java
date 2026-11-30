package io.ghx.vpn;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import io.ghx.vpn.core.ConfigOverrides;
import io.ghx.vpn.core.OverrideStore;
import io.ghx.vpn.ui.BaseActivity;
import io.ghx.vpn.ui.L10n;
import io.ghx.vpn.ui.Ui;

/** Preference editor only: never initializes, starts or reloads the core. */
public final class OverridesActivity extends BaseActivity {
    private OverrideStore store;
    private ConfigOverrides data = ConfigOverrides.empty();
    private ScrollView scroll;
    private AlertDialog editor;
    private EditText input;
    private String editing;
    private String loadError;
    private String t(String z,String e){return L10n.t(this,z,e);}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);store=new OverrideStore(this);
        try{data=store.snapshot();}catch(RuntimeException e){loadError=t("覆写数据无法读取，请重置覆写后再编辑。订阅不会被删除。","Overrides could not be read. Reset overrides to edit; subscriptions are not deleted.");}
        setContentView(build());
        if(state!=null){restoreScroll(state.getInt("scroll",0));String key=state.getString("edit_key");if(key!=null&&loadError==null)open(ConfigOverrides.field(key),state.getString("edit_text"));}
    }
    @Override protected void onSaveInstanceState(Bundle out){
        if(scroll!=null)out.putInt("scroll",scroll.getScrollY());
        if(editor!=null&&editor.isShowing()&&editing!=null){out.putString("edit_key",editing);if(input!=null)out.putString("edit_text",input.getText().toString());}
        super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy(){if(editor!=null)editor.dismiss();super.onDestroy();}
    private View build(){
        scroll=new ScrollView(this);scroll.setFillViewport(true);
        LinearLayout root=Ui.column(this);int pad=Ui.dp(this,16);root.setPadding(pad,pad,pad,Ui.dp(this,28));scroll.addView(root);
        TextView back=Ui.chip(this,t("‹ 设置","‹ Settings"),false);back.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){finish();}});root.addView(back);
        TextView title=Ui.text(this,t("覆写","Overrides"),23,Ui.TEXT);title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);title.setPadding(0,pad,0,pad);root.addView(title);
        TextView note=Ui.text(this,t("不修改 = 不添加该项覆写，沿用轻连生成的运行配置（不一定是订阅原值）。混合端口默认 7890、局域网默认关闭，DNS 默认使用轻连 FakeIP 配置；控制接口默认仅本机随机端口和密钥。\n每项保存后，在下次手动连接或其它手动配置重载时生效，不会自动启动或重连 VPN。","Unchanged adds no override and keeps the generated app configuration, not necessarily the original subscription value. Defaults: mixed 7890, LAN off, app FakeIP DNS, randomized authenticated loopback controller.\nSaved changes apply at the next manual connection or other manual configuration reload. Saving never starts or reconnects the VPN."),12,Ui.TEXT_DIM);root.addView(note);
        if(loadError!=null)root.addView(Ui.text(this,loadError,14,Ui.ERR));
        boolean dns=false;
        root.addView(heading(t("常规","General")));
        for(final ConfigOverrides.Field f:ConfigOverrides.FIELDS){
            if(f.dns()&&!dns){root.addView(heading("DNS"));dns=true;}
            boolean ignored=f.dns()&&!f.key.equals("dns.enable")&&data.has("dns.enable")&&!data.bool("dns.enable",true);
            LinearLayout row=Ui.column(this);row.setMinimumHeight(Ui.dp(this,64));row.setPadding(Ui.dp(this,12),Ui.dp(this,12),Ui.dp(this,12),Ui.dp(this,12));row.setBackground(Ui.surface(this,16));
            row.addView(Ui.text(this,t(f.zh,f.en),15,Ui.TEXT));
            TextView val=Ui.text(this,summary(f),13,ignored?Ui.TEXT_DIM:data.has(f.key)?Ui.ACCENT_TEXT:Ui.TEXT_DIM);val.setPadding(0,Ui.dp(this,5),0,0);row.addView(val);
            if(ignored)row.addView(Ui.text(this,t("内置 DNS 模式下暂不生效；保存值保留","Inactive under built-in DNS; saved value retained"),11,Ui.TEXT_DIM));
            row.setEnabled(loadError==null&&!ignored);row.setFocusable(true);row.setAlpha(ignored?.60f:1f);
            row.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){open(f,null);}});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=Ui.dp(this,6);root.addView(row,lp);
        }
        TextView reset=Ui.chip(this,t("重置全部覆写","Reset all overrides"),false);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=pad;root.addView(reset,rp);
        reset.setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){AlertDialog d=new AlertDialog.Builder(OverridesActivity.this).setTitle(t("重置全部覆写？","Reset all overrides?"))
            .setMessage(t("仅把本页所有项恢复为“不修改”，包括已迁移的混合端口和局域网设置。不会删除订阅、节点选择、壁纸或其它设置，也不会重连 VPN。","Only this page is reset to Unchanged, including migrated mixed-port/LAN preferences. Subscriptions, selection, wallpaper and other settings remain. The VPN is not reconnected."))
            .setNegativeButton(t("取消","Cancel"),null).setPositiveButton(t("重置","Reset"),new DialogInterface.OnClickListener(){@Override public void onClick(DialogInterface d,int w){try{data=store.reset();loadError=null;rebuild();saved();}catch(RuntimeException e){error();}}}).show();Ui.tintDialog(d);}});
        return scroll;
    }
    private TextView heading(String s){TextView v=Ui.text(this,s,14,Ui.TEXT_DIM);v.setPadding(0,Ui.dp(this,22),0,Ui.dp(this,4));return v;}
    private String summary(ConfigOverrides.Field f){
        String raw=data.raw(f.key);if(raw==null)return t("不修改","Unchanged");
        if(f.sensitive())return raw.isEmpty()?t("空值（清除）","Empty (clear)"):t("已设置 · 内容隐藏","Configured · Hidden");
        if(f.key.equals("dns.enable"))return raw.equals("false")?t("使用内置 DNS","Built-in DNS"):t("强制启用","Force enable");
        if(f.type==ConfigOverrides.BOOL)return raw.equals("true")?t("启用","Enabled"):t("禁用","Disabled");
        if(f.type==ConfigOverrides.LIST)return ((java.util.List<?>)data.value(f.key)).size()+t(" 项"," items");
        if(f.type==ConfigOverrides.MAP)return ((java.util.Map<?,?>)data.value(f.key)).size()+t(" 项"," entries");
        return raw.isEmpty()?t("空值（清除）","Empty (clear)"):raw.length()>90?raw.substring(0,90)+"…":raw;
    }
    private void open(final ConfigOverrides.Field f,String draft){
        if(editor!=null&&editor.isShowing())return;
        editing=f.key;input=null;
        if(f.type==ConfigOverrides.BOOL||f.type==ConfigOverrides.CHOICE){
            final String[] values=f.type==ConfigOverrides.BOOL?new String[]{"true","false"}:f.choices;
            String[] labels=new String[values.length+1];labels[0]=t("不修改","Unchanged");int checked=0;
            for(int i=0;i<values.length;i++){
                labels[i+1]=f.key.equals("dns.enable")?(values[i].equals("true")?t("强制启用","Force enable"):t("使用内置 DNS","Built-in DNS")):f.type==ConfigOverrides.BOOL?(values[i].equals("true")?t("启用","Enabled"):t("禁用","Disabled")):values[i];
                if(values[i].equals(data.raw(f.key)))checked=i+1;
            }
            LinearLayout hint=Ui.column(this);hint.setPadding(Ui.dp(this,24),Ui.dp(this,8),Ui.dp(this,24),Ui.dp(this,8));hint.addView(Ui.text(this,t(f.hint,f.hintEn),12,Ui.TEXT_DIM));
            editor=new AlertDialog.Builder(this).setTitle(t(f.zh,f.en)).setView(hint).setSingleChoiceItems(labels,checked,new DialogInterface.OnClickListener(){@Override public void onClick(DialogInterface d,int which){commit(f,which==0?null:values[which-1]);}}).setNegativeButton(t("取消","Cancel"),null).create();
        }else{
            LinearLayout box=Ui.column(this);box.setPadding(Ui.dp(this,22),Ui.dp(this,8),Ui.dp(this,22),Ui.dp(this,8));
            box.addView(Ui.text(this,t(f.hint,f.hintEn),12,Ui.TEXT_DIM));
            input=new EditText(this);input.setContentDescription(t(f.zh,f.en));input.setTextColor(Ui.TEXT);input.setHintTextColor(Ui.TEXT_DIM);input.setTextSize(15);input.setSaveEnabled(false);
            boolean multi=f.type==ConfigOverrides.LIST||f.type==ConfigOverrides.MAP;
            input.setInputType(f.type==ConfigOverrides.PORT?InputType.TYPE_CLASS_NUMBER:InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|(multi?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));
            input.setSingleLine(!multi);if(multi){input.setMinLines(3);input.setMaxLines(8);input.setGravity(android.view.Gravity.TOP);}
            input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(ConfigOverrides.MAX_TEXT)});
            if(f.sensitive()){input.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());if(android.os.Build.VERSION.SDK_INT>=26)input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);}
            input.setText(draft!=null?draft:data.raw(f.key)==null?"":data.raw(f.key));Ui.tintControl(input);box.addView(input,new LinearLayout.LayoutParams(-1,-2));
            if(f.sensitive()){final android.widget.CheckBox reveal=new android.widget.CheckBox(this);reveal.setText(t("显示内容","Show content"));Ui.tintControl(reveal);box.addView(reveal);reveal.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener(){@Override public void onCheckedChanged(android.widget.CompoundButton b,boolean on){if(input!=null)input.setTransformationMethod(on?null:android.text.method.PasswordTransformationMethod.getInstance());}});}
            ScrollView body=new ScrollView(this);body.addView(box);
            editor=new AlertDialog.Builder(this).setTitle(t(f.zh,f.en)).setView(body).setNegativeButton(t("取消","Cancel"),null).setNeutralButton(t("不修改","Unchanged"),null).setPositiveButton(t("保存","Save"),null).create();
        }
        editor.setOnDismissListener(new DialogInterface.OnDismissListener(){@Override public void onDismiss(DialogInterface d){editor=null;input=null;editing=null;}});
        if(f.sensitive())editor.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        editor.show();Ui.tintDialog(editor);
        if(input!=null){editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){commit(f,input.getText().toString());}});editor.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener(){@Override public void onClick(View v){commit(f,null);}});}
    }
    private void commit(ConfigOverrides.Field f,String value){
        try{data=store.set(f.key,value);if(editor!=null)editor.dismiss();rebuild();saved();}
        catch(IllegalArgumentException e){String msg=f.sensitive()?t("格式无效，或与远程 / 跨域控制接口设置冲突；请检查输入和字段说明。","Invalid format or conflicting remote/CORS settings; check input and field help."):e.getMessage();if(input!=null)input.setError(msg);else Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
        catch(RuntimeException e){error();}
    }
    private void error(){Toast.makeText(this,t("未能保存，请重试","Could not save; please retry"),Toast.LENGTH_LONG).show();}
    private void saved(){Toast.makeText(this,t("已保存 · 下次手动连接 / 重载生效","Saved · Applies on next manual connection / reload"),Toast.LENGTH_SHORT).show();}
    private void rebuild(){int y=scroll==null?0:scroll.getScrollY();setContentView(build());restoreScroll(y);}
    private void restoreScroll(final int y){scroll.post(new Runnable(){@Override public void run(){scroll.scrollTo(0,y);}});}
}
