package io.ghx.vpn.core;
/** Test double only; Android Keystore is exercised by the isolated APK. */
public final class SecretStore {
 private static final java.util.Map<String,String> data=new java.util.HashMap<String,String>();
 public static String seal(String record,String text){if(text==null||text.isEmpty())return "";String token="test:"+java.util.UUID.randomUUID();data.put(record+token,text);return token;}
 public static String open(String record,String text){if(text==null||text.isEmpty())return "";String found=data.get(record+text);if(found==null)throw new IllegalStateException("Test credential mismatch");return found;}
}
