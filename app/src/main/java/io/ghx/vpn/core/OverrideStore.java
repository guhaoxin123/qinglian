package io.ghx.vpn.core;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.LinkedHashMap;
import java.util.Map;

/** App-private settings only; no native call, service start, reload or profile write. */
public final class OverrideStore {
    private static final Object LOCK=new Object();
    private static final String PREFIX="override.", MIGRATED="overrides24Migrated";
    private final SharedPreferences sp;
    public OverrideStore(Context context){sp=context.getApplicationContext().getSharedPreferences("litlink",Context.MODE_PRIVATE);}
    public ConfigOverrides snapshot(){synchronized(LOCK){return read();}}
    private ConfigOverrides read(){
        Map<String,String> values=new LinkedHashMap<String,String>();
        for(ConfigOverrides.Field f:ConfigOverrides.FIELDS)if(sp.contains(PREFIX+f.key))values.put(f.key,sp.getString(PREFIX+f.key,""));
        // Lazy read-only migration: retain explicitly changed legacy port/LAN without writing on view.
        if(!sp.getBoolean(MIGRATED,false)){
            int old=sp.getInt("mixedPort",7890);
            if(old!=7890&&!values.containsKey("mixed-port"))values.put("mixed-port",String.valueOf(old));
            if(sp.getBoolean("allowLan",false)&&!values.containsKey("allow-lan"))values.put("allow-lan","true");
        }
        return new ConfigOverrides(values);
    }
    public ConfigOverrides set(String key,String value){synchronized(LOCK){ConfigOverrides next=read().with(key,value);save(next);return next;}}
    public ConfigOverrides reset(){synchronized(LOCK){ConfigOverrides next=ConfigOverrides.empty();save(next);return next;}}
    private void save(ConfigOverrides data){
        SharedPreferences.Editor e=sp.edit();
        for(ConfigOverrides.Field f:ConfigOverrides.FIELDS){String v=data.raw(f.key);if(v==null)e.remove(PREFIX+f.key);else e.putString(PREFIX+f.key,v);}
        // Keep legacy API readers consistent; do not touch mode, profiles, selection or appearance.
        e.putInt("mixedPort",data.integer("mixed-port",7890));e.putBoolean("allowLan",data.bool("allow-lan",false));
        e.putBoolean(MIGRATED,true);
        if(!e.commit())throw new IllegalStateException("保存覆写失败 / Could not save overrides");
    }
}
