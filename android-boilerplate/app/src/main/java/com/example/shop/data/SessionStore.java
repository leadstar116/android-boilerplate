package com.example.shop.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.annotation.SuppressLint;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import android.util.Base64;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.InvalidKeyException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;
import org.json.JSONObject;

/** Keystore-encrypted atomic application-file ledger. Call only from an IO worker. */
public final class SessionStore implements AuthLedger {
    private static final String ALIAS="shop_session_aes";
    private static final byte[] AAD="shop.auth.state.v1".getBytes(StandardCharsets.UTF_8);
    private static final int MAX_FILE=65536;
    private final SharedPreferences legacy;
    private final AtomicFile file;
    private final String alias;
    public SessionStore(Context context){
        this(context.getSharedPreferences("auth",Context.MODE_PRIVATE),
            new AtomicFile(new File(context.getFilesDir(),"auth-state-v1.bin")),ALIAS);
    }
    SessionStore(SharedPreferences legacy,AtomicFile file,String alias){
        if(legacy==null||file==null||alias==null||alias.isEmpty())throw new IllegalArgumentException("Invalid auth store");
        this.legacy=legacy;this.file=file;this.alias=alias;
    }
    private static final class KeyUnavailable extends java.security.GeneralSecurityException {}
    private SecretKey key(boolean create) throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias(alias)){
            SecretKey existing=(SecretKey)ks.getKey(alias,null);
            if(existing==null)throw new KeyUnavailable();
            return existing;
        }
        if(!create)throw new KeyUnavailable();
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    @SuppressLint("ApplySharedPref") // Migration cleanup must be synchronous; the atomic file is already authoritative.
    @Override public synchronized State read() throws Exception {
        if(file.getBaseFile().exists()||new File(file.getBaseFile().getPath()+".bak").exists())return decode(file.readFully());
        String old=legacy.getString("session",null);
        JSONObject active=null;
        List<Pending> migratedPending=new ArrayList<>();
        if(old!=null){
            String[] parts=old.split(":",-1);
            if(parts.length!=2)throw new IllegalStateException("Saved session unavailable");
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
            active=new JSONObject(new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8));
            AuthData.token(active);AuthUser.from(active.getJSONObject("user"));
            Object raw=active.opt("expiresAt");
            if(!(raw instanceof Integer||raw instanceof Long))throw new IllegalStateException("Saved session unavailable");
            if(((Number)raw).longValue()<=0)throw new IllegalStateException("Saved session unavailable");
            if(((Number)raw).longValue()<=System.currentTimeMillis()){
                migratedPending.add(new Pending(AuthData.token(active),((Number)raw).longValue(),0,0));active=null;
            }
            else AuthData.session(active,System.currentTimeMillis());
        }
        State migrated=new State(0,active,migratedPending);
        write(migrated);
        State verified=decode(file.readFully());
        if(verified.generation!=0)throw new IllegalStateException("Saved session unavailable");
        // A crash before removal is safe: the new file remains authoritative.
        legacy.edit().remove("session").commit();
        return verified;
    }
    @Override public synchronized boolean commit(long expected,State next) throws Exception {
        State current=read();
        if(current.generation!=expected)return false;
        if(next.generation!=expected+1)throw new IllegalArgumentException("Invalid generation");
        write(next);
        State verified=decode(file.readFully());
        if(verified.generation!=next.generation)throw new IllegalStateException("State commit unavailable");
        return true;
    }
    @SuppressLint("ApplySharedPref") // Explicit recovery also removes the legacy encrypted preference synchronously.
    @Override public synchronized void reset() throws Exception {
        // Probe the existing alias before writing. Only explicit recovery may replace an unusable key.
        boolean rotate=false;
        try{
            SecretKey existing=key(false);
            Cipher probe=Cipher.getInstance("AES/GCM/NoPadding");probe.init(Cipher.ENCRYPT_MODE,existing);
        }catch(KeyUnavailable|InvalidKeyException|java.security.UnrecoverableKeyException unavailable){rotate=true;}
        if(rotate){
            KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
            if(ks.containsAlias(alias))ks.deleteEntry(alias);
            key(true);
        }
        write(State.empty());decode(file.readFully());legacy.edit().remove("session").commit();
    }
    private void write(State state) throws Exception {
        byte[] plain=encode(state).toString().getBytes(StandardCharsets.UTF_8);
        if(plain.length>MAX_FILE-64)throw new IllegalStateException("Authentication state full");
        byte[] encrypted=AuthCipher.encrypt(key(true),plain,AAD);
        FileOutputStream output=null;
        try{output=file.startWrite();output.write(encrypted);file.finishWrite(output);}
        catch(Exception error){if(output!=null)file.failWrite(output);throw error;}
    }
    private State decode(byte[] bytes) throws Exception {
        if(bytes.length<33||bytes.length>MAX_FILE)throw new IllegalStateException("Authentication state unavailable");
        JSONObject json=new JSONObject(new String(AuthCipher.decrypt(key(false),bytes,AAD),StandardCharsets.UTF_8));
        if(!(json.opt("version") instanceof Integer)||json.getInt("version")!=1||
            !(json.opt("generation") instanceof Integer||json.opt("generation") instanceof Long))throw new IllegalStateException("Unknown authentication state");
        long generation=json.getLong("generation");if(generation<0||!json.has("active")||!json.has("pending"))throw new IllegalStateException("Invalid authentication state");
        JSONObject active=json.isNull("active")?null:json.getJSONObject("active");
        if(active!=null){AuthData.token(active);AuthUser.from(active.getJSONObject("user"));
            Object expiry=active.opt("expiresAt");if(!(expiry instanceof Integer||expiry instanceof Long)||((Number)expiry).longValue()<=0)throw new IllegalStateException("Invalid authentication state");}
        JSONArray rows=json.getJSONArray("pending");if(rows.length()>AuthData.MAX_PENDING)throw new IllegalStateException("Authentication state full");
        List<Pending> pending=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(int i=0;i<rows.length();i++){
            JSONObject row=rows.getJSONObject(i);
            if(!(row.opt("token") instanceof String))throw new IllegalStateException("Invalid authentication state");
            String token=row.getString("token");
            if(!token.matches("[A-Za-z0-9_-]{43}")||!seen.add(token))throw new IllegalStateException("Invalid authentication state");
            Object expires=row.opt("expiresAt"),attempts=row.opt("attempts"),due=row.opt("nextDue");
            if(!(expires instanceof Integer||expires instanceof Long)||!(attempts instanceof Integer)||!(due instanceof Integer||due instanceof Long))throw new IllegalStateException("Invalid authentication state");
            if(row.getLong("expiresAt")<=0||row.getInt("attempts")<0||row.getInt("attempts")>100||row.getLong("nextDue")<0)throw new IllegalStateException("Invalid authentication state");
            pending.add(new Pending(token,row.getLong("expiresAt"),row.getInt("attempts"),row.getLong("nextDue")));
        }
        return new State(generation,active,pending);
    }
    private JSONObject encode(State state) throws Exception {
        JSONArray pending=new JSONArray();
        for(Pending item:state.pending)pending.put(new JSONObject().put("token",item.token).put("expiresAt",item.expiresAt).put("attempts",item.attempts).put("nextDue",item.nextDue));
        return new JSONObject().put("version",1).put("generation",state.generation).put("active",state.active==null?JSONObject.NULL:state.active).put("pending",pending);
    }
}
