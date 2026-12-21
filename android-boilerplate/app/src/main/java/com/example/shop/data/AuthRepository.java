package com.example.shop.data;

import com.example.shop.network.ApiClient;
import com.example.shop.network.RequestContext;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;

/** App-owned authentication coordinator. The lock covers local transitions, never HTTP. */
public final class AuthRepository {
    public interface Transport {
        JSONObject signIn(String email,String password,boolean register) throws Exception;
        JSONObject profile(String token) throws Exception;
        void revoke(String token) throws Exception;
    }
    public interface Clock {long now();}
    public static final class Unauthorized extends Exception {}
    public static class LocalStorageFailure extends Exception {
        public LocalStorageFailure(Throwable cause){super("Local session storage unavailable",cause);}
    }
    public static final class CapacityFailure extends LocalStorageFailure {
        public CapacityFailure(){super(new IllegalStateException("Pending revocation capacity reached"));}
    }
    public static final class StaleOperation extends Exception {}
    public static final class Local {
        public enum Kind { MISSING, UNVERIFIED, EXPIRED }
        public final Kind kind;
        public final AuthUser user;
        public final boolean revocationPending;
        public final boolean revocationFailed;
        private Local(Kind kind,AuthUser user,boolean pending,boolean failed){this.kind=kind;this.user=user;this.revocationPending=pending;this.revocationFailed=failed;}
        public static Local unverified(AuthUser user){return new Local(Kind.UNVERIFIED,user,false,false);}
        public static Local unverified(AuthUser user,boolean pending){return new Local(Kind.UNVERIFIED,user,pending,false);}
        public static Local missing(boolean pending,boolean failed){return new Local(Kind.MISSING,null,pending,failed);}
    }
    public static final class Verification {
        public enum Kind { VALID, MISSING, EXPIRED }
        public final Kind kind;
        public final AuthUser user;
        private Verification(Kind kind,AuthUser user){this.kind=kind;this.user=user;}
        public static Verification valid(AuthUser user){return new Verification(Kind.VALID,user);}
        public static Verification missing(){return new Verification(Kind.MISSING,null);}
        public static Verification expired(){return new Verification(Kind.EXPIRED,null);}
    }
    public enum Logout { SIGNED_OUT, PENDING, REVOCATION_FAILED, ACTIVE_ACCOUNT }
    private final Object gate=new Object();
    private final Transport transport;
    private final AuthLedger store;
    private final Clock clock;
    private long intent;
    private int reservations;
    private boolean draining;
    private volatile Runnable drainRequester=()->{};
    private final java.util.concurrent.CopyOnWriteArrayList<Runnable> observers=new java.util.concurrent.CopyOnWriteArrayList<>();
    public AuthRepository(ApiClient api,AuthLedger store){this(new Transport(){
        @Override public JSONObject signIn(String email,String password,boolean register) throws Exception{
            JSONObject input=new JSONObject().put("email",email).put("password",password);
            ApiClient.Response response=api.request("POST","/api/v1/auth/"+(register?"register":"login"),input,null,null);
            if(response.status!=(register?201:200)||response.body==null)throw new IllegalStateException("Invalid session response");
            return response.body;
        }
        @Override public JSONObject profile(String token) throws Exception{
            try{
                ApiClient.Response response=api.request("GET","/api/v1/auth/me",null,token,null);
                if(response.status!=200||response.body==null)throw new IllegalStateException("Invalid profile response");
                return response.body;
            }
            catch(ApiClient.ApiException error){if(error.status==401)throw new Unauthorized();throw error;}
        }
        @Override public void revoke(String token) throws Exception{
            if(api.request("POST","/api/v1/auth/logout",null,token,null).status!=204)throw new IllegalStateException("Invalid logout response");
        }
    },store,System::currentTimeMillis);}
    public AuthRepository(Transport transport,AuthLedger store){this(transport,store,System::currentTimeMillis);}
    public AuthRepository(Transport transport,AuthLedger store,Clock clock){this.transport=transport;this.store=store;this.clock=clock;}
    public void setDrainRequester(Runnable requester){if(requester==null)throw new IllegalArgumentException("Missing drain requester");drainRequester=requester;}
    public AutoCloseable observe(Runnable listener){observers.add(listener);return ()->observers.remove(listener);}
    private void changed(){for(Runnable observer:observers)try{observer.run();}catch(RuntimeException ignored){}}
    private void requestDrain(){try{drainRequester.run();}catch(RuntimeException ignored){}}
    private AuthLedger.State read() throws LocalStorageFailure {
        try{return store.read();}catch(Exception error){throw new LocalStorageFailure(error);}
    }
    private void commit(AuthLedger.State old,JSONObject active,List<AuthLedger.Pending> pending) throws LocalStorageFailure {
        try{if(!store.commit(old.generation,new AuthLedger.State(old.generation+1,active,pending)))throw new IllegalStateException("Authentication state changed");}
        catch(Exception error){throw new LocalStorageFailure(error);}
    }
    private static String activeToken(AuthLedger.State state) throws Exception{return state.active==null?null:AuthData.token(state.active);}
    private static List<AuthLedger.Pending> pendingWith(AuthLedger.State state,String token,long expiry) throws CapacityFailure {
        List<AuthLedger.Pending> next=new ArrayList<>(state.pending);
        for(AuthLedger.Pending item:next)if(item.token.equals(token))return next;
        if(next.size()>=AuthData.MAX_PENDING)throw new CapacityFailure();
        next.add(new AuthLedger.Pending(token,expiry,0,0));return next;
    }
    public Local current() throws Exception {
        AuthLedger.State state=read();boolean pending=!state.pending.isEmpty(),failed=false;
        for(AuthLedger.Pending item:state.pending)if(item.attempts>0){failed=true;break;}
        if(state.active==null)return new Local(Local.Kind.MISSING,null,pending,failed);
        AuthUser user=AuthUser.from(state.active.getJSONObject("user"));
        Object expiry=state.active.opt("expiresAt");
        if(!(expiry instanceof Integer||expiry instanceof Long))throw new LocalStorageFailure(new IllegalStateException("Invalid saved session"));
        if(((Number)expiry).longValue()<=clock.now())return new Local(Local.Kind.EXPIRED,null,pending,failed);
        return new Local(Local.Kind.UNVERIFIED,user,pending,failed);
    }
    public AuthUser signIn(String email,String password,boolean register) throws Exception {
        final long mine;
        synchronized(gate){
            AuthLedger.State before=read();
            if(before.pending.size()+(before.active==null?0:1)+reservations>=AuthData.MAX_PENDING)throw new CapacityFailure();
            reservations++;mine=++intent;
        }
        boolean held=true;String token=null;
        long now=clock.now();long expiry=now>=0&&now<=Long.MAX_VALUE-AuthData.MAX_TOKEN_AGE?now+AuthData.MAX_TOKEN_AGE:Long.MAX_VALUE;
        try{
            JSONObject response=transport.signIn(email,password,register);
            token=AuthData.token(response);
            expiry=AuthData.expiry(response,clock.now());
            AuthUser user=AuthData.session(response,clock.now());
            synchronized(gate){
                RequestContext.checkCurrent();
                if(mine!=intent)throw new StaleOperation();
                AuthLedger.State old=read();String previous=activeToken(old);
                List<AuthLedger.Pending> pending=new ArrayList<>(old.pending);
                for(AuthLedger.Pending item:pending)if(item.token.equals(token))throw new IllegalStateException("Invalid session response");
                if(previous!=null&&!previous.equals(token))pending=pendingWith(old,previous,old.active.getLong("expiresAt"));
                if(pending.size()+reservations>AuthData.MAX_PENDING)throw new CapacityFailure();
                commit(old,response,pending);
                reservations--;held=false;
            }
            changed();requestDrain();return user;
        }catch(Exception failure){
            if(token!=null){
                // Keep this admission slot until its known token is durable or cleanup has failed.
                try{enqueueKnown(token,expiry);changed();requestDrain();}
                catch(Exception cleanupFailure){
                    failure.addSuppressed(cleanupFailure);
                    try{
                        boolean notActive;
                        synchronized(gate){notActive=!token.equals(activeToken(read()));}
                        if(notActive)transport.revoke(token);
                    }catch(Exception ignored){}
                }
            }
            throw failure;
        }finally{
            if(held)synchronized(gate){reservations--;}
        }
    }
    private void enqueueKnown(String token,long expiry) throws Exception {
        synchronized(gate){
            AuthLedger.State old=read();if(token.equals(activeToken(old)))return;
            List<AuthLedger.Pending> next=pendingWith(old,token,expiry);
            if(next.size()+(old.active==null?0:1)+reservations-1>AuthData.MAX_PENDING)throw new CapacityFailure();
            if(next.size()!=old.pending.size())commit(old,old.active,next);
        }
    }
    public Verification verify() throws Exception {
        final long mine;final String token;final AuthUser expected;
        synchronized(gate){
            mine=intent;AuthLedger.State old=read();
            if(old.active==null)return Verification.missing();
            token=AuthData.token(old.active);expected=AuthUser.from(old.active.getJSONObject("user"));
            if(old.active.getLong("expiresAt")<=clock.now())return Verification.expired();
        }
        try{
            JSONObject response=transport.profile(token);AuthUser actual=AuthData.profile(response,expected);
            synchronized(gate){
                RequestContext.checkCurrent();
                if(mine!=intent||!token.equals(activeToken(read())))throw new StaleOperation();
                return Verification.valid(actual);
            }
        }catch(Unauthorized error){
            synchronized(gate){
                RequestContext.checkCurrent();
                AuthLedger.State old=read();
                if(mine!=intent||!token.equals(activeToken(old)))throw new StaleOperation();
                commit(old,null,old.pending);
            }
            changed();return Verification.expired();
        }
    }
    public Logout signOut() throws Exception {
        boolean committed=false,pending;
        synchronized(gate){
            ++intent;AuthLedger.State old=read();
            if(old.active!=null){
                String token=activeToken(old);
                List<AuthLedger.Pending> next=pendingWith(old,token,old.active.getLong("expiresAt"));
                RequestContext.checkCurrent();
                commit(old,null,next);
                committed=true;pending=!next.isEmpty();
            }else{
                pending=!old.pending.isEmpty();
            }
        }
        if(committed)changed();
        if(pending)requestDrain();
        return pending?Logout.PENDING:Logout.SIGNED_OUT;
    }
    /** Request an app-owned due pass without making the Activity wait for network I/O. */
    public Logout requestRetry() throws LocalStorageFailure {
        Logout local;
        synchronized(gate){
            AuthLedger.State state=read();boolean failed=false;
            for(AuthLedger.Pending item:state.pending)if(item.attempts>0){failed=true;break;}
            local=state.active!=null?Logout.ACTIVE_ACCOUNT:
                state.pending.isEmpty()?Logout.SIGNED_OUT:failed?Logout.REVOCATION_FAILED:Logout.PENDING;
        }
        if(local!=Logout.SIGNED_OUT)requestDrain();
        return local;
    }
    /** One bounded app-owned pass. A failed/ambiguous POST remains durable for a later logical retry. */
    public Logout retryRevocation() throws Exception {return drain(false);}
    public Logout drainDue() throws Exception {return drain(true);}
    private Logout drain(boolean dueOnly) throws Exception {
        synchronized(gate){if(draining)return status();draining=true;}
        try{
            int handled=0;java.util.Set<String> attempted=new java.util.HashSet<>();
            while(handled<4){
                AuthLedger.Pending item=null;
                synchronized(gate){
                    AuthLedger.State state=read();
                    String active=activeToken(state);
                    for(AuthLedger.Pending candidate:state.pending){
                        if(!candidate.token.equals(active)&&!attempted.contains(candidate.token)&&(!dueOnly||candidate.nextDue<=clock.now())){item=candidate;break;}
                    }
                }
                if(item==null)break;
                handled++;attempted.add(item.token);
                boolean success=false;Exception failed=null;
                try{transport.revoke(item.token);success=true;}catch(Exception error){failed=error;}
                synchronized(gate){
                    AuthLedger.State old=read();List<AuthLedger.Pending> next=new ArrayList<>(old.pending);
                    int index=-1;for(int i=0;i<next.size();i++)if(next.get(i).token.equals(item.token)){index=i;break;}
                    if(index<0)continue;
                    if(success)next.remove(index);
                    else{
                        int attempts=Math.min(100,item.attempts+1);
                        long delay=Math.min(3600000L,5000L*(1L<<Math.min(10,attempts-1)));
                        delay+=Math.abs(item.token.hashCode()%1000);
                        if(failed instanceof ApiClient.ApiException){
                            ApiClient.ApiException api=(ApiClient.ApiException)failed;
                            if(api.status==429)delay=Math.max(delay,retryAfterMillis(api.retryAfter,clock.now()));
                        }
                        next.set(index,new AuthLedger.Pending(item.token,item.expiresAt,attempts,clock.now()+delay));
                    }
                    commit(old,old.active,next);
                }
                changed();
            }
            synchronized(gate){return status();}
        }finally{synchronized(gate){draining=false;}}
    }
    private Logout status() throws LocalStorageFailure {
        AuthLedger.State state=read();
        if(state.active!=null)return Logout.ACTIVE_ACCOUNT;
        return state.pending.isEmpty()?Logout.SIGNED_OUT:Logout.REVOCATION_FAILED;
    }
    private static long retryAfterMillis(String value,long now){
        if(value==null)return 0;
        String trimmed=value.trim();
        if(trimmed.matches("[0-9]+"))try{
            long seconds=Long.parseLong(trimmed);return seconds>=86400?86400000L:seconds*1000;
        }catch(NumberFormatException ignored){return 86400000L;}
        java.text.SimpleDateFormat format=new java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'",java.util.Locale.US);
        format.setTimeZone(java.util.TimeZone.getTimeZone("GMT"));format.setLenient(false);
        java.text.ParsePosition position=new java.text.ParsePosition(0);
        java.util.Date date=format.parse(trimmed,position);
        return date!=null&&position.getIndex()==trimmed.length()?Math.min(86400000L,Math.max(0,date.getTime()-now)):0;
    }
    public void resetLocal() throws LocalStorageFailure {
        synchronized(gate){++intent;try{store.reset();}catch(Exception error){throw new LocalStorageFailure(error);}}
        changed();
    }
    /** Only an actual protected-request 401 for the same token may clear the current account. */
    public boolean protectedUnauthorized(String token) throws LocalStorageFailure {
        boolean cleared;
        synchronized(gate){
            AuthLedger.State old=read();
            try{if(old.active==null||!token.equals(activeToken(old)))return false;}
            catch(Exception error){throw new LocalStorageFailure(error);}
            ++intent;commit(old,null,old.pending);cleared=true;
        }
        if(cleared)changed();return true;
    }
}
