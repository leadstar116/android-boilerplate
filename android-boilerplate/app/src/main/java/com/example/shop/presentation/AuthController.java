package com.example.shop.presentation;

import com.example.shop.data.AuthRepository;
import com.example.shop.data.AuthUser;
import com.example.shop.network.ApiClient;
import com.example.shop.network.NetworkFailure;

/** Account transitions; saved sessions remain unverified until /auth/me succeeds. */
public final class AuthController {
    public interface Port {
        Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done);
        Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done);
        Cancellable signIn(String email,String password,boolean register,ScreenLoader.Callback<AuthUser> done);
        Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done);
        Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done);
        Cancellable resetLocal(ScreenLoader.Callback<Boolean> done);
    }
    public interface View {void render(AuthState state);}
    private final Port port;
    private final View view;
    private final RequestTracker requests=new RequestTracker();
    private AuthUser account;
    private boolean pendingRevocation;
    private Runnable retryAction;
    private boolean recoveryAvailable;
    private AuthState.Kind lastKind;
    private boolean refreshAfterSignIn;
    private boolean capacityBlocked;
    private boolean signInFailure,signOutFailure,resetEvent,resetAmbiguous;
    private int lastHttpStatus;
    private long operationGeneration,readSequence;
    public AuthController(Port port,View view){this.port=port;this.view=view;}
    private void emit(AuthState.Kind kind,int httpStatus){
        lastKind=kind;lastHttpStatus=httpStatus;
        recoveryAvailable=kind==AuthState.Kind.LOCAL_STORAGE_ERROR;
        view.render(new AuthState(kind,account,pendingRevocation,httpStatus));
    }
    private void invalidateReads(){operationGeneration++;requests.cancel("ledger-read");}
    private void beginOperation(){
        invalidateReads();signInFailure=false;signOutFailure=false;resetEvent=false;resetAmbiguous=false;
    }
    private interface LocalDecision {void done(AuthRepository.Local local,Exception error);}
    /** A ledger read never shares the active authentication intent's cancellation lane. */
    private void readLocal(LocalDecision decision){
        long owner=operationGeneration;
        long ticket=requests.begin("ledger-read",Long.toString(++readSequence));
        if(ticket<0)return;
        requests.attach("ledger-read",ticket,port.current((local,error)->{
            if(!requests.complete("ledger-read",ticket)||owner!=operationGeneration)return;
            decision.done(local,error);
        }));
    }
    public void start(){
        long ticket=requests.begin("account","current");if(ticket<0)return;
        beginOperation();
        account=null;pendingRevocation=false;retryAction=null;emit(AuthState.Kind.CHECKING,0);
        requests.attach("account",ticket,port.current((local,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null||local==null){retryAction=this::start;emit(AuthState.Kind.LOCAL_STORAGE_ERROR,0);return;}
            pendingRevocation=local.revocationPending;
            if(!pendingRevocation)capacityBlocked=false;
            if(local.kind==AuthRepository.Local.Kind.MISSING){
                retryAction=local.revocationPending?this::retryRevocation:null;
                emit(capacityBlocked?AuthState.Kind.CAPACITY_ERROR:
                    local.revocationPending?(local.revocationFailed?AuthState.Kind.REVOCATION_FAILED:AuthState.Kind.REVOCATION_PENDING):AuthState.Kind.SIGNED_OUT,0);return;
            }
            if(local.kind==AuthRepository.Local.Kind.EXPIRED){retryAction=local.revocationPending?this::retryRevocation:null;emit(capacityBlocked?AuthState.Kind.CAPACITY_ERROR:AuthState.Kind.EXPIRED,0);return;}
            account=local.user;emit(AuthState.Kind.UNVERIFIED,0);verify();
        }));
    }
    public void verify(){
        long ticket=requests.begin("account","verify");if(ticket<0)return;
        retryAction=null;emit(AuthState.Kind.UNVERIFIED,0);
        requests.attach("account",ticket,port.verify((result,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null){
                retryAction=this::verify;
                emit(error instanceof AuthRepository.LocalStorageFailure?AuthState.Kind.LOCAL_STORAGE_ERROR:
                    FailureKind.offline(error)?AuthState.Kind.OFFLINE:AuthState.Kind.ERROR,httpStatus(error));return;
            }
            if(result==null){retryAction=this::verify;emit(AuthState.Kind.ERROR,0);return;}
            if(result.kind==AuthRepository.Verification.Kind.VALID){account=result.user;retryAction=null;emit(AuthState.Kind.VALID,0);}
            else {account=null;retryAction=null;emit(result.kind==AuthRepository.Verification.Kind.EXPIRED?AuthState.Kind.EXPIRED:AuthState.Kind.SIGNED_OUT,0);}
        }));
    }
    public void signIn(String email,String password,boolean register){
        if(lastKind==AuthState.Kind.CHECKING||lastKind==AuthState.Kind.UNVERIFIED||
            (lastKind==AuthState.Kind.VALID&&account!=null)||isExclusiveBusy()||capacityBlocked)return;
        long ticket=requests.begin("account","sign-in");if(ticket<0)return;
        beginOperation();refreshAfterSignIn=false;
        account=null;retryAction=null;emit(AuthState.Kind.SIGNING_IN,0);
        requests.attach("account",ticket,port.signIn(email,password,register,(session,error)->{
            if(!requests.complete("account",ticket))return;
            boolean changed=refreshAfterSignIn;refreshAfterSignIn=false;
            if(error!=null){
                signInFailure=true;
                if(error instanceof AuthRepository.CapacityFailure){
                    capacityBlocked=true;pendingRevocation=true;retryAction=null;emit(AuthState.Kind.CAPACITY_ERROR,0);
                    if(changed)reconcileSignInFailure();return;
                }
                emit(error instanceof AuthRepository.LocalStorageFailure?AuthState.Kind.LOCAL_STORAGE_ERROR:
                    FailureKind.offline(error)?AuthState.Kind.OFFLINE:AuthState.Kind.ERROR,httpStatus(error));
                if(changed)reconcileSignInFailure();return;
            }
            if(session==null){signInFailure=true;emit(AuthState.Kind.ERROR,0);if(changed)reconcileSignInFailure();return;}
            account=session;emit(AuthState.Kind.VALID,0);
            if(changed)start();
        }));
    }
    private void reconcileSignInFailure(){
        final AuthState.Kind failure=lastKind;final int status=lastHttpStatus;
        readLocal((local,error)->{
            if(!signInFailure)return;
            if(error!=null||local==null)return; // The known failure remains; a later event may retry the read.
            if(local.kind==AuthRepository.Local.Kind.UNVERIFIED){start();return;}
            pendingRevocation=local.revocationPending;
            if(capacityBlocked&&!pendingRevocation){
                capacityBlocked=false;signInFailure=false;retryAction=null;
                emit(local.kind==AuthRepository.Local.Kind.EXPIRED?AuthState.Kind.EXPIRED:AuthState.Kind.SIGNED_OUT,0);
            }else emit(failure,status);
        });
    }
    public void signOut(){
        if(account==null||isExclusiveBusy())return;
        long ticket=requests.begin("account","sign-out");if(ticket<0)return;
        beginOperation();
        retryAction=null;emit(AuthState.Kind.SIGNING_OUT,0);
        requests.attach("account",ticket,port.signOut((result,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null){reconcileSignOutFailure();return;}
            if(result==null){reconcileSignOutFailure();return;}
            if(result==AuthRepository.Logout.ACTIVE_ACCOUNT){start();return;}
            invalidateReads();
            account=null;
            pendingRevocation=result==AuthRepository.Logout.PENDING;
            retryAction=result==AuthRepository.Logout.PENDING?this::retryRevocation:null;
            emit(result==AuthRepository.Logout.PENDING?AuthState.Kind.REVOCATION_PENDING:AuthState.Kind.SIGNED_OUT,0);
        }));
    }
    private void settleLocalSignOut(AuthRepository.Local local){
        requests.cancel("account");invalidateReads();signOutFailure=false;
        account=null;pendingRevocation=local.revocationPending;
        retryAction=local.revocationPending?this::retryRevocation:null;
        if(local.kind==AuthRepository.Local.Kind.EXPIRED){emit(AuthState.Kind.EXPIRED,0);return;}
        emit(local.revocationPending?(local.revocationFailed?AuthState.Kind.REVOCATION_FAILED:
            AuthState.Kind.REVOCATION_PENDING):AuthState.Kind.SIGNED_OUT,0);
    }
    private void reconcileSignOutInFlight(){
        readLocal((local,error)->{
            if(lastKind!=AuthState.Kind.SIGNING_OUT||error!=null||local==null)return;
            if(local.kind!=AuthRepository.Local.Kind.UNVERIFIED){settleLocalSignOut(local);return;}
            if(local.user!=null&&account!=null&&
                (local.user.id!=account.id||!local.user.email.equals(account.email))){start();return;}
            pendingRevocation=local.revocationPending;
            emit(AuthState.Kind.SIGNING_OUT,0);
        });
    }
    private void reconcileSignOutFailure(){
        signOutFailure=true;
        readLocal((local,error)->{
            if(!signOutFailure)return;
            if(error!=null||local==null){retryAction=this::start;emit(AuthState.Kind.LOCAL_STORAGE_ERROR,0);return;}
            pendingRevocation=local.revocationPending;
            if(local.kind!=AuthRepository.Local.Kind.UNVERIFIED){settleLocalSignOut(local);return;}
            account=local.user;retryAction=this::signOut;emit(AuthState.Kind.LOCAL_STORAGE_ERROR,0);
        });
    }
    private void retryRevocation(){
        if(isExclusiveBusy()||lastKind==AuthState.Kind.UNVERIFIED)return;
        long ticket=requests.begin("account","retry-revocation");if(ticket<0)return;
        final AuthState.Kind previousKind=lastKind;
        final Runnable previousRetry=retryAction;
        retryAction=null;emit(AuthState.Kind.REVOKING,0);
        requests.attach("account",ticket,port.retryRevocation((result,error)->{
            if(!requests.complete("account",ticket))return;
            if(account!=null){
                if(error instanceof AuthRepository.LocalStorageFailure){retryAction=this::start;emit(AuthState.Kind.LOCAL_STORAGE_ERROR,0);return;}
                if(result==AuthRepository.Logout.SIGNED_OUT){start();return;}
                pendingRevocation=true;
                retryAction=previousRetry;
                emit(previousKind,0);return;
            }
            if(result==AuthRepository.Logout.ACTIVE_ACCOUNT){start();return;}
            if(error!=null||result==null||result==AuthRepository.Logout.REVOCATION_FAILED||result==AuthRepository.Logout.PENDING){
                retryAction=this::retryRevocation;
                if(result==AuthRepository.Logout.PENDING||result==AuthRepository.Logout.REVOCATION_FAILED)pendingRevocation=true;
                emit(error instanceof AuthRepository.LocalStorageFailure?AuthState.Kind.LOCAL_STORAGE_ERROR:
                    capacityBlocked?AuthState.Kind.CAPACITY_ERROR:
                    result==AuthRepository.Logout.PENDING?AuthState.Kind.REVOCATION_PENDING:AuthState.Kind.REVOCATION_FAILED,0);
            }else{capacityBlocked=false;pendingRevocation=false;emit(AuthState.Kind.SIGNED_OUT,0);}
        }));
    }
    private boolean isExclusiveBusy(){return lastKind==AuthState.Kind.SIGNING_IN||lastKind==AuthState.Kind.SIGNING_OUT||
        lastKind==AuthState.Kind.REVOKING||lastKind==AuthState.Kind.RESETTING;}
    public void retry(){if(retryAction!=null&&!isExclusiveBusy()&&lastKind!=AuthState.Kind.UNVERIFIED)retryAction.run();}
    public void retryPending(){if(pendingRevocation)retryRevocation();}
    public void onLedgerChanged(){
        if(lastKind==AuthState.Kind.SIGNING_IN){refreshAfterSignIn=true;return;}
        if(lastKind==AuthState.Kind.SIGNING_OUT){reconcileSignOutInFlight();return;}
        if(lastKind==AuthState.Kind.RESETTING){resetEvent=true;return;}
        if(resetAmbiguous){resetEvent=true;reconcileResetAmbiguity();return;}
        if(signOutFailure){reconcileSignOutFailure();return;}
        if(signInFailure){reconcileSignInFailure();return;}
        start();
    }
    public boolean canRetry(){return retryAction!=null;}
    public boolean canResetLocal(){return recoveryAvailable;}
    public boolean isResetOutcomeUncertain(){return resetAmbiguous;}
    public void resetLocal(){
        if(!recoveryAvailable||isExclusiveBusy())return;
        long ticket=requests.begin("account","reset-local");if(ticket<0)return;
        beginOperation();
        retryAction=null;emit(AuthState.Kind.RESETTING,0);
        requests.attach("account",ticket,port.resetLocal((result,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null||!Boolean.TRUE.equals(result)){
                resetAmbiguous=(error instanceof NetworkFailure&&
                    ((NetworkFailure)error).kind==NetworkFailure.Kind.TIMEOUT)||(error==null&&result==null);
                retryAction=resetAmbiguous?this::reconcileResetAmbiguity:this::start;
                if(resetAmbiguous&&resetEvent)reconcileResetAmbiguity();
                else emit(AuthState.Kind.LOCAL_STORAGE_ERROR,0);
                return;
            }
            resetAmbiguous=false;resetEvent=false;
            capacityBlocked=false;pendingRevocation=false;
            account=null;start();
        }));
    }
    private void reconcileResetAmbiguity(){
        if(!resetAmbiguous)return;
        readLocal((local,error)->{
            if(!resetAmbiguous)return;
            if(error==null&&local!=null&&local.kind==AuthRepository.Local.Kind.MISSING&&
                !local.revocationPending){
                resetAmbiguous=false;resetEvent=false;capacityBlocked=false;account=null;start();return;
            }
            if(error==null&&local!=null){resetAmbiguous=false;resetEvent=false;}
            retryAction=resetAmbiguous?this::reconcileResetAmbiguity:this::start;
            emit(AuthState.Kind.LOCAL_STORAGE_ERROR,0);
        });
    }
    private static int httpStatus(Exception error){return error instanceof ApiClient.ApiException?((ApiClient.ApiException)error).status:0;}
    public void close(){operationGeneration++;requests.close();retryAction=null;resetAmbiguous=false;}
}
