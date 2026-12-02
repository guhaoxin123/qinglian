package io.ghx.vpn.core;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import android.util.Base64;

/** Local ciphertext only; per-record AAD prevents moving secrets between profiles. No export. */
public final class SecretStore {
    private static final String ALIAS="qinglian.credentials.v1";
    private SecretStore(){}
    private static synchronized SecretKey key(boolean create)throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
        if(!create)throw new IllegalStateException();
        KeyGenerator gen=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return gen.generateKey();
    }
    public static String seal(String record,String value) {
        if(value==null || value.isEmpty())return "";
        try {
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key(true));
            c.updateAAD(record.getBytes(StandardCharsets.UTF_8));
            return "v1."+Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+"."+Base64.encodeToString(c.doFinal(value.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        }catch(Exception error){throw new IllegalStateException("无法加密保存凭据；未保存 / Cannot securely save credentials");}
    }
    public static String open(String record,String value) {
        if(value==null || value.isEmpty())return "";
        try {
            String[] parts=value.split("\\.");if(parts.length!=3 || !"v1".equals(parts[0]))throw new IllegalArgumentException();
            byte[] iv=Base64.decode(parts[1],Base64.NO_WRAP);if(iv.length!=12)throw new IllegalArgumentException();
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,iv));
            c.updateAAD(record.getBytes(StandardCharsets.UTF_8));return new String(c.doFinal(Base64.decode(parts[2],Base64.NO_WRAP)),StandardCharsets.UTF_8);
        }catch(Exception error){throw new IllegalStateException("本机凭据无法解密，请重新输入；原数据未修改 / Re-enter credentials on this device");}
    }
}
