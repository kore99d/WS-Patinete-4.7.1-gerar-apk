package com.oficina.patinetetool;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;

final class TuyaV4Vault {
    private static final String ALIAS="ws-patinete-fd50-v42";
    private final SharedPreferences prefs;
    TuyaV4Vault(Context c){prefs=c.getSharedPreferences("local_ble_v42_vault",Context.MODE_PRIVATE);}
    private SecretKey key(boolean create)throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
        if(!create)throw new IllegalStateException();
        KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());return kg.generateKey();
    }
    static String slot(String mac){String s=mac.toUpperCase(Locale.ROOT);if(!s.matches("([0-9A-F]{2}:){5}[0-9A-F]{2}"))throw new IllegalArgumentException();return s;}
    boolean save(String mac,TuyaV4Protocol.Credentials c){
        try{String id=slot(mac);JSONObject j=new JSONObject().put("uuid",c.uuid).put("local_key",c.localKey).put("device_id",c.deviceId);
            if(c.hasSecKey())j.put("sec_key",c.secKey);
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(true));
            byte[] iv=cipher.getIV();if(iv.length!=12)return false;cipher.updateAAD(id.getBytes(StandardCharsets.US_ASCII));
            byte[] encrypted=TuyaLocalProtocol.concat(iv,cipher.doFinal(j.toString().getBytes(StandardCharsets.UTF_8)));
            return prefs.edit().putString(id,Base64.encodeToString(encrypted,Base64.NO_WRAP)).commit();
        }catch(Exception e){return false;}
    }
    TuyaV4Protocol.Credentials load(String mac)throws Exception{
        String id=slot(mac),s=prefs.getString(id,null);if(s==null)return null;byte[] b=Base64.decode(s,Base64.NO_WRAP);if(b.length<29)throw new IllegalArgumentException();
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Arrays.copyOf(b,12)));
        cipher.updateAAD(id.getBytes(StandardCharsets.US_ASCII));JSONObject j=new JSONObject(new String(cipher.doFinal(b,12,b.length-12),StandardCharsets.UTF_8));
        return new TuyaV4Protocol.Credentials(j.getString("uuid"),j.getString("local_key"),j.getString("device_id"),j.optString("sec_key",null));
    }
    boolean remove(String mac){return prefs.edit().remove(slot(mac)).commit();}
}
