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
        State state=State.empty();boolean failNext,failAck;
        @Override public synchronized State read(){return state;}
        @Override public synchronized boolean commit(long expected,State next){
            if(failNext||failAck&&next.pending.isEmpty()){failNext=false;throw new IllegalStateException("commit failed");}
            if(state.generation!=expected)return false;
            state=next;return true;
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
        assertEquals(AuthRepository.Logout.REVOCATION_FAILED,new AuthRepository(api,store,()->now).signOut());
        assertNull(store.read().active);assertEquals(1,store.read().pending.size());assertEquals(1,api.revokes);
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
        assertNull(store.read().active);assertTrue(store.read().pending.isEmpty());assertEquals(1,api.revokes);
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
        synchronized(revoked){assertEquals(1,revoked.size());assertEquals(OLD,revoked.get(0));}
    }
    @Test public void retryBackoffPersistsAndDuePassDoesNotBusyLoop() throws Exception {
        AtomicLong now=new AtomicLong(1000000);Store store=new Store();
        store.state=new AuthLedger.State(1,session(OLD,1,now.get()),new ArrayList<>());
        Api api=new Api();api.revokeFails=true;
        AuthRepository repository=new AuthRepository(api,store,now::get);
        assertEquals(AuthRepository.Logout.REVOCATION_FAILED,repository.signOut());
        long due=store.read().pending.get(0).nextDue;
        assertTrue(due>now.get());assertEquals(1,store.read().pending.get(0).attempts);
        AuthRepository reopened=new AuthRepository(api,store,now::get);
        assertEquals(AuthRepository.Logout.REVOCATION_FAILED,reopened.drainDue());assertEquals(1,api.revokes);
        now.set(due);
        assertEquals(AuthRepository.Logout.REVOCATION_FAILED,reopened.drainDue());
        assertEquals(2,api.revokes);assertEquals(2,store.read().pending.get(0).attempts);
        assertTrue(store.read().pending.get(0).nextDue>due);
    }
}
