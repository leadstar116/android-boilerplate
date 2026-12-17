package com.example.shop.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.annotation.SuppressLint;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import java.nio.charset.StandardCharsets;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONObject;

public final class SessionStore implements SessionAccess {
    private static final String ALIAS="shop_session_aes";
    private final SharedPreferences prefs;
    public SessionStore(Context context){prefs=context.getSharedPreferences("auth",Context.MODE_PRIVATE);}
    private SecretKey key() throws Exception{
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    @SuppressLint("ApplySharedPref") // Synchronous success is required before reporting a persistent login.
    @Override public synchronized void save(JSONObject session) throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());
        byte[] encrypted=c.doFinal(session.toString().getBytes(StandardCharsets.UTF_8));
        String value=Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(encrypted,Base64.NO_WRAP);
        if(!prefs.edit().putString("session",value).commit())throw new IllegalStateException("Could not store session");
    }
    @Override public synchronized Read read() throws Exception{
        String value=prefs.getString("session",null);if(value==null)return Read.missing();
        try{
            String[] parts=value.split(":",2);
            Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
            JSONObject result=new JSONObject(new String(c.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8));
            if(result.getString("token").isEmpty())throw new IllegalStateException("Missing token");
            result.getJSONObject("user");
            if(result.getLong("expiresAt")<=System.currentTimeMillis()){clear();return Read.expired();}
            return Read.present(result);
        }catch(Exception e){throw new IllegalStateException("Could not read saved session",e);}
    }
    @SuppressLint("ApplySharedPref") // Revocation must not start until local removal is durable.
    @Override public synchronized void clear(){
        if(!prefs.edit().remove("session").commit())throw new IllegalStateException("Could not clear saved session");
    }
}
