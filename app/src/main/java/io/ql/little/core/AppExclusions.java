package io.ql.little.core;
import java.util.*;
/** Package-only local routing policy. Subscriptions cannot write these settings. */
public final class AppExclusions {
 public static final int MAX=500;
 private AppExclusions(){}
 public static boolean valid(String s){return s!=null&&s.length()<=255&&s.matches("[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)+")&&!s.equals("io.ql.little");}
 public static SortedSet<String> parse(Object value){SortedSet<String> result=new TreeSet<>();if(value==null)return result;if(!(value instanceof Collection)||((Collection<?>)value).size()>MAX)throw new IllegalArgumentException("应用排除列表无效");for(Object o:(Collection<?>)value){if(!(o instanceof String)||!valid((String)o)||!result.add((String)o))throw new IllegalArgumentException("应用排除列表无效");}return result;}
 public static String fingerprint(Collection<String> packages){return Data.sha(Data.json(new ArrayList<>(parse(packages))));}
}
