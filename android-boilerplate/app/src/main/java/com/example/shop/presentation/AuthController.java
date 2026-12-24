package com.example.shop.presentation;

import com.example.shop.data.AuthRepository;
import com.example.shop.data.AuthUser;
import com.example.shop.network.ApiClient;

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
    public AuthController(Port port,View view){this.port=port;this.view=view;}
    private void emit(AuthState.Kind kind,int httpStatus){
        lastKind=kind;
        recoveryAvailable=kind==AuthState.Kind.LOCAL_STORAGE_ERROR;
        view.render(new AuthState(kind,account,pendingRevocation,httpStatus));
    }
    public void start(){
        long ticket=requests.begin("account","current");if(ticket<0)return;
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
        account=null;retryAction=null;emit(AuthState.Kind.SIGNING_IN,0);
        requests.attach("account",ticket,port.signIn(email,password,register,(session,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null){
                refreshAfterSignIn=false;
                if(error instanceof AuthRepository.CapacityFailure){capacityBlocked=true;pendingRevocation=true;retryAction=null;emit(AuthState.Kind.CAPACITY_ERROR,0);return;}
                emit(error instanceof AuthRepository.LocalStorageFailure?AuthState.Kind.LOCAL_STORAGE_ERROR:
                    FailureKind.offline(error)?AuthState.Kind.OFFLINE:AuthState.Kind.ERROR,httpStatus(error));return;
            }
            if(session==null){refreshAfterSignIn=false;emit(AuthState.Kind.ERROR,0);return;}
            account=session;emit(AuthState.Kind.VALID,0);
            if(refreshAfterSignIn){refreshAfterSignIn=false;start();}
        }));
    }
    public void signOut(){
        if(account==null||isExclusiveBusy())return;
        long ticket=requests.begin("account","sign-out");if(ticket<0)return;
        retryAction=null;emit(AuthState.Kind.SIGNING_OUT,0);
        requests.attach("account",ticket,port.signOut((result,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null){reconcileSignOutFailure();return;}
            if(result==null){retryAction=this::signOut;emit(AuthState.Kind.ERROR,0);return;}
            if(result==AuthRepository.Logout.ACTIVE_ACCOUNT){start();return;}
            account=null;
            pendingRevocation=result==AuthRepository.Logout.PENDING;
            retryAction=result==AuthRepository.Logout.PENDING?this::retryRevocation:null;
            emit(result==AuthRepository.Logout.PENDING?AuthState.Kind.REVOCATION_PENDING:AuthState.Kind.SIGNED_OUT,0);
        }));
    }
    private void reconcileSignOutFailure(){
        long ticket=requests.begin("account","reconcile-signout");if(ticket<0)return;
        requests.attach("account",ticket,port.current((local,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null||local==null){account=null;retryAction=this::start;emit(AuthState.Kind.LOCAL_STORAGE_ERROR,0);return;}
            pendingRevocation=local.revocationPending;
            if(local.kind==AuthRepository.Local.Kind.MISSING){
                account=null;retryAction=local.revocationPending?this::retryRevocation:null;
                emit(local.revocationPending?(local.revocationFailed?AuthState.Kind.REVOCATION_FAILED:AuthState.Kind.REVOCATION_PENDING):AuthState.Kind.SIGNED_OUT,0);return;
            }
            if(local.kind==AuthRepository.Local.Kind.EXPIRED){account=null;emit(AuthState.Kind.EXPIRED,0);return;}
            account=local.user;retryAction=this::signOut;emit(AuthState.Kind.LOCAL_STORAGE_ERROR,0);
        }));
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
        if(lastKind==AuthState.Kind.RESETTING)return;
        start();
    }
    public boolean canRetry(){return retryAction!=null;}
    public boolean canResetLocal(){return recoveryAvailable;}
    public void resetLocal(){
        if(!recoveryAvailable||isExclusiveBusy())return;
        long ticket=requests.begin("account","reset-local");if(ticket<0)return;
        retryAction=null;emit(AuthState.Kind.RESETTING,0);
        requests.attach("account",ticket,port.resetLocal((result,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null||!Boolean.TRUE.equals(result)){retryAction=this::start;emit(AuthState.Kind.LOCAL_STORAGE_ERROR,0);return;}
            capacityBlocked=false;pendingRevocation=false;
            account=null;start();
        }));
    }
    private static int httpStatus(Exception error){return error instanceof ApiClient.ApiException?((ApiClient.ApiException)error).status:0;}
    public void close(){requests.close();retryAction=null;}
}
