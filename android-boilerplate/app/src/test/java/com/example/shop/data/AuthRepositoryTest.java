package com.example.shop.data;

import org.json.JSONObject;
import org.junit.Test;
import java.io.IOException;
import java.util.ArrayList;
import com.example.shop.network.NetworkFailure;
import com.example.shop.network.RequestContext;
import static org.junit.Assert.*;

public class AuthRepositoryTest {
    private static final String TOKEN="AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";
    private static final class MemoryStore implements AuthLedger {
        JSONObject saved;
        boolean failRead,failSave,failClear;
        long generation;java.util.List<Pending> pending=new ArrayList<>();
        public State read(){if(failRead)throw new IllegalStateException("read");return new State(generation,saved,pending);}
        public boolean commit(long expected,State next){
            if(expected!=generation)return false;
            if(next.active==null&&failClear||next.active!=null&&failSave)throw new IllegalStateException("commit");
            saved=next.active;pending=new ArrayList<>(next.pending);generation=next.generation;return true;
        }
        public void reset(){saved=null;pending.clear();generation=0;}
    }
    private static final class FakeTransport implements AuthRepository.Transport {
        boolean unauthorized,offline,revokeFails,badProfile;
        Exception profileFailure;
        int revokeCalls,profileCalls;
        public JSONObject signIn(String e,String p,boolean r) throws Exception{return new JSONObject().put("token",TOKEN).put("expiresAt",System.currentTimeMillis()+3600000).put("user",new JSONObject().put("id",1).put("email",e));}
        public JSONObject profile(String token) throws Exception{
            profileCalls++;if(unauthorized)throw new AuthRepository.Unauthorized();if(profileFailure!=null)throw profileFailure;if(offline)throw new IOException("offline");
            return badProfile?new JSONObject():new JSONObject().put("user",new JSONObject().put("id",1).put("email","a@example.com"));
        }
        public void revoke(String token) throws Exception{revokeCalls++;if(revokeFails)throw new IOException("offline");}
    }
    private static JSONObject session() throws Exception{return new JSONObject().put("token",TOKEN).put("expiresAt",System.currentTimeMillis()+3600000).put("user",new JSONObject().put("id",1).put("email","a@example.com"));}
    @Test public void unauthorizedExpiresButOfflinePreservesLocalSession() throws Exception {
        MemoryStore store=new MemoryStore();store.saved=session();FakeTransport api=new FakeTransport();AuthRepository repository=new AuthRepository(api,store);
        api.offline=true;
        try{repository.verify();fail();}catch(IOException expected){}
        assertNotNull(store.saved);
        api.offline=false;api.unauthorized=true;
        assertEquals(AuthRepository.Verification.Kind.EXPIRED,repository.verify().kind);
        assertNull(store.saved);
    }
    @Test public void localStorageAndRevocationFailuresAreSeparate() throws Exception {
        MemoryStore store=new MemoryStore();store.saved=session();FakeTransport api=new FakeTransport();AuthRepository repository=new AuthRepository(api,store);
        store.failClear=true;
        try{repository.signOut();fail();}catch(AuthRepository.LocalStorageFailure expected){}
        assertEquals(0,api.revokeCalls);assertNotNull(store.saved);
        store.failClear=false;api.revokeFails=true;
        assertEquals(AuthRepository.Logout.PENDING,repository.signOut());
        assertNull(store.saved);assertEquals(0,api.revokeCalls);
        assertEquals(AuthRepository.Logout.REVOCATION_FAILED,repository.retryRevocation());
        assertEquals(1,api.revokeCalls);
        api.revokeFails=false;
        assertEquals(AuthRepository.Logout.SIGNED_OUT,repository.retryRevocation());
        assertEquals(2,api.revokeCalls);
        store.failRead=true;
        try{repository.current();fail();}catch(AuthRepository.LocalStorageFailure expected){}
    }
    @Test public void failedPersistenceDoesNotReportSuccessfulSignIn() throws Exception {
        MemoryStore store=new MemoryStore();store.failSave=true;FakeTransport api=new FakeTransport();AuthRepository repository=new AuthRepository(api,store);
        try{repository.signIn("a@example.com","password",false);fail();}catch(AuthRepository.LocalStorageFailure expected){}
        assertEquals(1,store.pending.size());
        assertEquals(AuthRepository.Logout.SIGNED_OUT,repository.retryRevocation());
        assertEquals(1,api.revokeCalls);
    }
    @Test public void locallyExpiredSessionSkipsNetworkVerification() throws Exception {
        FakeTransport api=new FakeTransport();MemoryStore store=new MemoryStore();store.saved=session();store.saved.put("expiresAt",1);
        assertEquals(AuthRepository.Verification.Kind.EXPIRED,new AuthRepository(api,store).verify().kind);
        assertEquals(0,api.profileCalls);
    }
    @Test public void malformedProfileDoesNotValidateSavedSession() throws Exception {
        MemoryStore store=new MemoryStore();store.saved=session();FakeTransport api=new FakeTransport();api.badProfile=true;
        try{new AuthRepository(api,store).verify();fail();}catch(IllegalStateException expected){}
        assertNotNull(store.saved);
    }
    @Test public void timeoutAndServerFailureDoNotClearSavedSession() throws Exception {
        MemoryStore store=new MemoryStore();store.saved=session();FakeTransport api=new FakeTransport();
        AuthRepository repository=new AuthRepository(api,store);
        for(NetworkFailure.Kind kind:new NetworkFailure.Kind[]{NetworkFailure.Kind.TIMEOUT,NetworkFailure.Kind.HTTP,NetworkFailure.Kind.TLS}){
            api.profileFailure=new NetworkFailure(kind,"safe failure");
            try{repository.verify();fail();}catch(NetworkFailure expected){assertEquals(kind,expected.kind);}
            assertNotNull(store.saved);
        }
        assertEquals(3,api.profileCalls);
    }
    @Test public void cancelledSignInCannotPersistLateResponse() throws Exception{
        MemoryStore store=new MemoryStore();RequestContext context=new RequestContext(RequestContext.SYSTEM,2_000);
        AuthRepository.Transport transport=new AuthRepository.Transport(){
            public JSONObject signIn(String email,String password,boolean register) throws Exception{
                context.cancel();return new JSONObject().put("token",TOKEN).put("expiresAt",System.currentTimeMillis()+3_600_000)
                    .put("user",new JSONObject().put("id",1).put("email",email));
            }
            public JSONObject profile(String token){return null;}
            public void revoke(String token){}
        };
        context.enter();
        try{new AuthRepository(transport,store).signIn("a@example.com","pw",false);fail();}
        catch(NetworkFailure error){assertEquals(NetworkFailure.Kind.CANCELLED,error.kind);}
        finally{context.leave();}
        assertNull(store.saved);
    }
}
