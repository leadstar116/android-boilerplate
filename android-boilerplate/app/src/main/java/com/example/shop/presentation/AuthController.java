package com.example.shop.presentation;

import com.example.shop.data.AuthRepository;
import com.example.shop.data.SessionAccess;
import com.example.shop.network.ApiClient;
import org.json.JSONObject;

/** Account transitions; saved sessions remain unverified until /auth/me succeeds. */
public final class AuthController {
    public interface Port {
        Cancellable current(ScreenLoader.Callback<SessionAccess.Read> done);
        Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done);
        Cancellable signIn(String email,String password,boolean register,ScreenLoader.Callback<JSONObject> done);
        Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done);
        Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done);
    }
    public interface View {void render(AuthState state);}
    private final Port port;
    private final View view;
    private final RequestTracker requests=new RequestTracker();
    private JSONObject account;
    private Runnable retryAction;
    public AuthController(Port port,View view){this.port=port;this.view=view;}
    private void emit(AuthState.Kind kind,int httpStatus){
        view.render(new AuthState(kind,account==null?null:account.optJSONObject("user"),httpStatus));
    }
    public void start(){
        long ticket=requests.begin("account","current");if(ticket<0)return;
        account=null;retryAction=null;emit(AuthState.Kind.CHECKING,0);
        requests.attach("account",ticket,port.current((local,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null||local==null){retryAction=this::start;emit(AuthState.Kind.LOCAL_STORAGE_ERROR,0);return;}
            if(local.kind==SessionAccess.Read.Kind.MISSING){emit(AuthState.Kind.SIGNED_OUT,0);return;}
            if(local.kind==SessionAccess.Read.Kind.EXPIRED){emit(AuthState.Kind.EXPIRED,0);return;}
            account=local.session;emit(AuthState.Kind.UNVERIFIED,0);verify();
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
            if(result.kind==AuthRepository.Verification.Kind.VALID){account=result.profile;retryAction=null;emit(AuthState.Kind.VALID,0);}
            else {account=null;retryAction=null;emit(result.kind==AuthRepository.Verification.Kind.EXPIRED?AuthState.Kind.EXPIRED:AuthState.Kind.SIGNED_OUT,0);}
        }));
    }
    public void signIn(String email,String password,boolean register){
        long ticket=requests.begin("account","sign-in");if(ticket<0)return;
        account=null;retryAction=null;emit(AuthState.Kind.SIGNING_IN,0);
        requests.attach("account",ticket,port.signIn(email,password,register,(session,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null){emit(error instanceof AuthRepository.LocalStorageFailure?AuthState.Kind.LOCAL_STORAGE_ERROR:
                FailureKind.offline(error)?AuthState.Kind.OFFLINE:AuthState.Kind.ERROR,httpStatus(error));return;}
            if(session==null){emit(AuthState.Kind.ERROR,0);return;}
            account=session;emit(AuthState.Kind.VALID,0);
        }));
    }
    public void signOut(){
        long ticket=requests.begin("account","sign-out");if(ticket<0)return;
        retryAction=null;emit(AuthState.Kind.SIGNING_OUT,0);
        requests.attach("account",ticket,port.signOut((result,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null){retryAction=this::signOut;emit(error instanceof AuthRepository.LocalStorageFailure?AuthState.Kind.LOCAL_STORAGE_ERROR:AuthState.Kind.ERROR,0);return;}
            if(result==null){retryAction=this::signOut;emit(AuthState.Kind.ERROR,0);return;}
            account=null;
            retryAction=result==AuthRepository.Logout.REVOCATION_FAILED?this::retryRevocation:null;
            emit(result==AuthRepository.Logout.REVOCATION_FAILED?AuthState.Kind.REVOCATION_FAILED:AuthState.Kind.SIGNED_OUT,0);
        }));
    }
    private void retryRevocation(){
        long ticket=requests.begin("account","retry-revocation");if(ticket<0)return;
        retryAction=null;emit(AuthState.Kind.REVOKING,0);
        requests.attach("account",ticket,port.retryRevocation((result,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null||result==AuthRepository.Logout.REVOCATION_FAILED){
                retryAction=this::retryRevocation;emit(AuthState.Kind.REVOCATION_FAILED,0);
            }else emit(AuthState.Kind.SIGNED_OUT,0);
        }));
    }
    public void retry(){if(retryAction!=null)retryAction.run();}
    public boolean canRetry(){return retryAction!=null;}
    private static int httpStatus(Exception error){return error instanceof ApiClient.ApiException?((ApiClient.ApiException)error).status:0;}
    public void close(){requests.close();retryAction=null;}
}
