package com.example.shop.data;

import com.example.shop.network.ApiClient;
import com.example.shop.network.RequestContext;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Session coordination with explicit local-storage and remote-revocation outcomes. */
public final class AuthRepository {
    public interface Transport {
        JSONObject signIn(String email,String password,boolean register) throws Exception;
        JSONObject profile(String token) throws Exception;
        void revoke(String token) throws Exception;
    }
    public static final class Unauthorized extends Exception {}
    public static final class LocalStorageFailure extends Exception {
        public LocalStorageFailure(Throwable cause){super("Local session storage unavailable",cause);}
    }
    public static final class Verification {
        public enum Kind { VALID, MISSING, EXPIRED }
        public final Kind kind;
        public final JSONObject profile;
        private Verification(Kind kind,JSONObject profile){this.kind=kind;this.profile=profile;}
        public static Verification valid(JSONObject profile){return new Verification(Kind.VALID,profile);}
        public static Verification missing(){return new Verification(Kind.MISSING,null);}
        public static Verification expired(){return new Verification(Kind.EXPIRED,null);}
    }
    public enum Logout { SIGNED_OUT, REVOCATION_FAILED }

    private final Transport transport;
    private final SessionAccess store;
    private final List<String> pendingRevocations=new ArrayList<>();
    public AuthRepository(ApiClient api,SessionAccess store){this(new Transport(){
        @Override public JSONObject signIn(String email,String password,boolean register) throws Exception{
            JSONObject input=new JSONObject().put("email",email).put("password",password);
            return api.request("POST","/api/v1/auth/"+(register?"register":"login"),input,null,null).body;
        }
        @Override public JSONObject profile(String token) throws Exception{
            try{return api.request("GET","/api/v1/auth/me",null,token,null).body;}
            catch(ApiClient.ApiException error){if(error.status==401)throw new Unauthorized();throw error;}
        }
        @Override public void revoke(String token) throws Exception{
            api.request("POST","/api/v1/auth/logout",null,token,null);
        }
    },store);}
    public AuthRepository(Transport transport,SessionAccess store){this.transport=transport;this.store=store;}
    public synchronized SessionAccess.Read current() throws LocalStorageFailure{return readLocal();}
    public synchronized JSONObject signIn(String email,String password,boolean register) throws Exception{
        JSONObject session=transport.signIn(email,password,register);
        if(session==null||session.getString("token").isEmpty()||session.getJSONObject("user")==null||session.getLong("expiresAt")<=System.currentTimeMillis())
            throw new IllegalStateException("Invalid session response");
        RequestContext.checkCurrent();
        try{store.save(session);}catch(Exception error){
            try{transport.revoke(session.getString("token"));}catch(Exception ignored){}
            throw new LocalStorageFailure(error);
        }
        return session;
    }
    public synchronized Verification verify() throws Exception{
        SessionAccess.Read local=readLocal();
        if(local.kind==SessionAccess.Read.Kind.MISSING)return Verification.missing();
        if(local.kind==SessionAccess.Read.Kind.EXPIRED)return Verification.expired();
        String token;
        try{token=local.session.getString("token");}catch(Exception error){throw new LocalStorageFailure(error);}
        try{
            JSONObject profile=transport.profile(token);
            if(profile==null||profile.optJSONObject("user")==null)throw new IllegalStateException("Invalid profile response");
            RequestContext.checkCurrent();
            return Verification.valid(profile);
        }
        catch(Unauthorized error){RequestContext.checkCurrent();clearLocal();return Verification.expired();}
    }
    public synchronized Logout signOut() throws Exception{
        SessionAccess.Read local=readLocal();
        if(local.kind!=SessionAccess.Read.Kind.PRESENT)return retryRevocation();
        String token;
        try{token=local.session.getString("token");}catch(Exception error){throw new LocalStorageFailure(error);}
        RequestContext.checkCurrent();
        clearLocal();
        pendingRevocations.add(token);
        return retryRevocation();
    }
    /** Best-effort in-memory retry after local logout; never restores the deleted session. */
    public synchronized Logout retryRevocation(){
        for(Iterator<String> it=pendingRevocations.iterator();it.hasNext();){
            String token=it.next();
            try{transport.revoke(token);it.remove();}catch(Exception ignored){}
        }
        return pendingRevocations.isEmpty()?Logout.SIGNED_OUT:Logout.REVOCATION_FAILED;
    }
    private SessionAccess.Read readLocal() throws LocalStorageFailure{
        try{return store.read();}catch(Exception error){throw new LocalStorageFailure(error);}
    }
    private void clearLocal() throws LocalStorageFailure{
        try{store.clear();}catch(Exception error){throw new LocalStorageFailure(error);}
    }
}
