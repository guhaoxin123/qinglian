package android.content;
public final class SharedPreferences {
 public final java.util.Map<String,Object> data=new java.util.HashMap<>();public boolean fail;
 public boolean getBoolean(String k,boolean d){Object v=data.get(k);return v==null?d:(Boolean)v;}
 public long getLong(String k,long d){Object v=data.get(k);return v==null?d:(Long)v;}
 public String getString(String k,String d){Object v=data.get(k);return v==null?d:(String)v;}
 public Editor edit(){return new Editor();}
 public final class Editor { final java.util.Map<String,Object> pending=new java.util.HashMap<>();
 public Editor putBoolean(String k,boolean v){pending.put(k,v);return this;}
 public Editor putLong(String k,long v){pending.put(k,v);return this;}
 public Editor putString(String k,String v){pending.put(k,v);return this;}
 public boolean commit(){if(fail)return false;data.putAll(pending);return true;}}
}
