package io.ghx.vpn.ui;

import android.content.Context;
import android.os.Build;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import io.ghx.vpn.core.*;

/** Settings-only form: saving is local and never provisions, starts or stops a VPN. */
public final class ProtocolEditor extends LinearLayout {
    private final RadioGroup auth;
    private final EditText server,identity,username,password,psk,ca;
    private final LinearLayout pskBox,eapBox;
    private final TextView message;
    private final int pskId=View.generateViewId(),eapId=View.generateViewId();
    private String t(String zh,String en){return L10n.t(getContext(),zh,en);}
    public ProtocolEditor(Context c){
        super(c);setOrientation(VERTICAL);setSaveEnabled(false);setSaveFromParentEnabled(false);
        addView(Ui.text(c,t("认证方式","Authentication"),12,Ui.TEXT_MID));
        auth=new RadioGroup(c);auth.setOrientation(VERTICAL);
        RadioButton shared=new RadioButton(c);shared.setId(pskId);shared.setText(t("预共享密钥（PSK）","Pre-shared key (PSK)"));shared.setTextColor(Ui.TEXT);Ui.tintControl(shared);auth.addView(shared);
        RadioButton account=new RadioButton(c);account.setId(eapId);account.setText(t("用户名 / 密码（EAP-MSCHAPv2）","Username / password (EAP-MSCHAPv2)"));account.setTextColor(Ui.TEXT);Ui.tintControl(account);auth.addView(account);addView(auth);
        server=field(this,t("服务器域名或 IP（不含端口）","Server hostname or IP (no port)"),"server",253,false,false);
        identity=field(this,t("IKE 本地标识（由服务商提供）","IKE local identity (from provider)"),"identity",1024,false,false);
        pskBox=Ui.column(c);addView(pskBox);
        psk=field(pskBox,t("预共享密钥（原文，不是 Base64）","Pre-shared key (literal text, not Base64)"),"psk",4096,true,false);
        eapBox=Ui.column(c);addView(eapBox);
        username=field(eapBox,t("用户名","Username"),"username",1024,false,false);
        password=field(eapBox,t("密码","Password"),"password",4096,true,false);
        ca=field(eapBox,t("CA 证书 PEM（可选）","CA certificate PEM (optional)"),"ca",65536,false,true);
        eapBox.addView(Ui.text(c,t("CA 留空使用 Android 系统信任库；自签名服务请填服务商的 CA。不会跳过服务器证书验证。","Blank CA uses Android system trust roots; private/self-signed deployments need the provider's CA. Server certificate verification is never disabled."),12,Ui.TEXT_MID));
        addView(Ui.text(c,t("密钥留空仅在认证方式、服务器、IKE 标识（及用户名、CA）均未变时保留原密钥。修改这些字段后请重新输入密钥。仅保存一份独立配置，不修改订阅。","Blank secrets retain the saved value only when authentication, server, IKE identity (and username/CA) are unchanged. Re-enter secrets after changing them. One independent profile is stored; subscriptions are unchanged."),12,Ui.TEXT_MID));
        message=Ui.text(c,"",12,Ui.TEXT_MID);addView(message);
        auth.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener(){public void onCheckedChanged(RadioGroup group,int id){updateAuth();}});
        auth.check(pskId);
        try {
            ProtocolProfile p=ProtocolProfile.load(c);
            server.setText(p.server);identity.setText(p.identity);username.setText(p.username);ca.setText(p.caPem);
            auth.check(p.type==ProtocolProfile.IKE_EAP?eapId:pskId);
            if(!p.psk.isEmpty())psk.setHint(t("已加密保存；留空保留","Stored encrypted; blank retains"));
            if(!p.password.isEmpty())password.setHint(t("已加密保存；留空保留","Stored encrypted; blank retains"));
            if(p.type==ProtocolProfile.L2TP)message.setText(t("旧 L2TP 草稿尚不支持连接；不会自动转换。","Old L2TP draft is not supported and is not automatically converted."));
        }catch(RuntimeException error){message.setText(t("本机旧配置无法解密；重新填写并保存可替换它。","Saved profile cannot be decrypted; re-enter and save to replace it."));}
        updateAuth();
    }
    private EditText field(LinearLayout parent,String label,String tag,int max,boolean secret,boolean multiline){
        TextView title=Ui.text(getContext(),label,12,Ui.TEXT_MID);title.setPadding(0,Ui.dp(getContext(),12),0,0);parent.addView(title);
        EditText e=new EditText(getContext());e.setTag(tag);e.setContentDescription(label);e.setSaveEnabled(false);e.setSaveFromParentEnabled(false);
        int type=InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
        if(secret)type|=InputType.TYPE_TEXT_VARIATION_PASSWORD;else if(multiline)type|=InputType.TYPE_TEXT_FLAG_MULTI_LINE;else type|=InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
        e.setInputType(type);
        if(multiline){e.setMinLines(3);e.setMaxLines(7);}else e.setSingleLine(true);
        // setSingleLine may replace the transformation, so masking must be applied last.
        if(secret)e.setTransformationMethod(android.text.method.PasswordTransformationMethod.getInstance());
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});e.setTextColor(Ui.TEXT);e.setHintTextColor(Ui.TEXT_DIM);
        if(Build.VERSION.SDK_INT>=26){e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);e.setImeOptions(e.getImeOptions()|android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);}
        Ui.tintControl(e);parent.addView(e,new LinearLayout.LayoutParams(-1,-2));return e;
    }
    private void updateAuth(){boolean shared=auth.getCheckedRadioButtonId()==pskId;pskBox.setVisibility(shared?VISIBLE:GONE);eapBox.setVisibility(shared?GONE:VISIBLE);}
    public ProtocolProfile read(){
        ProtocolProfile p=new ProtocolProfile();p.type=auth.getCheckedRadioButtonId()==pskId?ProtocolProfile.IKE_PSK:ProtocolProfile.IKE_EAP;
        p.server=server.getText().toString().trim();p.identity=identity.getText().toString();
        if(p.type==ProtocolProfile.IKE_PSK)p.psk=psk.getText().toString();
        else {p.username=username.getText().toString();p.password=password.getText().toString();p.caPem=ca.getText().toString().trim();}
        if((p.type==ProtocolProfile.IKE_PSK&&p.psk.isEmpty())||(p.type==ProtocolProfile.IKE_EAP&&p.password.isEmpty()))p.keepUnchangedSecrets(ProtocolProfile.load(getContext()));
        p.validate();return p;
    }
    public void save()throws Exception {
        ProtocolProfile p=read();
        try{Ikev2Backend.build(p);}catch(Exception error){throw new IllegalArgumentException(t("IKEv2 参数或 CA 证书无效，请检查服务商配置。","Invalid IKEv2 parameters or CA certificate; check provider configuration."));}
        p.save(getContext());clearSecrets();
        psk.setHint(p.type==ProtocolProfile.IKE_PSK?t("已保存；留空保留原密钥","Saved; blank retains existing key"):"");
        password.setHint(p.type==ProtocolProfile.IKE_EAP?t("已保存；留空保留原密码","Saved; blank retains existing password"):"");
        message.setText(t("已加密保存。没有申请系统授权，也没有连接。","Saved encrypted. No system consent requested and no connection started."));
    }
    public void clearSecrets(){password.setText("");psk.setText("");}
}
