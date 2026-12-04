package io.ql.little.core;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
/** JSON writer for the finite, application-created model. */
public final class Data {
 private Data() {}
 public static Map<String,Object> obj(Object... pairs){Map<String,Object> m=new LinkedHashMap<>();for(int i=0;i<pairs.length;i+=2)m.put((String)pairs[i],pairs[i+1]);return m;}
 public static String json(Object value){StringBuilder out=new StringBuilder();write(out,value,0);return out.toString();}
 private static void write(StringBuilder out,Object v,int depth){
  if(depth>48)throw new IllegalArgumentException("数据嵌套过深");
  if(v==null){out.append("null");return;}
  if(v instanceof String){out.append('"');for(char c:((String)v).toCharArray()){
   if(c=='"'||c=='\\')out.append('\\').append(c);else if(c<32)out.append(String.format(Locale.ROOT,"\\u%04x",(int)c));else out.append(c);
  }out.append('"');return;}
  if(v instanceof Boolean||v instanceof Number){out.append(v);return;}
  if(v instanceof Map){out.append('{');boolean first=true;for(Map.Entry<?,?> e:((Map<?,?>)v).entrySet()){
   if(!(e.getKey() instanceof String))throw new IllegalArgumentException("非文本键");if(!first)out.append(',');first=false;write(out,e.getKey(),depth+1);out.append(':');write(out,e.getValue(),depth+1);
  }out.append('}');return;}
  if(v instanceof Iterable){out.append('[');boolean first=true;for(Object item:(Iterable<?>)v){if(!first)out.append(',');first=false;write(out,item,depth+1);}out.append(']');return;}
  throw new IllegalArgumentException("不支持的数据类型");
 }
 public static String sha(String text){return hex(digest(text.getBytes(StandardCharsets.UTF_8)));}
 public static byte[] digest(byte[] bytes){try{return MessageDigest.getInstance("SHA-256").digest(bytes);}catch(Exception e){throw new IllegalStateException(e);}}
 public static String hex(byte[] bytes){char[] digits="0123456789abcdef".toCharArray(),out=new char[bytes.length*2];for(int i=0;i<bytes.length;i++){out[i*2]=digits[(bytes[i]>>>4)&15];out[i*2+1]=digits[bytes[i]&15];}return new String(out);}
 public static String text(Map<?,?> m,String k,String def){Object v=m.get(k);return v==null?def:String.valueOf(v);}
 public static int integer(Object value,int def){try{return new java.math.BigDecimal(String.valueOf(value)).intValueExact();}catch(Exception e){return def;}}
}
