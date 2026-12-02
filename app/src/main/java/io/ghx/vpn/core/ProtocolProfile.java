package io.ghx.vpn.core;
import android.content.Context;
import org.json.JSONObject;

/** Separate from mihomo subscriptions. Never exported or used on boot. */
public final class ProtocolProfile {
    public static final int L2TP=0,IKE_PSK=1,IKE_EAP=2;
    public int type=IKE_PSK;
    public String server="",identity="",username="",password="",psk="",caPem="";
    public void validate(){
        if(type!=IKE_PSK && type!=IKE_EAP)throw new IllegalArgumentException("当前版本仅接入 IKEv2/IPsec；L2TP 尚未完成 / Only IKEv2/IPsec is implemented");
        if(server==null||identity==null||username==null||password==null||psk==null||caPem==null)throw new IllegalArgumentException("配置字段不完整 / Incomplete profile");
        String host=server.trim();
        if(!validServer(host))throw new IllegalArgumentException("服务器填写域名或 IP，不要填写 URL、端口或路径 / Enter a hostname or IP, without URL, port or path");
        if(identity.length()>1024||username.length()>1024||password.length()>4096||psk.length()>4096||caPem.length()>65536)throw new IllegalArgumentException("字段过长 / Field too long");
        if(type==IKE_PSK && psk.isEmpty())throw new IllegalArgumentException("请输入预共享密钥 / Pre-shared key required");
        if(type==IKE_EAP && (username.trim().isEmpty()||password.isEmpty()))throw new IllegalArgumentException("请输入用户名和密码 / Username and password required");
        if(identity.trim().isEmpty()||!identity.equals(identity.trim())||controls(identity))throw new IllegalArgumentException("请填写服务商指定的 IKE 本地标识，不含空白首尾 / Enter the provider's IKE local identity, without surrounding whitespace");
    }
    private static boolean controls(String s){for(int i=0;i<s.length();i++)if(Character.isISOControl(s.charAt(i)))return true;return false;}
    private static boolean validServer(String s){
        if(s.isEmpty()||s.length()>253||controls(s))return false;
        if(s.indexOf(':')>=0){
            // Numeric IPv6 only: this never performs a hostname lookup.
            if(!s.matches("[0-9a-fA-F:]+(?:[0-9.]+)?"))return false;
            try{return java.net.InetAddress.getByName(s) instanceof java.net.Inet6Address;}catch(Exception invalid){return false;}
        }
        if(s.matches("[0-9.]+")){
            String[] parts=s.split("\\.",-1);if(parts.length!=4)return false;
            for(String part:parts){if(part.isEmpty()||part.length()>3)return false;try{if(Integer.parseInt(part)>255)return false;}catch(NumberFormatException e){return false;}}return true;
        }
        if(!s.matches("[a-zA-Z0-9.-]+"))return false;
        String value=s.endsWith(".")?s.substring(0,s.length()-1):s;
        for(String label:value.split("\\.",-1))if(label.isEmpty()||label.length()>63||label.startsWith("-")||label.endsWith("-"))return false;
        return true;
    }
    public void save(Context c){
        validate();try{
            JSONObject o=new JSONObject();o.put("type",type);o.put("server",server.trim());o.put("identity",identity);o.put("username",username);o.put("password",password);o.put("psk",psk);o.put("caPem",caPem);
            String encrypted=SecretStore.seal("protocol-profile",o.toString());
            if(!c.getSharedPreferences("protocol-profile",0).edit().putString("sealed",encrypted).commit())throw new Exception();
        }catch(Exception e){throw new IllegalStateException("无法安全保存 VPN 配置 / Cannot securely save VPN profile");}
    }
    public static ProtocolProfile load(Context c){
        ProtocolProfile p=new ProtocolProfile();String s=c.getSharedPreferences("protocol-profile",0).getString("sealed","");if(s.isEmpty())return p;
        try{JSONObject o=new JSONObject(SecretStore.open("protocol-profile",s));p.type=o.getInt("type");p.server=o.optString("server");p.identity=o.optString("identity");p.username=o.optString("username");p.password=o.optString("password");p.psk=o.optString("psk");p.caPem=o.optString("caPem");return p;}
        catch(Exception e){throw new IllegalStateException("无法读取本机 VPN 配置，请重新输入 / Cannot decrypt this device's VPN profile");}
    }
    /** Empty secret fields retain a secret only for the same authenticated endpoint/account. */
    public void keepUnchangedSecrets(ProtocolProfile previous){
        if(previous==null||type!=previous.type||!server.trim().equals(previous.server.trim())||!identity.equals(previous.identity))return;
        if(type==IKE_PSK && psk.isEmpty())psk=previous.psk;
        if(type==IKE_EAP && password.isEmpty() && username.equals(previous.username) && caPem.trim().equals(previous.caPem.trim()))password=previous.password;
    }
    public static boolean exists(Context c){return !c.getSharedPreferences("protocol-profile",0).getString("sealed","").isEmpty();}
}
