package com.oficina.patinetetool;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

/** Keys never enter settings profiles, diagnostics, logs or cloud. */
final class TuyaLocalVault {
    private static final String ALIAS="ws-patinete-local-v3";
    private final SharedPreferences prefs;
    TuyaLocalVault(Context c){prefs=c.getSharedPreferences("local_ble_v3_vault",Context.MODE_PRIVATE);}
    private SecretKey key(boolean create) throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
        if(!create)throw new IllegalStateException("Chave do Android indisponível");
        KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());return kg.generateKey();
    }
    private String slot(String uuid){return TuyaLocalProtocol.hex(TuyaLocalProtocol.md5(uuid.getBytes(StandardCharsets.US_ASCII)));}
    TuyaLocalProtocol.Credentials load(TuyaLocalProtocol.Identity i) throws Exception{
        String s=prefs.getString(slot(i.uuid),null);if(s==null)return null;
        byte[] data=Base64.decode(s,Base64.NO_WRAP);if(data.length<29)throw new IllegalArgumentException();
        byte[] iv=java.util.Arrays.copyOfRange(data,0,12);Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,iv));cipher.updateAAD(i.uuid.getBytes(StandardCharsets.US_ASCII));
        JSONObject j=new JSONObject(new String(cipher.doFinal(data,12,data.length-12),StandardCharsets.UTF_8));
        TuyaLocalProtocol.Credentials c=new TuyaLocalProtocol.Credentials(j.getString("uuid"),j.getString("product"),j.getString("deviceId"),TuyaLocalProtocol.unhex(j.getString("key")),j.getBoolean("attempted"),j.getBoolean("verified"));
        if(!c.matches(i))throw new IllegalArgumentException("Identidade diferente");
        return c;
    }
    boolean save(TuyaLocalProtocol.Credentials c){
        try{
            JSONObject j=new JSONObject().put("uuid",c.uuid).put("product",c.product).put("deviceId",c.deviceId).put("key",TuyaLocalProtocol.hex(c.key)).put("attempted",c.attempted).put("verified",c.verified);
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(true));byte[] iv=cipher.getIV();if(iv.length!=12)return false;
            cipher.updateAAD(c.uuid.getBytes(StandardCharsets.US_ASCII));
            byte[] data=TuyaLocalProtocol.concat(iv,cipher.doFinal(j.toString().getBytes(StandardCharsets.UTF_8)));
            return prefs.edit().putString(slot(c.uuid),Base64.encodeToString(data,Base64.NO_WRAP)).commit();
        }catch(Exception e){return false;}
    }
}
