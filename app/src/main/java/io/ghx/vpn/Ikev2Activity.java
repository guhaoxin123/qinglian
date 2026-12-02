package io.ghx.vpn;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import io.ghx.vpn.core.*;
import io.ghx.vpn.svc.TunnelService;
import io.ghx.vpn.ui.*;

/** Separate platform VPN. Opening, saving, rotation and permission cancellation never connect. */
public final class Ikev2Activity extends BaseActivity {
    private static final int CONSENT=730;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private ProtocolEditor editor;
    private TextView state,connect,disconnect;
    private AlertDialog confirmation;
    private boolean pending,resumed;
    private long lease;
    private String t(String zh,String en){return L10n.t(this,zh,en);}
    private String localized(String s){int i=s.indexOf(" / ");return i<0?s:L10n.t(this,s.substring(0,i),s.substring(i+3));}
    private final Runnable tick=new Runnable(){public void run(){if(resumed){refresh();handler.postDelayed(this,2000);}}};
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        LinearLayout box=Ui.column(this);int pad=Ui.dp(this,16);box.setPadding(pad,pad,pad,pad*2);scroll.addView(box);
        TextView back=Ui.chip(this,t("‹ 返回","‹ Back"),false);box.addView(back);back.setOnClickListener(new View.OnClickListener(){public void onClick(View v){finish();}});
        box.addView(Ui.text(this,"IKEv2 / IPsec",22,Ui.TEXT));
        box.addView(Ui.text(this,t("独立系统 VPN（Android 11+）。与首页代理 VPN 不能同时使用；不应用代理订阅、规则、节点选择、排除应用和代理流量统计。L2TP/IPsec 尚未完成，当前不提供连接。","Separate Android 11+ system VPN, mutually exclusive with the proxy VPN. Proxy subscriptions, rules, node selection, app exclusions and proxy traffic statistics do not apply. L2TP/IPsec is not implemented."),13,Ui.TEXT_MID));
        this.state=Ui.text(this,"",14,Ui.TEXT);this.state.setPadding(0,pad,0,pad);box.addView(this.state);
        if(!Ikev2Backend.supported(this)){
            this.state.setText(t("此设备不支持系统 IKEv2，未申请授权或创建连接。","System IKEv2 is unavailable; no consent or connection requested."));setContentView(scroll);return;
        }
        editor=new ProtocolEditor(this);box.addView(editor);
        TextView save=button(box,t("仅保存配置（不连接）","Save only (do not connect)"),"save");
        save.setOnClickListener(new View.OnClickListener(){public void onClick(View v){try{editor.save();refresh();toast(t("已保存，没有连接","Saved without connecting"));}catch(Exception error){toast(error instanceof IllegalArgumentException||error instanceof IllegalStateException?localized(error.getMessage()==null?"":error.getMessage()):t("配置无效，未保存","Invalid profile; not saved"));}}});
        connect=button(box,t("连接已保存的配置…","Connect saved profile…"),"connect");
        connect.setOnClickListener(new View.OnClickListener(){public void onClick(View v){confirmConnect();}});
        disconnect=button(box,t("停止 IKEv2","Stop IKEv2"),"disconnect");
        disconnect.setOnClickListener(new View.OnClickListener(){public void onClick(View v){cancelPending();try{Ikev2Backend.stop(Ikev2Activity.this);toast(t("已请求系统停止 IKEv2","Asked Android to stop IKEv2"));}catch(RuntimeException error){toast(t("未能停止，请在系统 VPN 设置中检查","Could not stop; check Android VPN settings"));}refresh();}});
        TextView settings=button(box,t("查看系统 VPN 状态","Open Android VPN settings"),"system");
        settings.setOnClickListener(new View.OnClickListener(){public void onClick(View v){try{startActivity(new Intent(android.provider.Settings.ACTION_VPN_SETTINGS));}catch(RuntimeException error){toast(t("无法打开系统 VPN 设置","Cannot open Android VPN settings"));}}});
        box.addView(Ui.text(this,t("先保存，再连接。连接按钮只使用已保存配置，不会使用未保存的编辑内容。退出会清空未保存的密码。Android 11/12 无公开接口读取精确状态，请查看系统 VPN。","Save before connecting. Connect uses the saved profile, never unsaved edits. Leaving clears unsaved passwords. Android 11/12 cannot expose exact per-app VPN state; consult Android VPN settings."),12,Ui.TEXT_MID));
        setContentView(scroll);refresh();
    }
    private TextView button(LinearLayout box,String text,String tag){TextView v=Ui.chip(this,text,false);v.setTag(tag);v.setMinHeight(Ui.dp(this,48));box.addView(v);Ui.margin(this,v,0,10,0,0);return v;}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void refresh(){
        if(state==null)return;
        state.setText(localized(Ikev2Backend.status(this)));
        if(connect!=null){boolean proxy=TunnelService.isRunning()||TunnelService.isStarting();connect.setEnabled(!pending&&!proxy&&!ProtocolGuard.busy(this)&&ProtocolProfile.exists(this));disconnect.setEnabled(!proxy);}
    }
    private void confirmConnect(){
        if(pending||confirmation!=null)return;
        try{Ikev2Backend.build(ProtocolProfile.load(this));}catch(Exception error){toast(t("请先保存有效配置；没有连接","Save a valid profile first; no connection started"));return;}
        confirmation=new AlertDialog.Builder(this).setTitle(t("连接 IKEv2/IPsec？","Connect IKEv2/IPsec?"))
            .setMessage(t("将使用已保存的配置交由 Android 连接，并可能替换其他应用的 VPN。代理规则和排除应用不适用。未保存的编辑内容不会使用。","Android will connect using the saved profile and may replace another app's VPN. Proxy rules and app exclusions do not apply. Unsaved edits are not used."))
            .setNegativeButton(t("取消","Cancel"),null).setPositiveButton(t("确认连接","Connect"),new android.content.DialogInterface.OnClickListener(){public void onClick(android.content.DialogInterface d,int which){beginConnect();}}).create();
        confirmation.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        confirmation.setOnDismissListener(new android.content.DialogInterface.OnDismissListener(){public void onDismiss(android.content.DialogInterface d){confirmation=null;}});confirmation.show();Ui.tintDialog(confirmation);
    }
    private void beginConnect(){
        if(pending)return;lease=ProtocolGuard.claim(this,"ikev2");
        if(lease==0L){toast(t("请先停止另一条 VPN 或等待当前请求结束","Stop the other VPN or wait for the pending request"));refresh();return;}
        try{
            Intent consent=Ikev2Backend.provision(this,ProtocolProfile.load(this),lease);
            pending=true;editor.clearSecrets();
            if(consent!=null)startActivityForResult(consent,CONSENT);else startAuthorized();
        }catch(Exception error){cancelPending();toast(t("系统未接受配置，请检查认证信息与系统 VPN 设置；未启动连接","Android did not accept the profile; check credentials and VPN settings. No connection started."));}
        refresh();
    }
    private void startAuthorized(){
        if(!pending||lease==0L)return;
        long token=lease;pending=false;lease=0L;
        try{Ikev2Backend.start(this,token);toast(t("已请求系统连接，结果请看状态栏或系统 VPN","Connection requested; check status or Android VPN"));}
        catch(RuntimeException error){toast(t("连接请求失败或已过期，请检查系统 VPN","Request failed or expired; check Android VPN"));}
        finally{ProtocolGuard.release("ikev2",token);}refresh();
    }
    private void cancelPending(){pending=false;ProtocolGuard.release("ikev2",lease);lease=0L;}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(request!=CONSENT)return;
        if(result==RESULT_OK&&pending&&lease!=0L)startAuthorized();
        else {cancelPending();toast(t("未授权或请求已失效，没有启动连接","Consent cancelled or request expired; no connection started"));refresh();}
    }
    @Override protected void onResume(){super.onResume();if(isAppearanceRecreating())return;resumed=true;handler.removeCallbacks(tick);tick.run();}
    @Override protected void onPause(){resumed=false;handler.removeCallbacks(tick);super.onPause();}
    @Override protected void onStop(){if(editor!=null)editor.clearSecrets();super.onStop();}
    @Override protected void onDestroy(){cancelPending();if(confirmation!=null)confirmation.dismiss();if(editor!=null)editor.clearSecrets();handler.removeCallbacksAndMessages(null);super.onDestroy();}
}
