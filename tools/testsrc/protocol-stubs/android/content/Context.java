package android.content;
public final class Context {
 public android.net.VpnManager vpn=new android.net.VpnManager();public final android.content.pm.PackageManager pm=new android.content.pm.PackageManager();
 private final java.util.Map<String,SharedPreferences> prefs=new java.util.HashMap<>();
 public <T>T getSystemService(Class<T> t){return t.cast(vpn);}public android.content.pm.PackageManager getPackageManager(){return pm;}
 public SharedPreferences getSharedPreferences(String name,int mode){if(!prefs.containsKey(name))prefs.put(name,new SharedPreferences());return prefs.get(name);}
}
