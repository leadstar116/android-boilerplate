package com.example.shop.data;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.AtomicFile;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Arrays;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Real Keystore and AtomicFile checks; execute on API 24 and current devices. */
@RunWith(AndroidJUnit4.class)
public class SessionStoreDeviceTest {
    private static final String TOKEN="AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
    private Context isolated(String name){
        Context target=InstrumentationRegistry.getInstrumentation().getTargetContext();
        File dir=new File(target.getCacheDir(),"auth-test-"+name+"-"+System.nanoTime());
        assertTrue(dir.mkdirs());
        return new ContextWrapper(target){
            @Override public File getFilesDir(){return dir;}
            @Override public SharedPreferences getSharedPreferences(String ignored,int mode){return target.getSharedPreferences(dir.getName()+"-legacy",mode);}
        };
    }
    private JSONObject session() throws Exception {
        return new JSONObject().put("token",TOKEN).put("expiresAt",System.currentTimeMillis()+3600000)
            .put("user",new JSONObject().put("id",1).put("email","a@example.com"));
    }
    private byte[] bytes(File file) throws Exception {
        try(FileInputStream input=new FileInputStream(file);ByteArrayOutputStream output=new ByteArrayOutputStream()){
            byte[] chunk=new byte[1024];int read;
            while((read=input.read(chunk))!=-1)output.write(chunk,0,read);
            return output.toByteArray();
        }
    }
    private String testAlias(Context context){return "shop_session_aes_test_"+context.getFilesDir().getName();}
    private SessionStore testStore(Context context){
        return new SessionStore(context.getSharedPreferences("auth",Context.MODE_PRIVATE),
            new AtomicFile(new File(context.getFilesDir(),"auth-state-v1.bin")),testAlias(context));
    }
    private SecretKey existingKey(String alias) throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        return (SecretKey)ks.getKey(alias,null);
    }
    private SecretKey key() throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(ks.containsAlias("shop_session_aes"))return (SecretKey)ks.getKey("shop_session_aes",null);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder("shop_session_aes",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }
    private String legacyCiphertext(JSONObject session) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        return Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+
            Base64.encodeToString(cipher.doFinal(session.toString().getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
    }
    @Test public void encryptedAtomicStateReopensAndCorruptionFailsClosedUntilExplicitReset() throws Exception {
        Context context=isolated("reopen");SessionStore first=testStore(context);
        AuthLedger.State empty=first.read();assertNull(empty.active);
        File file=new File(context.getFilesDir(),"auth-state-v1.bin");
        byte[] fresh=bytes(file);
        JSONObject account=session();
        assertTrue(first.commit(empty.generation,new AuthLedger.State(empty.generation+1,account,new ArrayList<>())));
        byte[] ciphertext=bytes(file);
        assertFalse(Arrays.equals(Arrays.copyOfRange(fresh,4,16),Arrays.copyOfRange(ciphertext,4,16)));
        try{AuthCipher.decrypt(existingKey(testAlias(context)),ciphertext,"wrong-aad".getBytes(StandardCharsets.UTF_8));fail();}catch(Exception expected){}
        assertFalse(new String(ciphertext,StandardCharsets.ISO_8859_1).contains(TOKEN));
        SessionStore reopened=testStore(context);assertEquals(TOKEN,reopened.read().active.getString("token"));
        final int[] revokeCalls={0};
        AuthRepository repository=new AuthRepository(new AuthRepository.Transport(){
            public JSONObject signIn(String email,String password,boolean register){return null;}
            public JSONObject profile(String token){return null;}
            public void revoke(String token){revokeCalls[0]++;}
        },reopened);
        assertEquals(AuthRepository.Logout.PENDING,repository.signOut());
        assertEquals(0,revokeCalls[0]);
        byte[] signedOut=bytes(file);
        assertFalse(Arrays.equals(Arrays.copyOfRange(ciphertext,4,16),Arrays.copyOfRange(signedOut,4,16)));
        assertNull(testStore(context).read().active);assertEquals(1,testStore(context).read().pending.size());
        signedOut[signedOut.length-1]^=1;try(FileOutputStream output=new FileOutputStream(file)){output.write(signedOut);output.getFD().sync();}
        try{testStore(context).read();fail();}catch(Exception expected){}
        testStore(context).reset();assertNull(testStore(context).read().active);
    }
    @Test public void legacyEncryptedPreferenceMigratesOnceAndCannotResurrect() throws Exception {
        Context context=isolated("migration");SharedPreferences prefs=context.getSharedPreferences("auth",Context.MODE_PRIVATE);
        String legacy=legacyCiphertext(session());
        assertTrue(prefs.edit().putString("session",legacy).commit());
        SessionStore store=new SessionStore(context);assertEquals(TOKEN,store.read().active.getString("token"));
        assertFalse(prefs.contains("session"));
        AuthLedger.State current=store.read();
        assertTrue(store.commit(current.generation,new AuthLedger.State(current.generation+1,null,new ArrayList<>())));
        assertTrue(prefs.edit().putString("session",legacy).commit());
        assertNull(new SessionStore(context).read().active);
    }
    @Test public void malformedLegacyStateFailsClosedUntilExplicitReset() throws Exception {
        Context context=isolated("bad-legacy");SharedPreferences prefs=context.getSharedPreferences("auth",Context.MODE_PRIVATE);
        assertTrue(prefs.edit().putString("session","not-an-encrypted-session").commit());
        try{testStore(context).read();fail();}catch(Exception expected){}
        assertTrue(prefs.contains("session"));
        SessionStore store=testStore(context);store.reset();
        assertNull(testStore(context).read().active);
        assertFalse(prefs.contains("session"));
    }
    @Test public void locallyExpiredLegacyTokenMigratesToPendingRevocation() throws Exception {
        Context context=isolated("expired-legacy");SharedPreferences prefs=context.getSharedPreferences("auth",Context.MODE_PRIVATE);
        JSONObject expired=session().put("expiresAt",System.currentTimeMillis()-60000);
        assertTrue(prefs.edit().putString("session",legacyCiphertext(expired)).commit());
        AuthLedger.State state=new SessionStore(context).read();
        assertNull(state.active);assertEquals(1,state.pending.size());assertEquals(TOKEN,state.pending.get(0).token);
        assertEquals(1,new SessionStore(context).read().pending.size());
    }
    @Test public void missingTestKeyFailsClosedAndExplicitResetCreatesUsableState() throws Exception {
        Context context=isolated("missing-key");SessionStore first=testStore(context);
        AuthLedger.State state=first.read();
        assertTrue(first.commit(state.generation,new AuthLedger.State(state.generation+1,session(),new ArrayList<>())));
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        assertTrue(testAlias(context).startsWith("shop_session_aes_test_"));ks.deleteEntry(testAlias(context));
        try{testStore(context).read();fail();}catch(Exception expected){}
        assertTrue(new File(context.getFilesDir(),"auth-state-v1.bin").exists());
        testStore(context).reset();assertNull(testStore(context).read().active);
        assertNotNull(existingKey(testAlias(context)));
    }
    @Test public void incompatibleIsolatedKeyRequiresExplicitRotation() throws Exception {
        Context context=isolated("incompatible-key");SessionStore first=testStore(context);
        AuthLedger.State state=first.read();
        assertTrue(first.commit(state.generation,new AuthLedger.State(state.generation+1,session(),new ArrayList<>())));
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        String alias=testAlias(context);assertTrue(alias.startsWith("shop_session_aes_test_"));ks.deleteEntry(alias);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_CBC).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_PKCS7).build());
        generator.generateKey();
        try{testStore(context).read();fail();}catch(Exception expected){}
        testStore(context).reset();assertNull(testStore(context).read().active);
        assertNotNull(existingKey(alias));
    }
    @Test public void failedAtomicStartPreservesPreviousEncryptedRecord() throws Exception {
        Context context=isolated("failed-atomic");SessionStore normal=testStore(context);
        AuthLedger.State empty=normal.read();
        assertTrue(normal.commit(empty.generation,new AuthLedger.State(empty.generation+1,session(),new ArrayList<>())));
        File path=new File(context.getFilesDir(),"auth-state-v1.bin");byte[] before=bytes(path);
        AtomicFile fail=new AtomicFile(path){
            @Override public FileOutputStream startWrite() throws IOException {throw new IOException("injected write failure");}
        };
        SessionStore broken=new SessionStore(context.getSharedPreferences("auth",Context.MODE_PRIVATE),fail,testAlias(context));
        AuthLedger.State saved=broken.read();
        try{broken.commit(saved.generation,new AuthLedger.State(saved.generation+1,null,new ArrayList<>()));fail();}
        catch(IOException expected){}
        assertArrayEquals(before,bytes(path));
        assertEquals(TOKEN,testStore(context).read().active.getString("token"));
    }
}
