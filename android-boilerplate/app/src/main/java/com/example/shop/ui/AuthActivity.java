package com.example.shop.ui;

import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import com.example.shop.R;
import com.example.shop.data.AuthRepository;
import com.example.shop.data.AuthUser;
import com.example.shop.presentation.AuthController;
import com.example.shop.presentation.AuthState;
import com.example.shop.presentation.Cancellable;
import com.example.shop.presentation.ScreenLoader;

public final class AuthActivity extends AppActivity {
    private LinearLayout content;
    private AuthController controller;
    private AutoCloseable authObserver;
    private boolean register,formVisible;
    private EditText email,password;
    private TextView message;
    private Button submit,toggle,retryStatus,resetStatus;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();titleBar(getString(R.string.account));content=scrollContent();register=state!=null?state.getBoolean("register"):services.navigation().registerMode();
        controller=new AuthController(new AuthController.Port(){
            @Override public Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done){return tasks.call(services.auth()::current,done);}
            @Override public Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done){return tasks.call(services.auth()::verify,done);}
            @Override public Cancellable signIn(String address,String secret,boolean create,ScreenLoader.Callback<AuthUser> done){
                return tasks.call(()->services.auth().signIn(address,secret,create),done);
            }
            @Override public Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done){return tasks.call(services.auth()::signOut,done);}
            @Override public Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done){return tasks.call(services.auth()::requestRetry,done);}
            @Override public Cancellable resetLocal(ScreenLoader.Callback<Boolean> done){return tasks.call(()->{services.auth().resetLocal();return true;},done);}
        },this::renderState);
        authObserver=services.auth().observe(()->runOnUiThread(()->controller.onLedgerChanged()));
        services.drainAuth();
        controller.start();
        bottomNav(NavigationState.Tab.ACCOUNT);
    }
    private void renderState(AuthState state){
        switch(state.kind){
            case VALID:
                if(formVisible&&password!=null)password.setText("");
                formVisible=false;account(state.user,getString(state.revocationPending?R.string.signed_in_pending_signout:R.string.signed_in),true,state.revocationPending);return;
            case UNVERIFIED:
                formVisible=false;account(state.user,getString(R.string.session_unverified),true,state.revocationPending);return;
            case SIGNING_OUT:
                formVisible=false;account(state.user,getString(R.string.signing_out),false,state.revocationPending);return;
            case REVOKING:
                if(state.user!=null){formVisible=false;account(state.user,getString(R.string.retrying_signout),false,state.revocationPending);return;}
                break;
            case CHECKING:
                formVisible=false;content.removeAllViews();fill(content,text(getString(R.string.checking_account),16,MUTED,false));return;
            case OFFLINE:case ERROR:case LOCAL_STORAGE_ERROR:
                if(state.user!=null){
                    formVisible=false;
                    int note=state.kind==AuthState.Kind.OFFLINE?R.string.offline_session:
                        state.kind==AuthState.Kind.LOCAL_STORAGE_ERROR?R.string.session_storage_error:R.string.session_verify_error;
                    account(state.user,getString(note),true,state.revocationPending);return;
                }
                break;
            default:break;
        }
        if(state.kind==AuthState.Kind.SIGNING_IN||state.kind==AuthState.Kind.REVOKING){
            if(!formVisible)form();
            submit.setEnabled(false);toggle.setEnabled(false);
            message.setText(state.kind==AuthState.Kind.REVOKING?R.string.retrying_signout:R.string.please_wait);
            retryStatus.setVisibility(View.GONE);return;
        }
        if(state.kind==AuthState.Kind.EXPIRED||state.kind==AuthState.Kind.REVOCATION_PENDING||state.kind==AuthState.Kind.REVOCATION_FAILED){
            if(register){register=false;formVisible=false;services.navigation().registerMode(false);}
        }
        if(!formVisible)form();
        submit.setEnabled(true);toggle.setEnabled(true);
        retryStatus.setVisibility(controller.canRetry()?View.VISIBLE:View.GONE);
        resetStatus.setVisibility(controller.canResetLocal()?View.VISIBLE:View.GONE);
        switch(state.kind){
            case EXPIRED:message.setText(R.string.session_expired);break;
            case REVOCATION_FAILED:message.setText(R.string.session_revocation_error);break;
            case REVOCATION_PENDING:message.setText(R.string.session_revocation_pending);break;
            case LOCAL_STORAGE_ERROR:message.setText(R.string.session_storage_error);break;
            case CAPACITY_ERROR:message.setText(R.string.auth_capacity_error);break;
            case OFFLINE:message.setText(R.string.connection_retry);break;
            case ERROR:message.setText(authError(state.httpStatus));break;
            default:message.setText("");break;
        }
    }
    private int authError(int status){
        if(status==401||status==400)return R.string.auth_invalid;
        if(status==409)return R.string.auth_exists;
        if(status==429)return R.string.auth_limited;
        return R.string.auth_error;
    }
    private void form(){
        formVisible=true;content.removeAllViews();
        fill(content,text(getString(register?R.string.create_account_title:R.string.welcome_back),24,INK,true));space(content,16);
        email=new EditText(this);email.setSingleLine(true);email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setHint(R.string.email_address);tint(email);fill(content,email);space(content,10);
        password=new EditText(this);password.setSingleLine(true);password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        password.setHint(R.string.password_hint);tint(password);fill(content,password);space(content,16);
        message=text("",14,MUTED,false);fill(content,message);
        submit=button(getString(register?R.string.register:R.string.log_in),true,this::signIn);
        toggle=button(getString(register?R.string.already_registered:R.string.create_account),false,()->{register=!register;services.navigation().registerMode(register);form();});
        fill(content,submit);space(content,8);fill(content,toggle);
        retryStatus=button(getString(R.string.retry),false,()->controller.retry());fill(content,retryStatus);retryStatus.setVisibility(View.GONE);
        resetStatus=button(getString(R.string.reset_local_session),false,this::confirmReset);fill(content,resetStatus);resetStatus.setVisibility(View.GONE);
    }
    private void signIn(){
        String address=email.getText().toString().trim(),secret=password.getText().toString();
        if(!android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches()){email.setError(getString(R.string.invalid_email));return;}
        if(secret.length()<8||secret.length()>128){password.setError(getString(R.string.invalid_password));return;}
        controller.signIn(address,secret,register);
    }
    private void account(AuthUser user,String note,boolean allowLogout,boolean pending){
        content.removeAllViews();fill(content,text(getString(R.string.your_account),24,INK,true));space(content,12);
        fill(content,text(user==null?"":user.email,16,INK,false));space(content,8);
        fill(content,text(note,14,MUTED,false));space(content,20);
        if(controller.canRetry()){fill(content,button(getString(R.string.retry),false,()->controller.retry()));space(content,8);}
        else if(pending){fill(content,button(getString(R.string.retry_pending_signout),false,()->controller.retryPending()));space(content,8);}
        if(controller.canResetLocal()){fill(content,button(getString(R.string.reset_local_session),false,this::confirmReset));space(content,8);}
        if(allowLogout)fill(content,button(getString(R.string.log_out),true,()->{
            register=false;services.navigation().registerMode(false);controller.signOut();
        }));
    }
    private void confirmReset(){
        new android.app.AlertDialog.Builder(this).setTitle(R.string.reset_local_session)
            .setMessage(R.string.reset_local_session_warning)
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.reset_local_session,(dialog,which)->{
                register=false;services.navigation().registerMode(false);controller.resetLocal();
            }).show();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        if(ownsRoute(services.navigation().current()))services.navigation().registerMode(register);
        state.putBoolean("register",register);super.onSaveInstanceState(state);
    }
    @Override protected void captureNavigationAnchor(){services.navigation().registerMode(register);}
    @Override protected void onDestroy(){
        try{authObserver.close();}catch(Exception ignored){}
        controller.close();super.onDestroy();
    }
}
