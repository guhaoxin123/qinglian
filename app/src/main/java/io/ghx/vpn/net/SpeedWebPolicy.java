package io.ghx.vpn.net;
import java.net.URI;
/** No user-supplied URLs, private hosts, file/content schemes or external-app navigation. */
public final class SpeedWebPolicy {
 public static final String HOME="https://speed.cloudflare.com/";
 private SpeedWebPolicy(){}
 private static URI secure(String value){try{if(value==null||value.length()>8192)return null;URI u=new URI(value);if(!"https".equalsIgnoreCase(u.getScheme())||u.getUserInfo()!=null||u.getHost()==null||(u.getPort()!=-1&&u.getPort()!=443))return null;return u;}catch(Exception e){return null;}}
 public static boolean navigation(String value){URI u=secure(value);return u!=null&&"speed.cloudflare.com".equalsIgnoreCase(u.getHost());}
 public static boolean resource(String value){URI u=secure(value);if(u==null)return false;String h=u.getHost().toLowerCase(java.util.Locale.ROOT);return h.equals("cloudflare.com")||h.endsWith(".cloudflare.com")||h.equals("static.cloudflareinsights.com");}
}
