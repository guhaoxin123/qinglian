package android.net;
/** JVM-only counter. Does not have sockets, Android services, native code or VPN operations. */
public final class VpnManager {
 public int provisioned,startedModern,startedLegacy,stopped,read;public boolean failProvision,failStart,failStop,failRead;public android.content.Intent consent=new android.content.Intent();public VpnProfileState state;public Ikev2VpnProfile profile;
 public android.content.Intent provisionVpnProfile(Ikev2VpnProfile p){provisioned++;if(failProvision)throw new IllegalStateException("synthetic-error");profile=p;return consent;}
 public String startProvisionedVpnProfileSession(){startedModern++;if(failStart)throw new IllegalStateException("synthetic-secret-must-not-leak");return "synthetic-session";}
 public void startProvisionedVpnProfile(){startedLegacy++;if(failStart)throw new IllegalStateException("synthetic-secret-must-not-leak");}
 public void stopProvisionedVpnProfile(){stopped++;if(failStop)throw new IllegalStateException("synthetic-stop");}
 public VpnProfileState getProvisionedVpnProfileState(){read++;if(failRead)throw new IllegalStateException("synthetic-read");return state;}
}
