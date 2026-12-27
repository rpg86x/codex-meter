package nl.rpg86x.codexmeter;
import android.content.Context;
import android.security.keystore.*;
import java.security.KeyStore;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

final class ConnectionStore {
    private static final String ALIAS="codex-meter-sync-connection";
    private static SecretKey key() throws Exception {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(!store.containsAlias(ALIAS)) {
            KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            return generator.generateKey();
        }
        return (SecretKey)store.getKey(ALIAS,null);
    }
    static void save(Context c, JSONObject value) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        byte[] data=cipher.doFinal(value.toString().getBytes(StandardCharsets.UTF_8));
        byte[] envelope=new byte[cipher.getIV().length+data.length];
        System.arraycopy(cipher.getIV(),0,envelope,0,12);System.arraycopy(data,0,envelope,12,data.length);
        if(!c.getSharedPreferences("connection",0).edit().putString("sealed",Base64.getEncoder().encodeToString(envelope)).commit()) throw new java.io.IOException("storage_error");
    }
    static JSONObject load(Context c) throws Exception {
        String text=c.getSharedPreferences("connection",0).getString("sealed",null);if(text==null)return null;
        byte[] bytes=Base64.getDecoder().decode(text);if(bytes.length<28)throw new java.io.IOException("storage_error");
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,java.util.Arrays.copyOf(bytes,12)));
        return new JSONObject(new String(cipher.doFinal(bytes,12,bytes.length-12),StandardCharsets.UTF_8));
    }
    static void clear(Context c) throws Exception {
        if(!c.getSharedPreferences("connection",0).edit().clear().commit())throw new java.io.IOException("storage_error");
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);if(store.containsAlias(ALIAS))store.deleteEntry(ALIAS);
    }
}
