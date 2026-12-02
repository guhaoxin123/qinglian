package io.ghx.vpn.audit;
import io.ghx.vpn.core.AgeDecrypt;
import com.exceptionfactory.jagged.*;
import com.exceptionfactory.jagged.x25519.*;
import com.exceptionfactory.jagged.framework.armor.ArmoredEncryptingChannelFactory;
import com.exceptionfactory.jagged.framework.stream.StandardEncryptingChannelFactory;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
/** Real cryptography, synthetic ephemeral identities only; JVM and isolated Android APK. */
public final class AgeAudit {
 private static int count;
 private static final Provider PROVIDER=new io.ghx.vpn.crypto.bc.jce.provider.BouncyCastleProvider();
 private static void check(boolean b,String s){count++;if(!b)throw new AssertionError(s);}
 public static String identity(KeyPair pair){return new String(pair.getPrivate().getEncoded(),StandardCharsets.US_ASCII);}
 private static byte[] encrypt(byte[] plain,KeyPair pair,boolean armor)throws Exception {
  String recipient=new String(pair.getPublic().getEncoded(),StandardCharsets.US_ASCII);
  RecipientStanzaWriter writer=X25519RecipientStanzaWriterFactory.newRecipientStanzaWriter(recipient,PROVIDER);
  EncryptingChannelFactory factory=armor?new ArmoredEncryptingChannelFactory(PROVIDER):new StandardEncryptingChannelFactory(PROVIDER);
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();
  try(WritableByteChannel out=factory.newEncryptingChannel(Channels.newChannel(bytes),Collections.singletonList(writer))){ByteBuffer b=ByteBuffer.wrap(plain);while(b.hasRemaining())out.write(b);}
  return bytes.toByteArray();
 }
 private static void reject(byte[] bytes,String key,String label)throws Exception {
  try{AgeDecrypt.decode(bytes,key);throw new AssertionError("Accepted "+label);}catch(IOException expected){check(expected.getCause()==null,"No underlying secret in cause: "+label);check(key==null||key.isEmpty()||!expected.getMessage().contains(key),"No identity in error: "+label);}
 }
 public static int run()throws Exception {
  count=0;Provider[] original=Security.getProviders();
  KeyPair pair=new X25519KeyPairGenerator(PROVIDER).generateKeyPair();String key=identity(pair);
  KeyPair other=new X25519KeyPairGenerator(PROVIDER).generateKeyPair();String wrong=identity(other);AgeDecrypt.validateIdentity(key);
  for(boolean armor:new boolean[]{false,true})for(int len:new int[]{0,1,65535,65536,65537,131072}){
   char[] chars=new char[len];Arrays.fill(chars,'x');String text=new String(chars);byte[] bytes=encrypt(text.getBytes(StandardCharsets.UTF_8),pair,armor);
   check(AgeDecrypt.decode(bytes,key).equals(text),"Roundtrip armor="+armor+" length="+len);
   if(len==65537){reject(bytes,wrong,"wrong recipient");reject(bytes,"","identity missing");reject(Arrays.copyOf(bytes,bytes.length-9),key,"truncated");}
  }
  byte[] cipher=encrypt("trojan://synthetic@example.invalid:443#测试".getBytes(StandardCharsets.UTF_8),pair,false);
  check(AgeDecrypt.decode(cipher,key).contains("测试"),"UTF-8 decrypted");
  byte[] bad=cipher.clone();bad[bad.length-1]^=1;reject(bad,key,"modified tag");
  byte[] appended=Arrays.copyOf(cipher,cipher.length+1);reject(appended,key,"extra payload");
  reject(encrypt(new byte[]{(byte)0xff},pair,false),key,"invalid decrypted UTF-8");
  reject("plaintext".getBytes(StandardCharsets.UTF_8),key,"plaintext downgrade");
  reject(new byte[]{(byte)0xff},"","invalid plaintext UTF-8");reject(new byte[8*1024*1024+1],"","oversized");reject(null,"","null payload");
  check(AgeDecrypt.decode("plain".getBytes(StandardCharsets.UTF_8),"").equals("plain"),"ordinary subscription unchanged");
  for(String invalid:new String[]{"bad",key.toLowerCase(Locale.ROOT),key.substring(0,key.length()-1)+"!"}){boolean rejected=false;try{AgeDecrypt.validateIdentity(invalid);}catch(IllegalArgumentException e){rejected=true;check(!e.getMessage().contains(invalid),"Identity validation sanitized");}check(rejected,"Invalid identity rejected");}
  check(Arrays.equals(original,Security.getProviders()),"No global Provider replacement");return count;
 }
 public static void main(String[] args)throws Exception {System.out.println("AgeAudit: "+run()+" real-crypto checks passed (synthetic identities only)");}
}
