package io.ghx.vpn.core;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;
import com.github.kr328.clash.core.bridge.Bridge;
import java.net.InetAddress;
import java.util.LinkedHashSet;

/** Called only by an explicit core load / active tunnel worker, never by settings. */
public final class SystemDns {
    private static String previous;
    private SystemDns() {}
    public static void refresh(Context context) {
        LinkedHashSet<String> dns=new LinkedHashSet<String>();
        try {
            ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if(cm!=null)for(Network network:cm.getAllNetworks()){
                NetworkCapabilities caps=cm.getNetworkCapabilities(network);
                if(caps==null||caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                        ||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))continue;
                LinkProperties props=cm.getLinkProperties(network);
                if(props!=null)for(InetAddress address:props.getDnsServers()){
                    if(address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress())continue;
                    dns.add(address.getHostAddress());
                }
            }
            StringBuilder out=new StringBuilder();for(String address:dns){if(out.length()>0)out.append(',');out.append(address);}
            String value=out.toString();
            synchronized(SystemDns.class){if(!value.equals(previous)){Bridge.INSTANCE.nativeNotifyDnsChanged(value);previous=value;}}
        }catch(RuntimeException|LinkageError error){/* Not a reason to break an explicit connection. No DNS addresses logged. */}
    }
}
