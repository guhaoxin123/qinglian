package android.net;
/** JVM-only profile value double, never used for platform/API compatibility claims. */
public final class Ikev2VpnProfile {
 public String server,identity,username,password;public byte[] psk;public java.security.cert.X509Certificate ca;public boolean bypass,metered;public int mtu;
 public static final class Builder {private final Ikev2VpnProfile p=new Ikev2VpnProfile();
 public Builder(String server,String identity){p.server=server;p.identity=identity;}
 public Builder setAuthPsk(byte[] value){p.psk=value;return this;}
 public Builder setAuthUsernamePassword(String u,String pw,java.security.cert.X509Certificate cert){p.username=u;p.password=pw;p.ca=cert;return this;}
 public Builder setBypassable(boolean v){p.bypass=v;return this;}public Builder setMetered(boolean v){p.metered=v;return this;}public Builder setMaxMtu(int v){p.mtu=v;return this;}public Ikev2VpnProfile build(){return p;}}
}
