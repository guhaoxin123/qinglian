package io.ghx.vpn.core;
import android.content.Context;
import android.content.Intent;
import android.net.Ikev2VpnProfile;
import android.net.VpnManager;
import android.os.Build;
import java.security.cert.X509Certificate;
import java.security.cert.CertificateFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import io.ghx.vpn.svc.TunnelService;

/** Public Android 11+ backend. Only the explicit connect flow may provision/start a profile. */
public final class Ikev2Backend {
    private Ikev2Backend(){}
    public static boolean supported(Context c){return Build.VERSION.SDK_INT>=30&&c.getPackageManager().hasSystemFeature("android.software.ipsec_tunnels");}
    private static VpnManager manager(Context c){
        if(!supported(c))throw new IllegalStateException("此设备不支持系统 IKEv2（需要 Android 11+） / System IKEv2 requires Android 11+ and IPsec tunnels");
        VpnManager m=c.getSystemService(VpnManager.class);
        if(m==null)throw new IllegalStateException("系统 VPN 服务不可用 / System VPN service unavailable");return m;
    }
    public static Ikev2VpnProfile build(ProtocolProfile p)throws Exception {
        if(Build.VERSION.SDK_INT<30)throw new IllegalStateException("IKEv2 需要 Android 11+ / IKEv2 requires Android 11+");
        p.validate();
        Ikev2VpnProfile.Builder b=new Ikev2VpnProfile.Builder(p.server.trim(),p.identity);
        if(p.type==ProtocolProfile.IKE_PSK)b.setAuthPsk(p.psk.getBytes(StandardCharsets.UTF_8));
        else {
            X509Certificate ca=null;String pem=p.caPem.trim();
            if(!pem.isEmpty()){
                if(!pem.startsWith("-----BEGIN CERTIFICATE-----")||!pem.endsWith("-----END CERTIFICATE-----"))
                    throw new IllegalArgumentException("CA 必须是单张 PEM 证书 / Enter one PEM CA certificate");
                java.util.Collection<? extends java.security.cert.Certificate> certs=CertificateFactory.getInstance("X.509")
                        .generateCertificates(new ByteArrayInputStream(pem.getBytes(StandardCharsets.US_ASCII)));
                if(certs.size()!=1)throw new IllegalArgumentException("仅接受一张 CA 证书 / Enter exactly one CA certificate");
                ca=(X509Certificate)certs.iterator().next();
                if(ca.getBasicConstraints()<0)throw new IllegalArgumentException("需要 CA 证书 / A CA certificate is required");
                ca.checkValidity();boolean[] usage=ca.getKeyUsage();
                if(usage!=null&&(usage.length<=5||!usage[5]))throw new IllegalArgumentException("CA 证书不能签发证书 / CA key usage does not allow certificate signing");
            }
            // Android uses the system trust store when root CA is null; no insecure trust option.
            b.setAuthUsernamePassword(p.username,p.password,ca);
        }
        return b.setBypassable(false).setMetered(true).setMaxMtu(1280).build();
    }
    private static void requireLease(Context c,long token){
        if(!ProtocolGuard.owns("ikev2",token)||TunnelService.isRunning()||TunnelService.isStarting()||ProtocolGuard.platformActive(c))
            throw new IllegalStateException("连接请求已失效或另一个 VPN 尚未停止，请重新操作 / Request expired or another VPN is still active");
    }
    public static Intent provision(Context c,ProtocolProfile p,long token)throws Exception{
        synchronized(ProtocolGuard.class){requireLease(c,token);return manager(c).provisionVpnProfile(build(p));}
    }
    public static void start(Context c,long token){
        synchronized(ProtocolGuard.class){
            try {
                requireLease(c,token);VpnManager m=manager(c);ProtocolGuard.platformRequested(c,true);
                try{if(Build.VERSION.SDK_INT>=33)m.startProvisionedVpnProfileSession();else m.startProvisionedVpnProfile();}
                catch(RuntimeException error){ProtocolGuard.platformRequested(c,false);throw new IllegalStateException("系统未能启动 IKEv2，请检查授权与配置 / Android could not start IKEv2; check consent and profile");}
            }finally{ProtocolGuard.release("ikev2",token);}
        }
    }
    public static void stop(Context c){
        synchronized(ProtocolGuard.class){
            if(TunnelService.isRunning()||TunnelService.isStarting())throw new IllegalStateException("代理 VPN 正在运行；此按钮不会停止它 / Proxy VPN is running; this button will not stop it");
            ProtocolGuard.cancelIkev2();
            manager(c).stopProvisionedVpnProfile();ProtocolGuard.platformRequested(c,false);
        }
    }
    public static String status(Context c){
        if(!supported(c))return "此设备不支持系统 IKEv2（需要 Android 11+） / System IKEv2 unavailable (Android 11+ required)";
        if(Build.VERSION.SDK_INT>=33){try{
            android.net.VpnProfileState s=manager(c).getProvisionedVpnProfileState();
            if(s==null)return "IKEv2 · 未交给系统 / IKEv2 not provisioned";
            int v=s.getState();return v==android.net.VpnProfileState.STATE_CONNECTED?"IKEv2 · 已连接 / IKEv2 connected":v==android.net.VpnProfileState.STATE_CONNECTING?"IKEv2 · 正在连接 / IKEv2 connecting":v==android.net.VpnProfileState.STATE_FAILED?"IKEv2 · 连接失败 / IKEv2 failed":"IKEv2 · 未连接 / IKEv2 disconnected";
        }catch(RuntimeException error){return "IKEv2 · 状态不可用，请查看系统 VPN / IKEv2 state unavailable; see Android VPN";}}
        return ProtocolGuard.platformActive(c)?"IKEv2 · 已请求连接，实际状态请查看系统 VPN / IKEv2 start requested; see Android VPN for actual state":"IKEv2 · 未请求连接 / IKEv2 not started";
    }
}
