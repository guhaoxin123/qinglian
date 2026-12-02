package io.ghx.vpn.core;

import com.exceptionfactory.jagged.DecryptingChannelFactory;
import com.exceptionfactory.jagged.RecipientStanzaReader;
import com.exceptionfactory.jagged.bech32.Bech32;
import com.exceptionfactory.jagged.bech32.Bech32Address;
import com.exceptionfactory.jagged.framework.armor.ArmoredDecryptingChannelFactory;
import com.exceptionfactory.jagged.framework.stream.StandardDecryptingChannelFactory;
import com.exceptionfactory.jagged.x25519.X25519RecipientStanzaReaderFactory;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.*;
import java.nio.charset.*;
import java.security.Provider;
import java.util.Collections;

/** age v1 X25519 only. Entire payload is authenticated before any plaintext is returned. */
public final class AgeDecrypt {
    private static final int LIMIT=8*1024*1024;
    private static final class Crypto { static final Provider PROVIDER=new io.ghx.vpn.crypto.bc.jce.provider.BouncyCastleProvider(); }
    private AgeDecrypt() {}
    public static void validateIdentity(String key) {
        try {
            if(key==null || key.length()>256 || !key.startsWith("AGE-SECRET-KEY-1"))throw new IllegalArgumentException();
            Bech32Address address=Bech32.getDecoder().decode(key);
            if(!"AGE-SECRET-KEY-".contentEquals(address.getHumanReadablePart()) || address.getData().length!=32)throw new IllegalArgumentException();
        } catch(RuntimeException error) { throw new IllegalArgumentException("Age 私钥格式或校验和无效 / Invalid Age identity"); }
    }
    public static String decode(byte[] data,String identity) throws IOException {
        if(data==null || data.length>LIMIT)throw new IOException("订阅内容为空或超过 8 MiB / Invalid subscription size");
        boolean armored=starts(data,"-----BEGIN AGE ENCRYPTED FILE-----");
        boolean binary=starts(data,"age-encryption.org/");
        boolean keyed=identity!=null && !identity.isEmpty();
        if(!keyed) {
            if(armored||binary)throw new IOException("此订阅已使用 Age 加密，请在编辑配置中填写私钥 / Age identity required");
            return utf8(data);
        }
        validateIdentity(identity);
        if(!armored&&!binary)throw new IOException("已设置 Age 私钥，但下载内容不是 Age 文件；未替换缓存 / Expected an Age file");
        try {
            RecipientStanzaReader reader=X25519RecipientStanzaReaderFactory.newRecipientStanzaReader(identity,Crypto.PROVIDER);
            DecryptingChannelFactory factory=armored?new ArmoredDecryptingChannelFactory(Crypto.PROVIDER):new StandardDecryptingChannelFactory(Crypto.PROVIDER);
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try(ReadableByteChannel clear=factory.newDecryptingChannel(Channels.newChannel(new ByteArrayInputStream(data)),Collections.singletonList(reader))) {
                ByteBuffer buffer=ByteBuffer.allocate(16384);
                while(true) { buffer.clear();int n=clear.read(buffer);if(n<0)break;
                    if(out.size()+n>LIMIT)throw new IOException();out.write(buffer.array(),0,n);
                }
            }
            return utf8(out.toByteArray());
        } catch(Exception error) {
            // Upstream errors can contain stanza data. Never attach them to user-facing logs.
            throw new IOException("Age 解密失败：私钥不匹配、内容损坏或格式不支持；原缓存保持不变 / Age authentication failed");
        }
    }
    private static boolean starts(byte[] bytes,String prefix) {
        byte[] p=prefix.getBytes(StandardCharsets.US_ASCII);if(bytes.length<p.length)return false;
        for(int i=0;i<p.length;i++)if(bytes[i]!=p[i])return false;return true;
    }
    private static String utf8(byte[] data)throws IOException {
        try { return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(data)).toString(); }
        catch(CharacterCodingException error){throw new IOException("订阅不是有效 UTF-8 文本 / Invalid UTF-8 subscription");}
    }
}
