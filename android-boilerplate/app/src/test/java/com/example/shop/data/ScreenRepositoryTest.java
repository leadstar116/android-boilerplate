package com.example.shop.data;

import com.example.shop.update.RemoteCache;
import com.example.shop.update.ScreenManifest;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public class ScreenRepositoryTest {
    private static final String V1="{\"schemaVersion\":1,\"revision\":\"old\",\"pages\":[{\"id\":\"old\",\"title\":\"Old\",\"blocks\":[]}]}",
        V2="{\"schemaVersion\":2,\"revision\":\"one\",\"pages\":[{\"id\":\"one\",\"title\":\"One\",\"blocks\":[]}]}",
        V3="{\"schemaVersion\":2,\"revision\":\"two\",\"pages\":[{\"id\":\"two\",\"title\":\"Two\",\"blocks\":[]}]}",
        BAD="{\"schemaVersion\":2,\"revision\":\"bad\",\"pages\":[{\"id\":\"bad\",\"title\":\"Bad\",\"blocks\":[{\"type\":\"script\"}]}]}";
    private static final class Memory implements RemoteCache.Store {
        final byte[][] slots=new byte[2][];boolean fail;
        public byte[] read(int slot){return slots[slot]==null?null:slots[slot].clone();}
        public void write(int slot,byte[] bytes) throws Exception{if(fail)throw new java.io.IOException("injected");slots[slot]=bytes.clone();}
    }
    private static ScreenRepository.Reply reply(String raw,long generation) throws Exception {
        String digest=RemoteCache.digest(raw);
        return new ScreenRepository.Reply(200,raw,"\""+digest+"\"",digest,String.valueOf(generation),String.valueOf(generation));
    }
    @Test public void twoValidatedSlotsSurviveCorruptNewestAndFailedWrite() throws Exception {
        Memory memory=new Memory();RemoteCache cache=new RemoteCache(memory);
        cache.put(RemoteCache.validated(ScreenManifest.MODERN_VARIANT,V2,RemoteCache.digest(V2),"\""+RemoteCache.digest(V2)+"\"",1,1));
        memory.fail=true;
        try{cache.put(RemoteCache.validated(ScreenManifest.MODERN_VARIANT,V3,RemoteCache.digest(V3),"\""+RemoteCache.digest(V3)+"\"",2,2));fail();}
        catch(java.io.IOException expected){}
        assertTrue(cache.best().manifest.pages.containsKey("one"));
        memory.fail=false;cache.put(RemoteCache.validated(ScreenManifest.MODERN_VARIANT,V3,RemoteCache.digest(V3),"\""+RemoteCache.digest(V3)+"\"",2,2));
        memory.slots[1]="corrupt".getBytes(StandardCharsets.UTF_8);
        assertTrue(cache.best().manifest.pages.containsKey("one"));
    }
    @Test public void legacyMigrationCommitsBeforeClearingOldPreference() throws Exception {
        Memory memory=new Memory();RemoteCache cache=new RemoteCache(memory);
        final int[] cleared={0};
        ScreenRepository.Legacy legacy=new ScreenRepository.Legacy(){
            public String json(){return V1;}public String etag(){return "stale-old-etag";}
            public boolean clear(){cleared[0]++;return true;}
        };
        ScreenRepository repo=new ScreenRepository(cache,tag->{throw new AssertionError();},legacy);
        memory.fail=true;assertTrue(repo.cached()==null);assertEquals(0,cleared[0]);
        memory.fail=false;assertTrue(repo.cached().pages.containsKey("old"));assertEquals(1,cleared[0]);
        assertEquals("v1",cache.best().variant);
    }
    @Test public void conditionalAndCacheless304UseCorrectVariant() throws Exception {
        Memory memory=new Memory();RemoteCache cache=new RemoteCache(memory);final int[] calls={0};
        ScreenRepository repo=new ScreenRepository(cache,tag->{
            calls[0]++;if(calls[0]==1){assertNull(tag);return new ScreenRepository.Reply(304,null,null,null,null,null);}
            assertNull(tag);return reply(V2,1);
        },null);
        assertTrue(repo.refresh().pages.containsKey("one"));assertEquals(2,calls[0]);
        ScreenRepository conditional=new ScreenRepository(cache,tag->{
            assertEquals(cache.modern().etag,tag);return new ScreenRepository.Reply(304,null,tag,cache.modern().hash,"1","1");
        },null);
        assertTrue(conditional.refresh().pages.containsKey("one"));
        ScreenRepository sameBytesNewGeneration=new ScreenRepository(cache,tag->
            new ScreenRepository.Reply(304,null,tag,cache.modern().hash,"2","1"),null);
        assertTrue(sameBytesNewGeneration.refresh().pages.containsKey("one"));
        assertEquals(2,cache.modern().generation);
    }
    @Test public void invalidAndUnsupportedResponsesRetainGoodContent() throws Exception {
        Memory memory=new Memory();RemoteCache cache=new RemoteCache(memory);
        ScreenRepository good=new ScreenRepository(cache,tag->reply(V2,1),null);good.refresh();
        for(ScreenRepository.Reply invalid:new ScreenRepository.Reply[]{reply(BAD,2),
            new ScreenRepository.Reply(200,V3,"\"wrong\"","bad","2","2")}){
            ScreenRepository repo=new ScreenRepository(cache,tag->invalid,null);
            try{repo.refresh();fail();}catch(ScreenRepository.ValidationFailure expected){}
            assertTrue(repo.cached().pages.containsKey("one"));
        }
        ScreenRepository unsupported=new ScreenRepository(cache,tag->new ScreenRepository.Reply(406,null,null,null,null,null),null);
        try{unsupported.refresh();fail();}catch(ScreenRepository.UnsupportedUpdate expected){}
        assertTrue(unsupported.cached().pages.containsKey("one"));
    }
    @Test public void cancellationAfterResponseNeverWritesCandidate() throws Exception {
        Memory memory=new Memory();RemoteCache cache=new RemoteCache(memory);
        com.example.shop.network.RequestContext context=new com.example.shop.network.RequestContext(
            com.example.shop.network.RequestContext.SYSTEM,2000);
        ScreenRepository repository=new ScreenRepository(cache,tag->{context.cancel();return reply(V2,1);},null);
        context.enter();
        try{repository.refresh();fail();}
        catch(com.example.shop.network.NetworkFailure failure){
            assertEquals(com.example.shop.network.NetworkFailure.Kind.CANCELLED,failure.kind);
        }finally{context.leave();Thread.interrupted();}
        assertNull(cache.best());
    }
    @Test public void staleRefreshCannotReplaceNewerCommitAndRollbackNeedsHigherGeneration() throws Exception {
        Memory memory=new Memory();RemoteCache cache=new RemoteCache(memory);
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        final int[] calls={0};AtomicReference<Throwable> error=new AtomicReference<>();
        ScreenRepository repo=new ScreenRepository(cache,tag->{
            synchronized(calls){calls[0]++;if(calls[0]==2)return reply(V3,2);}
            entered.countDown();assertTrue(release.await(3,TimeUnit.SECONDS));return reply(V2,1);
        },null);
        Thread old=new Thread(()->{try{repo.refresh();}catch(Throwable failure){error.set(failure);}});old.start();
        assertTrue(entered.await(3,TimeUnit.SECONDS));assertTrue(repo.refresh().pages.containsKey("two"));
        release.countDown();old.join(3000);assertFalse(old.isAlive());assertNull(error.get());
        assertEquals(2,cache.best().generation);
        ScreenRepository rollback=new ScreenRepository(cache,tag->reply(V2,3),null);
        assertTrue(rollback.refresh().pages.containsKey("one"));assertEquals(3,cache.best().generation);
    }
}
