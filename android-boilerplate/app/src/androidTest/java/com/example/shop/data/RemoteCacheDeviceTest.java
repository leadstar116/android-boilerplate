package com.example.shop.data;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.shop.update.RemoteCache;
import com.example.shop.update.ScreenManifest;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Compile in the online gate; execute separately on API 24 and current devices. */
@RunWith(AndroidJUnit4.class)
public final class RemoteCacheDeviceTest {
    private static final String OLD="{\"schemaVersion\":1,\"revision\":\"old\",\"pages\":[{\"id\":\"old\",\"title\":\"Old\",\"blocks\":[]}]}",
        ONE="{\"schemaVersion\":2,\"revision\":\"1\",\"pages\":[{\"id\":\"one\",\"title\":\"One\",\"blocks\":[]}]}",
        TWO="{\"schemaVersion\":2,\"revision\":\"2\",\"pages\":[{\"id\":\"two\",\"title\":\"Two\",\"blocks\":[]}]}";
    private Context isolated(){
        Context target=InstrumentationRegistry.getInstrumentation().getTargetContext();
        String name="screen-test-"+UUID.randomUUID();File directory=new File(target.getCacheDir(),name);
        assertTrue(directory.mkdirs());
        return new ContextWrapper(target){
            @Override public File getFilesDir(){return directory;}
            @Override public SharedPreferences getSharedPreferences(String ignored,int mode){return target.getSharedPreferences(name,mode);}
        };
    }
    private static RemoteCache.Record record(String raw,long generation) throws Exception {
        String hash=RemoteCache.digest(raw);return RemoteCache.validated(ScreenManifest.MODERN_VARIANT,raw,hash,
            "\""+hash+"\"",generation,generation);
    }
    @Test public void twoAtomicFilesRecoverPriorAfterNewestCorruptionAndReopen() throws Exception {
        Context context=isolated();RemoteCache cache=new RemoteCache(new RemoteCacheFiles(context));
        cache.put(record(ONE,1));cache.put(record(TWO,2));
        assertTrue(new RemoteCache(new RemoteCacheFiles(context)).best().manifest.pages.containsKey("two"));
        File newest=new File(context.getFilesDir(),"screens-v2-1.json");
        try(FileOutputStream output=new FileOutputStream(newest)){output.write(new byte[]{0x7b,(byte)0xff,0x7d});output.getFD().sync();}
        assertTrue(new RemoteCache(new RemoteCacheFiles(context)).best().manifest.pages.containsKey("one"));
    }
    @Test public void legacyPreferenceIsRemovedOnlyAfterValidatedAtomicImport() throws Exception {
        Context context=isolated();SharedPreferences prefs=context.getSharedPreferences("screens",Context.MODE_PRIVATE);
        assertTrue(prefs.edit().putString("json",OLD).putString("etag","old-tag").commit());
        ScreenRepository.Legacy legacy=new ScreenRepository.Legacy(){
            public String json(){return prefs.getString("json",null);}
            public String etag(){return prefs.getString("etag",null);}
            public boolean clear(){return prefs.edit().remove("json").remove("etag").commit();}
        };
        ScreenRepository repository=new ScreenRepository(new RemoteCache(new RemoteCacheFiles(context)),tag->{throw new AssertionError();},legacy);
        assertTrue(repository.cached().pages.containsKey("old"));
        assertFalse(prefs.contains("json"));
        assertTrue(new RemoteCache(new RemoteCacheFiles(context)).best().manifest.pages.containsKey("old"));
    }
    @Test public void higherGenerationRollbackReusesOldContentOnSameInstalledRenderer() throws Exception {
        Context context=isolated();RemoteCache cache=new RemoteCache(new RemoteCacheFiles(context));
        cache.put(record(ONE,1));cache.put(record(TWO,2));cache.put(record(ONE,3));
        assertEquals(3,new RemoteCache(new RemoteCacheFiles(context)).best().generation);
        assertTrue(new RemoteCache(new RemoteCacheFiles(context)).best().manifest.pages.containsKey("one"));
    }
    @Test public void conditional304AndOfflineReopenKeepDurablePage() throws Exception {
        Context context=isolated();RemoteCache cache=new RemoteCache(new RemoteCacheFiles(context));
        cache.put(record(ONE,1));
        ScreenRepository conditional=new ScreenRepository(cache,tag->{
            assertEquals(cache.modern().etag,tag);
            return new ScreenRepository.Reply(304,null,tag,cache.modern().hash,"1","1");
        },null);
        assertTrue(conditional.refresh().pages.containsKey("one"));
        ScreenRepository offline=new ScreenRepository(new RemoteCache(new RemoteCacheFiles(context)),tag->{
            throw new java.io.IOException("offline test");
        },null);
        try{offline.refresh();fail("Offline refresh unexpectedly succeeded");}
        catch(java.io.IOException expected){}
        assertTrue(offline.cached().pages.containsKey("one"));
    }
    @Test public void cacheless304RetriesUnconditionallyBeforeWritingActualFile() throws Exception {
        Context context=isolated();RemoteCache cache=new RemoteCache(new RemoteCacheFiles(context));
        final int[] requests={0};
        ScreenRepository repository=new ScreenRepository(cache,tag->{
            assertNull(tag);requests[0]++;
            if(requests[0]==1)return new ScreenRepository.Reply(304,null,null,null,null,null);
            String hash=RemoteCache.digest(ONE);
            return new ScreenRepository.Reply(200,ONE,"\""+hash+"\"",hash,"1","1");
        },null);
        assertTrue(repository.refresh().pages.containsKey("one"));
        assertEquals(2,requests[0]);
        assertTrue(new RemoteCache(new RemoteCacheFiles(context)).best().manifest.pages.containsKey("one"));
    }
    @Test public void alteredAtomicGenerationFallsBackAndFreshPublicationRecovers() throws Exception {
        Context context=isolated();RemoteCache cache=new RemoteCache(new RemoteCacheFiles(context));
        cache.put(record(ONE,1));cache.put(record(TWO,2));
        File newest=new File(context.getFilesDir(),"screens-v2-1.json");
        byte[] original=new RemoteCacheFiles(context).read(1);
        String changed=new String(original,StandardCharsets.UTF_8).replace("\"generation\":2","\"generation\":9");
        assertNotEquals(new String(original,StandardCharsets.UTF_8),changed);
        try(FileOutputStream output=new FileOutputStream(newest)){output.write(changed.getBytes(StandardCharsets.UTF_8));output.getFD().sync();}
        RemoteCache reopened=new RemoteCache(new RemoteCacheFiles(context));
        assertEquals(1,reopened.best().generation);
        reopened.put(record(TWO,3));assertEquals(3,new RemoteCache(new RemoteCacheFiles(context)).modern().generation);
    }
    @Test public void oldSixFieldSlotRemainsOfflineButDoesNotSendUnverifiedEtag() throws Exception {
        Context context=isolated();RemoteCache cache=new RemoteCache(new RemoteCacheFiles(context));cache.put(record(ONE,1));
        org.json.JSONObject old=new org.json.JSONObject(new String(new RemoteCacheFiles(context).read(0),StandardCharsets.UTF_8));
        old.remove("formatVersion");old.remove("recordHash");old.put("generation",9);old.put("etag","corrupt-old-etag");
        File first=new File(context.getFilesDir(),"screens-v2-0.json");
        try(FileOutputStream output=new FileOutputStream(first)){output.write(old.toString().getBytes(StandardCharsets.UTF_8));output.getFD().sync();}
        RemoteCache reopened=new RemoteCache(new RemoteCacheFiles(context));
        assertNull(reopened.modern());assertTrue(reopened.best().manifest.pages.containsKey("one"));
        ScreenRepository repo=new ScreenRepository(reopened,tag->{assertNull(tag);
            String hash=RemoteCache.digest(TWO);return new ScreenRepository.Reply(200,TWO,"\""+hash+"\"",hash,"3","3");},null);
        assertTrue(repo.refresh().pages.containsKey("two"));
        assertEquals(3,new RemoteCache(new RemoteCacheFiles(context)).modern().generation);
    }
    @Test public void oversizedAtomicSlotStopsBeforeUnboundedReadAndKeepsPrior() throws Exception {
        Context context=isolated();RemoteCache cache=new RemoteCache(new RemoteCacheFiles(context));
        cache.put(record(ONE,1));cache.put(record(TWO,2));
        File newest=new File(context.getFilesDir(),"screens-v2-1.json");
        try(FileOutputStream output=new FileOutputStream(newest)){
            byte[] block=new byte[8192];int remaining=RemoteCache.MAX_RECORD_BYTES+1;
            while(remaining>0){int count=Math.min(remaining,block.length);output.write(block,0,count);remaining-=count;}
            output.getFD().sync();
        }
        try{new RemoteCacheFiles(context).read(1);fail("Oversized slot was read");}
        catch(RemoteCache.CorruptSlot expected){}
        assertEquals(1,new RemoteCache(new RemoteCacheFiles(context)).best().generation);
        cache.put(record(TWO,3));
        assertEquals(3,new RemoteCache(new RemoteCacheFiles(context)).modern().generation);
    }
    @Test public void oversizedNumericIdThroughTransportIsRejectedOnApi24() throws Exception {
        String raw="{\"schemaVersion\":2,\"revision\":\"x\",\"pages\":[{\"id\":\"x\",\"title\":\"X\",\"blocks\":[{\"type\":\"button\",\"text\":\"Go\",\"action\":{\"type\":\"product\",\"productId\":9223372036854775808}}]}]}";
        byte[] bytes=raw.getBytes(StandardCharsets.UTF_8);
        java.util.concurrent.ScheduledExecutorService scheduler=java.util.concurrent.Executors.newSingleThreadScheduledExecutor();
        try(com.example.shop.network.ApiClient api=new com.example.shop.network.ApiClient("https://example.test",
            url->new java.net.HttpURLConnection(url){
                @Override public void disconnect(){}
                @Override public boolean usingProxy(){return false;}
                @Override public void connect(){}
                @Override public int getResponseCode(){return 200;}
                @Override public String getContentType(){return "application/json; charset=utf-8";}
                @Override public long getContentLengthLong(){return bytes.length;}
                @Override public java.io.InputStream getInputStream(){return new java.io.ByteArrayInputStream(bytes);}
            },com.example.shop.network.RequestContext.SYSTEM,(delay,context)->{},()->0.0,scheduler)){
            com.example.shop.network.ApiClient.Response response=api.request("GET","/api/v1/screens/v2?capabilities=core-v1",null,null,null);
            try{ScreenManifest.parseModern(response.raw);fail("Oversized ID accepted");}
            catch(org.json.JSONException expected){}
        }finally{scheduler.shutdownNow();}
    }
}
