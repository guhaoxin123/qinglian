package io.ghx.vpn.core;
import android.content.Context;
import android.os.SystemClock;
import io.ghx.vpn.svc.TunnelService;

/** Serializes explicit starts, including the gap while Android asks for consent. No connection side effects. */
public final class ProtocolGuard {
    private static final VpnLease lease=new VpnLease();
    private ProtocolGuard(){}
    public static synchronized long claim(Context c,String who){
        if(!"proxy".equals(who)&&!"ikev2".equals(who))throw new IllegalArgumentException();
        return lease.claim(who,SystemClock.elapsedRealtime(),120000L,
                TunnelService.isRunning()||TunnelService.isStarting()||platformActive(c));
    }
    public static synchronized boolean owns(String who,long token){return lease.owns(who,token,SystemClock.elapsedRealtime());}
    public static synchronized boolean holdProxy(Context c,long token){
        return !platformActive(c)&&lease.hold("proxy",token,SystemClock.elapsedRealtime());
    }
    public static synchronized void release(String who,long token){lease.release(who,token);}
    public static synchronized void cancelIkev2(){lease.cancel("ikev2");}
    public static synchronized boolean busy(Context c){return lease.busy(SystemClock.elapsedRealtime())||platformActive(c);}
    public static boolean platformActive(Context c){
        if(android.os.Build.VERSION.SDK_INT<30)return false;
        android.content.SharedPreferences p=c.getSharedPreferences("protocol-state",0);
        boolean requested=p.getBoolean("ikeRequested",false);
        if(android.os.Build.VERSION.SDK_INT>=33){
            try {
                android.net.VpnManager manager=c.getSystemService(android.net.VpnManager.class);
                if(manager==null)return requested;
                android.net.VpnProfileState s=manager.getProvisionedVpnProfileState();
                // Even a null/disconnected state can briefly precede publication of an accepted start.
                long age=System.currentTimeMillis()-p.getLong("requestedAt",0);
                boolean recent=requested&&(age<0||age<10000L);
                if(s==null)return recent;
                int state=s.getState();
                if(state==android.net.VpnProfileState.STATE_CONNECTED||state==android.net.VpnProfileState.STATE_CONNECTING)return true;
                if(state==android.net.VpnProfileState.STATE_FAILED)return false;
                if(state==android.net.VpnProfileState.STATE_DISCONNECTED)return recent;
                return true; // Unknown future platform state: never replace an uncertain connection.
            }catch(RuntimeException unavailable){return requested;}
        }
        // API 30-32 has no public per-app connection-state getter: require explicit stop to clear.
        return requested;
    }
    public static void platformRequested(Context c,boolean yes){
        if(!c.getSharedPreferences("protocol-state",0).edit().putBoolean("ikeRequested",yes)
                .putLong("requestedAt",yes?System.currentTimeMillis():0L).commit())
            throw new IllegalStateException("无法记录 VPN 状态 / Cannot save VPN state");
    }
}
