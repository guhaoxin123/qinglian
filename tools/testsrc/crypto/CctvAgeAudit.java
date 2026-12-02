package io.ghx.vpn.audit;
import io.ghx.vpn.core.AgeDecrypt;
import java.io.*;import java.nio.charset.StandardCharsets;import java.security.*;import java.util.*;import java.util.zip.InflaterInputStream;
/** Independent C2SP/CCTV public vectors; no real identities or network. */
public final class CctvAgeAudit {
 public interface Source { InputStream open(String name)throws IOException; }
 public static final String[] NAMES={"x25519","armor_x25519","x25519_grease","x25519_multiple_recipients","x25519_bad_tag","x25519_low_order","x25519_no_match","x25519_short_share","hmac_bad","hmac_missing","hmac_truncated","header_crlf","stream_empty_payload","stream_last_chunk_full","stream_two_chunks","stream_bad_tag","stream_bad_tag_second_chunk","stream_missing_tag","stream_no_final","stream_two_final_chunks","stream_trailing_garbage_short","stream_short_nonce","version_unsupported","armor_invalid_character_payload","armor_no_end_line"};
 static byte[] read(InputStream in)throws IOException {try(InputStream input=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=input.read(b))!=-1){if(out.size()+n>8*1024*1024)throw new IOException("Fixture too large");out.write(b,0,n);}return out.toByteArray();}}
 static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();}
 static byte[] decrypt(byte[] data,String identity,boolean armor)throws Exception {
  Provider provider=new io.ghx.vpn.crypto.bc.jce.provider.BouncyCastleProvider();
  com.exceptionfactory.jagged.RecipientStanzaReader reader=com.exceptionfactory.jagged.x25519.X25519RecipientStanzaReaderFactory.newRecipientStanzaReader(identity,provider);
  com.exceptionfactory.jagged.DecryptingChannelFactory factory=armor?new com.exceptionfactory.jagged.framework.armor.ArmoredDecryptingChannelFactory(provider):new com.exceptionfactory.jagged.framework.stream.StandardDecryptingChannelFactory(provider);
  try(java.nio.channels.ReadableByteChannel channel=factory.newDecryptingChannel(java.nio.channels.Channels.newChannel(new ByteArrayInputStream(data)),Collections.singletonList(reader))){return read(java.nio.channels.Channels.newInputStream(channel));}
 }
 public static int run(Source source)throws Exception {
  int count=0;
  for(String name:NAMES){byte[] b=read(source.open(name));int split=-1;for(int i=0;i<b.length-1;i++)if(b[i]==10&&b[i+1]==10){split=i;break;}
   if(split<0)throw new AssertionError("Fixture header "+name);Map<String,String> header=new HashMap<>();
   for(String line:new String(b,0,split,StandardCharsets.UTF_8).split("\n")){int p=line.indexOf(": ");if(p>0)header.put(line.substring(0,p),line.substring(p+2));}
   byte[] data=Arrays.copyOfRange(b,split+2,b.length);if("zlib".equals(header.get("compressed")))data=read(new InflaterInputStream(new ByteArrayInputStream(data)));
   boolean success="success".equals(header.get("expect"));String clear=null;IOException failure=null;
   try{clear=AgeDecrypt.decode(data,header.get("identity"));}catch(IOException expected){failure=expected;}
   if(success){
    byte[] raw=decrypt(data,header.get("identity"),"yes".equals(header.get("armored")));
    String hash=hex(MessageDigest.getInstance("SHA-256").digest(raw));if(!hash.equals(header.get("payload")))throw new AssertionError("Plaintext hash "+name);
    String text=null;boolean utf8=true;
    try{text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(raw)).toString();}catch(java.nio.charset.CharacterCodingException binary){utf8=false;}
    if(utf8){if(failure!=null)throw new AssertionError("Rejected independent text vector "+name,failure);if(!text.equals(clear))throw new AssertionError("Application plaintext "+name);}
    else if(failure==null)throw new AssertionError("Non-UTF8 subscription accepted "+name);
   }
   else if(failure==null)throw new AssertionError("Accepted invalid independent vector "+name);
   else if(failure.getCause()!=null)throw new AssertionError("Unsanitized failure "+name);
   count++;
  }return count;
 }
 public static void main(String[] args)throws Exception {final File dir=new File(args[0]);System.out.println("CctvAgeAudit: "+run(new Source(){public InputStream open(String name)throws IOException{return new FileInputStream(new File(dir,name));}})+" independent vectors passed");}
}
