package com.example.shop.data;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

/** Transaction and race tests using a strict commit-or-fail ledger fake. */
public class AuthReliabilityTest {
    private static final String OLD="AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
    private static final String NEW="BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB";
    private static JSONObject session(String token,long id,long now) throws Exception {
        return new JSONObject().put("token",token).put("expiresAt",now+3600000)
            .put("user",new JSONObject().put("id",id).put("email","a@example.com"));
    }
    private static final class Store implements AuthLedger {
        State state=State.empty();boolean failNext,failAck;Runnable afterCommit;
        @Override public synchronized State read(){return state;}
        @Override public synchronized boolean commit(long expected,State next){
            if(failNext||failAck&&next.pending.isEmpty()){failNext=false;throw new IllegalStateException("commit failed");}
            if(state.generation!=expected)return false;
            state=next;if(afterCommit!=null)afterCommit.run();return true;
        }
        @Override public synchronized void reset(){state=State.empty();}
    }
    private static final class Api implements AuthRepository.Transport {
        JSONObject login;
        boolean revokeFails,unauthorized;
        int revokes,logins;
        CountDownLatch entered,release;
        @Override public JSONObject signIn(String email,String password,boolean register) throws Exception {
            logins++;
            if(entered!=null){entered.countDown();if(!release.await(3,TimeUnit.SECONDS))throw new AssertionError("login latch");}
            return login;
        }
        @Override public JSONObject profile(String token) throws Exception {
            if(entered!=null){entered.countDown();if(!release.await(3,TimeUnit.SECONDS))throw new AssertionError("profile latch");}
            if(unauthorized)throw new AuthRepository.Unauthorized();
            return new JSONObject().put("user",new JSONObject().put("id",1).put("email","a@example.com"));
        }
        @Override public void revoke(String token) throws Exception {revokes++;if(revokeFails)throw new IOException("offline");}
    }
    @Test public void failedAtomicSignoutKeepsActiveAndSendsNoLogout() throws Exception {
        long now=1000000;Store store=new Store();store.state=new AuthLedger.State(1,session(OLD,1,now),new ArrayList<>());
        Api api=new Api();AuthRepository repository=new AuthRepository(api,store,()->now);
        store.failNext=true;
        try{repository.signOut();fail();}catch(AuthRepository.LocalStorageFailure expected){}
        assertNotNull(store.read().active);assertTrue(store.read().pending.isEmpty());assertEquals(0,api.revokes);
    }
    @Test public void queuedLogoutSurvivesRepositoryRecreationAndAckFailure() throws Exception {
        long now=1000000;Store store=new Store();store.state=new AuthLedger.State(1,session(OLD,1,now),new ArrayList<>());
        Api api=new Api();api.revokeFails=true;
        AuthRepository first=new AuthRepository(api,store,()->now);
        assertEquals(AuthRepository.Logout.PENDING,first.signOut());
        assertNull(store.read().active);assertEquals(1,store.read().pending.size());assertEquals(0,api.revokes);
        assertEquals(AuthRepository.Logout.REVOCATION_FAILED,first.retryRevocation());assertEquals(1,api.revokes);
        api.revokeFails=false;store.failAck=true;
        try{new AuthRepository(api,store,()->now).retryRevocation();fail();}catch(AuthRepository.LocalStorageFailure expected){}
        assertEquals(1,store.read().pending.size());
        store.failAck=false;
        assertEquals(AuthRepository.Logout.SIGNED_OUT,new AuthRepository(api,store,()->now).retryRevocation());
        assertTrue(store.read().pending.isEmpty());assertEquals(3,api.revokes);
    }
    @Test public void staleVerification401CannotClearNewLogin() throws Exception {
        long now=1000000;Store store=new Store();store.state=new AuthLedger.State(1,session(OLD,1,now),new ArrayList<>());
        Api verifyApi=new Api();verifyApi.unauthorized=true;verifyApi.entered=new CountDownLatch(1);verifyApi.release=new CountDownLatch(1);
        AuthRepository repository=new AuthRepository(verifyApi,store,()->now);
        AtomicReference<Throwable> outcome=new AtomicReference<>();
        Thread worker=new Thread(()->{try{repository.verify();}catch(Throwable error){outcome.set(error);}});worker.start();
        assertTrue(verifyApi.entered.await(3,TimeUnit.SECONDS));
        verifyApi.entered=null;verifyApi.login=session(NEW,2,now);
        assertEquals(2,repository.signIn("a@example.com","secret",false).id);
        verifyApi.release.countDown();worker.join(3000);
        assertFalse(worker.isAlive());assertTrue(outcome.get() instanceof AuthRepository.StaleOperation);
        assertEquals(NEW,store.read().active.getString("token"));
    }
    @Test public void logoutInvalidatesLateLoginAndKnownTokenIsRevoked() throws Exception {
        long now=1000000;Store store=new Store();Api api=new Api();api.login=session(NEW,2,now);
        api.entered=new CountDownLatch(1);api.release=new CountDownLatch(1);
        AuthRepository repository=new AuthRepository(api,store,()->now);
        AtomicReference<Throwable> outcome=new AtomicReference<>();
        Thread worker=new Thread(()->{try{repository.signIn("a@example.com","secret",false);}catch(Throwable error){outcome.set(error);}});worker.start();
        assertTrue(api.entered.await(3,TimeUnit.SECONDS));
        assertEquals(AuthRepository.Logout.SIGNED_OUT,repository.signOut());
        api.release.countDown();worker.join(3000);
        assertFalse(worker.isAlive());assertTrue(outcome.get() instanceof AuthRepository.StaleOperation);
        assertNull(store.read().active);assertEquals(1,store.read().pending.size());assertEquals(0,api.revokes);
        assertEquals(AuthRepository.Logout.SIGNED_OUT,repository.retryRevocation());
        assertTrue(store.read().pending.isEmpty());assertEquals(1,api.revokes);
    }
    @Test public void strictSessionAndProfileRejectCoercionAndIdentityMismatch() throws Exception {
        long now=1000000;
        JSONObject valid=session(OLD,1,now);
        assertEquals(1,AuthData.session(valid,now).id);
        for(Object invalid:new Object[]{"1",1.5,0,-1}){
            JSONObject row=session(OLD,1,now);row.getJSONObject("user").put("id",invalid);
            try{AuthData.session(row,now);fail();}catch(IllegalStateException expected){}
        }
        valid.put("expiresAt","1000001");
        try{AuthData.session(valid,now);fail();}catch(IllegalStateException expected){}
        JSONObject mismatch=new JSONObject().put("user",new JSONObject().put("id",2).put("email","a@example.com"));
        try{AuthData.profile(mismatch,new AuthUser(1,"a@example.com"));fail();}catch(IllegalStateException expected){}
    }
    @Test public void queueCapacityRejectsReplacementWithoutLosingActive() throws Exception {
        long now=1000000;Store store=new Store();List<AuthLedger.Pending> items=new ArrayList<>();
        for(int i=0;i<63;i++)items.add(new AuthLedger.Pending(String.format("%043d",i),now+3600000,0,0));
        store.state=new AuthLedger.State(1,session(OLD,1,now),items);
        Api api=new Api();api.login=session(NEW,2,now);api.revokeFails=true;
        try{new AuthRepository(api,store,()->now).signIn("a@example.com","secret",false);fail();}
        catch(AuthRepository.CapacityFailure expected){}
        assertEquals(OLD,store.read().active.getString("token"));assertEquals(63,store.read().pending.size());assertEquals(0,api.revokes);assertEquals(0,api.logins);
    }
    @Test public void lateOldTokenRetryCannotSignOutNewAccount() throws Exception {
        long now=1000000;Store store=new Store();List<AuthLedger.Pending> queue=new ArrayList<>();
        queue.add(new AuthLedger.Pending(OLD,now+3600000,0,0));store.state=new AuthLedger.State(1,null,queue);
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        AuthRepository.Transport transport=new AuthRepository.Transport(){
            public JSONObject signIn(String e,String p,boolean r) throws Exception{return session(NEW,2,now);}
            public JSONObject profile(String token){return null;}
            public void revoke(String token) throws Exception{entered.countDown();assertTrue(release.await(3,TimeUnit.SECONDS));}
        };
        AuthRepository repository=new AuthRepository(transport,store,()->now);
        AtomicReference<AuthRepository.Logout> outcome=new AtomicReference<>();
        Thread worker=new Thread(()->{try{outcome.set(repository.retryRevocation());}catch(Exception error){throw new AssertionError(error);}});worker.start();
        assertTrue(entered.await(3,TimeUnit.SECONDS));
        repository.signIn("a@example.com","secret",false);release.countDown();worker.join(3000);
        assertFalse(worker.isAlive());assertEquals(AuthRepository.Logout.ACTIVE_ACCOUNT,outcome.get());
        assertEquals(NEW,store.read().active.getString("token"));assertTrue(store.read().pending.isEmpty());
    }
    @Test public void laterLoginIntentWinsAndOnlyEarlierTokenIsCleaned() throws Exception {
        long now=1000000;Store store=new Store();CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        List<String> revoked=new ArrayList<>();
        AuthRepository.Transport transport=new AuthRepository.Transport(){
            public JSONObject signIn(String email,String password,boolean register) throws Exception{
                if(email.startsWith("first")){entered.countDown();assertTrue(release.await(3,TimeUnit.SECONDS));return session(OLD,1,now);}
                return session(NEW,2,now);
            }
            public JSONObject profile(String token){return null;}
            public void revoke(String token){synchronized(revoked){revoked.add(token);}}
        };
        AuthRepository repository=new AuthRepository(transport,store,()->now);
        AtomicReference<Throwable> earlier=new AtomicReference<>();
        Thread worker=new Thread(()->{try{repository.signIn("first@example.com","secret",false);}catch(Throwable error){earlier.set(error);}});worker.start();
        assertTrue(entered.await(3,TimeUnit.SECONDS));
        assertEquals(2,repository.signIn("second@example.com","secret",false).id);
        release.countDown();worker.join(3000);
        assertFalse(worker.isAlive());assertTrue(earlier.get() instanceof AuthRepository.StaleOperation);
        assertEquals(NEW,store.read().active.getString("token"));
        assertEquals(1,store.read().pending.size());
        repository.retryRevocation();
        synchronized(revoked){assertEquals(1,revoked.size());assertEquals(OLD,revoked.get(0));}
    }
    @Test public void retryBackoffPersistsAndDuePassDoesNotBusyLoop() throws Exception {
        AtomicLong now=new AtomicLong(1000000);Store store=new Store();
        store.state=new AuthLedger.State(1,session(OLD,1,now.get()),new ArrayList<>());
        Api api=new Api();api.revokeFails=true;
        AuthRepository repository=new AuthRepository(api,store,now::get);
        assertEquals(AuthRepository.Logout.PENDING,repository.signOut());
        assertEquals(AuthRepository.Logout.REVOCATION_FAILED,repository.retryRevocation());
        assertEquals(AuthRepository.Logout.REVOCATION_FAILED,repository.requestRetry());assertEquals(1,api.revokes);
        long due=store.read().pending.get(0).nextDue;
        assertTrue(due>now.get());assertEquals(1,store.read().pending.get(0).attempts);
        AuthRepository reopened=new AuthRepository(api,store,now::get);
        assertEquals(AuthRepository.Logout.REVOCATION_FAILED,reopened.drainDue());assertEquals(1,api.revokes);
        now.set(due);
        assertEquals(AuthRepository.Logout.REVOCATION_FAILED,reopened.drainDue());
        assertEquals(2,api.revokes);assertEquals(2,store.read().pending.get(0).attempts);
        assertTrue(store.read().pending.get(0).nextDue>due);
    }
    private static List<AuthLedger.Pending> queue(int size,long now){
        List<AuthLedger.Pending> items=new ArrayList<>();
        for(int i=0;i<size;i++)items.add(new AuthLedger.Pending(String.format(java.util.Locale.ROOT,"%043d",i),now+3600000,0,0));
        return items;
    }
    @Test public void auditCapacityRaceRejectsSecondLoginBeforeIssuance() throws Exception {
        long now=1000000;Store store=new Store();store.state=new AuthLedger.State(1,null,queue(63,now));
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger issued=new java.util.concurrent.atomic.AtomicInteger();
        AuthRepository.Transport transport=new AuthRepository.Transport(){
            public JSONObject signIn(String email,String password,boolean register) throws Exception{
                issued.incrementAndGet();entered.countDown();assertTrue(release.await(3,TimeUnit.SECONDS));return session(OLD,1,now);
            }
            public JSONObject profile(String token){return null;}
            public void revoke(String token) throws Exception{throw new IOException("offline");}
        };
        AuthRepository repository=new AuthRepository(transport,store,()->now);
        AtomicReference<Throwable> firstError=new AtomicReference<>();
        Thread first=new Thread(()->{try{repository.signIn("one@example.com","secret",false);}catch(Throwable error){firstError.set(error);}});first.start();
        assertTrue(entered.await(3,TimeUnit.SECONDS));
        try{repository.signIn("two@example.com","secret",false);fail();}catch(AuthRepository.CapacityFailure expected){}
        release.countDown();first.join(3000);
        assertFalse(first.isAlive());assertNull(firstError.get());assertEquals(1,issued.get());
        assertEquals(OLD,store.read().active.getString("token"));assertEquals(63,store.read().pending.size());
    }
    @Test public void fullSignedOutQueueRejectsLoginAndRegisterUntilDrainFreesSpace() throws Exception {
        long now=1000000;Store store=new Store();store.state=new AuthLedger.State(1,null,queue(64,now));
        Api api=new Api();api.login=session(NEW,2,now);
        AuthRepository repository=new AuthRepository(api,store,()->now);
        for(boolean register:new boolean[]{false,true})try{repository.signIn("a@example.com","secret",register);fail();}
        catch(AuthRepository.CapacityFailure expected){}
        assertEquals(0,api.logins);assertEquals(64,store.read().pending.size());
        assertEquals(AuthRepository.Logout.REVOCATION_FAILED,repository.retryRevocation());
        assertEquals(60,store.read().pending.size());
        assertEquals(2,repository.signIn("a@example.com","secret",false).id);
        assertEquals(1,api.logins);assertEquals(NEW,store.read().active.getString("token"));
    }
    @Test public void twoAdmissionsAtSixtyTwoRetainStaleTokenWhenRevokeFails() throws Exception {
        long now=1000000;Store store=new Store();store.state=new AuthLedger.State(1,null,queue(62,now));
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        java.util.concurrent.atomic.AtomicInteger issued=new java.util.concurrent.atomic.AtomicInteger();
        AuthRepository.Transport transport=new AuthRepository.Transport(){
            public JSONObject signIn(String email,String password,boolean register) throws Exception{
                issued.incrementAndGet();if(email.startsWith("one")){entered.countDown();assertTrue(release.await(3,TimeUnit.SECONDS));return session(OLD,1,now);}
                return session(NEW,2,now);
            }
            public JSONObject profile(String token){return null;}
            public void revoke(String token) throws Exception{throw new IOException("offline");}
        };
        AuthRepository repository=new AuthRepository(transport,store,()->now);
        AtomicReference<Throwable> earlier=new AtomicReference<>();
        Thread first=new Thread(()->{try{repository.signIn("one@example.com","secret",false);}catch(Throwable error){earlier.set(error);}});first.start();
        assertTrue(entered.await(3,TimeUnit.SECONDS));
        assertEquals(2,repository.signIn("two@example.com","secret",false).id);
        release.countDown();first.join(3000);
        assertFalse(first.isAlive());assertTrue(earlier.get() instanceof AuthRepository.StaleOperation);
        assertEquals(2,issued.get());assertEquals(NEW,store.read().active.getString("token"));
        assertEquals(63,store.read().pending.size());
        assertTrue(store.read().pending.stream().anyMatch(item->item.token.equals(OLD)));
    }
    @Test public void activeLogoutKeepsReservedLastSlotDuringPendingLogin() throws Exception {
        long now=1000000;Store store=new Store();store.state=new AuthLedger.State(1,session(OLD,1,now),queue(62,now));
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        AuthRepository.Transport transport=new AuthRepository.Transport(){
            public JSONObject signIn(String e,String p,boolean r) throws Exception{entered.countDown();assertTrue(release.await(3,TimeUnit.SECONDS));return session(NEW,2,now);}
            public JSONObject profile(String token){return null;}
            public void revoke(String token) throws Exception{throw new IOException("offline");}
        };
        AuthRepository repository=new AuthRepository(transport,store,()->now);
        AtomicReference<Throwable> outcome=new AtomicReference<>();
        Thread worker=new Thread(()->{try{repository.signIn("a@example.com","secret",false);}catch(Throwable error){outcome.set(error);}});worker.start();
        assertTrue(entered.await(3,TimeUnit.SECONDS));
        assertEquals(AuthRepository.Logout.PENDING,repository.signOut());
        assertNull(store.read().active);assertEquals(63,store.read().pending.size());
        release.countDown();worker.join(3000);
        assertTrue(outcome.get() instanceof AuthRepository.StaleOperation);
        assertNull(store.read().active);assertEquals(64,store.read().pending.size());
        assertTrue(store.read().pending.stream().anyMatch(item->item.token.equals(NEW)));
    }
    @Test public void replacementConvertsOldActiveSlotAndPreservesFutureLogoutSlot() throws Exception {
        long now=1000000;Store store=new Store();store.state=new AuthLedger.State(1,session(OLD,1,now),queue(62,now));
        Api api=new Api();api.login=session(NEW,2,now);
        AuthRepository repository=new AuthRepository(api,store,()->now);
        assertEquals(2,repository.signIn("a@example.com","secret",false).id);
        assertEquals(NEW,store.read().active.getString("token"));assertEquals(63,store.read().pending.size());
        assertTrue(store.read().pending.stream().anyMatch(item->item.token.equals(OLD)));
        assertEquals(AuthRepository.Logout.PENDING,repository.signOut());
        assertNull(store.read().active);assertEquals(64,store.read().pending.size());
        assertTrue(store.read().pending.stream().anyMatch(item->item.token.equals(NEW)));
        assertEquals(0,api.revokes);
    }
    @Test public void transportErrorAndKnownMalformedResponseReleaseAdmission() throws Exception {
        long now=1000000;Store store=new Store();store.state=new AuthLedger.State(1,null,queue(62,now));
        java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
        AuthRepository.Transport transport=new AuthRepository.Transport(){
            public JSONObject signIn(String e,String p,boolean r) throws Exception{
                int call=calls.incrementAndGet();
                if(call==1)throw new IOException("offline");
                if(call==2)return session(OLD,0,now);
                return session(NEW,2,now);
            }
            public JSONObject profile(String token){return null;}
            public void revoke(String token) throws Exception{throw new IOException("offline");}
        };
        AuthRepository repository=new AuthRepository(transport,store,()->now);
        try{repository.signIn("a@example.com","secret",false);fail();}catch(IOException expected){}
        try{repository.signIn("a@example.com","secret",false);fail();}catch(IllegalStateException expected){}
        assertEquals(63,store.read().pending.size());
        assertTrue(store.read().pending.stream().anyMatch(item->item.token.equals(OLD)));
        assertEquals(2,repository.signIn("a@example.com","secret",false).id);
        assertEquals(3,calls.get());assertEquals(NEW,store.read().active.getString("token"));
    }
    @Test public void cancelledKnownLoginRetainsTokenAndReleasesAdmission() throws Exception {
        long now=1000000;Store store=new Store();store.state=new AuthLedger.State(1,null,queue(62,now));
        com.example.shop.network.RequestContext context=new com.example.shop.network.RequestContext(com.example.shop.network.RequestContext.SYSTEM,2000);
        java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
        AuthRepository.Transport transport=new AuthRepository.Transport(){
            public JSONObject signIn(String e,String p,boolean r) throws Exception{
                if(calls.incrementAndGet()==1){context.cancel();return session(OLD,1,now);}
                return session(NEW,2,now);
            }
            public JSONObject profile(String token){return null;}
            public void revoke(String token) throws Exception{throw new IOException("offline");}
        };
        AuthRepository repository=new AuthRepository(transport,store,()->now);
        context.enter();
        try{repository.signIn("a@example.com","secret",false);fail();}
        catch(com.example.shop.network.NetworkFailure error){assertEquals(com.example.shop.network.NetworkFailure.Kind.CANCELLED,error.kind);}
        finally{context.leave();Thread.interrupted();}
        assertEquals(63,store.read().pending.size());
        assertTrue(store.read().pending.stream().anyMatch(item->item.token.equals(OLD)));
        assertEquals(2,repository.signIn("a@example.com","secret",false).id);
        assertEquals(2,calls.get());assertEquals(NEW,store.read().active.getString("token"));
    }
    @Test public void committedSignoutReturnsWhileAppOwnedRevokeIsBlocked() throws Exception {
        long now=1000000;Store store=new Store();store.state=new AuthLedger.State(1,session(OLD,1,now),new ArrayList<>());
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        AuthRepository.Transport transport=new AuthRepository.Transport(){
            public JSONObject signIn(String e,String p,boolean r){return null;}
            public JSONObject profile(String token){return null;}
            public void revoke(String token) throws Exception{entered.countDown();assertTrue(release.await(3,TimeUnit.SECONDS));throw new IOException("offline");}
        };
        AuthRepository repository=new AuthRepository(transport,store,()->now);
        AtomicReference<Thread> drain=new AtomicReference<>();
        repository.setDrainRequester(()->{Thread worker=new Thread(()->{try{repository.drainDue();}catch(Exception error){throw new AssertionError(error);}});drain.set(worker);worker.start();});
        assertEquals(AuthRepository.Logout.PENDING,repository.signOut());
        assertTrue(entered.await(3,TimeUnit.SECONDS));
        assertNull(store.read().active);assertEquals(1,store.read().pending.size());
        assertEquals(AuthRepository.Local.Kind.MISSING,repository.current().kind);
        release.countDown();drain.get().join(3000);
        assertFalse(drain.get().isAlive());assertEquals(1,store.read().pending.get(0).attempts);
    }
    @Test public void cancellationAfterLocalCommitStillReopensAsSignedOutPending() throws Exception {
        long now=1000000;Store store=new Store();store.state=new AuthLedger.State(1,session(OLD,1,now),new ArrayList<>());
        com.example.shop.network.RequestContext context=new com.example.shop.network.RequestContext(com.example.shop.network.RequestContext.SYSTEM,2000);
        store.afterCommit=context::cancel;
        AuthRepository repository=new AuthRepository(new Api(),store,()->now);
        context.enter();
        try{assertEquals(AuthRepository.Logout.PENDING,repository.signOut());}finally{context.leave();Thread.interrupted();}
        AuthRepository reopened=new AuthRepository(new Api(),store,()->now);
        assertEquals(AuthRepository.Local.Kind.MISSING,reopened.current().kind);
        assertTrue(reopened.current().revocationPending);assertNull(store.read().active);
    }
}
