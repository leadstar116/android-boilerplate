package com.example.shop.ui;

import android.os.Build;
import android.os.Bundle;
import android.content.Intent;
import android.text.InputType;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import com.example.shop.R;
import com.example.shop.data.AuthRepository;
import com.example.shop.data.AuthUser;
import com.example.shop.data.ThemeTokens;
import com.example.shop.presentation.AuthController;
import com.example.shop.presentation.AuthState;
import com.example.shop.presentation.AuthViewPolicy;
import com.example.shop.presentation.Cancellable;
import com.example.shop.presentation.ScreenLoader;

/** Native Account tab. Repository state and form mode render through one policy. */
public final class AuthActivity extends AppActivity {
    private LinearLayout content,formBlock,identityBlock;
    private AuthController controller;
    private AutoCloseable authObserver;
    private AuthViewPolicy.Mode mode;
    private AuthState currentState;
    private AuthViewPolicy policy;
    private boolean resetAwaiting,signOutAwaiting,active=true,passwordVisible;
    private long modeIntentGeneration=-1,deferredLoginGeneration=-1;
    private EditText email,password;
    private TextView heading,status,pendingNote,identity;
    private Button submit,toggle,reveal,retryStatus,retryPending,resetStatus,logout;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        root();titleBar(getString(R.string.account));content=scrollContent();
        mode=(state!=null?state.getBoolean("register"):services.navigation().registerMode())?
            AuthViewPolicy.Mode.REGISTER:AuthViewPolicy.Mode.LOGIN;
        resetAwaiting=state!=null&&state.getBoolean("reset_awaiting");
        signOutAwaiting=state!=null&&state.getBoolean("signout_awaiting");
        modeIntentGeneration=state==null?-1:state.getLong("mode_intent_generation",-1);
        deferredLoginGeneration=state==null?-1:state.getLong("deferred_login_generation",-1);
        buildBody();
        bottomNav(NavigationState.Tab.ACCOUNT);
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
        authObserver=services.auth().observe(()->runOnUiThread(()->{
            if(active&&!isDestroyed())controller.onLedgerChanged();
        }));
        services.drainAuth();
        controller.start();
    }
    private void buildBody(){
        content.setPadding(0,dp(12),0,dp(24));
        heading=text("",24,INK,true);section(heading,10);
        status=text("",14,MUTED,false);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        section(status,8);
        pendingNote=text("",14,MUTED,false);section(pendingNote,8);
        identityBlock=vertical();identityBlock.setPadding(dp(16),dp(16),dp(16),dp(16));
        identityBlock.setBackground(ShopControls.surface(this,SURFACE,ThemeTokens.CONTROL_OUTLINE,16));
        identity=text("",16,INK,false);fill(identityBlock,identity);space(identityBlock,12);
        logout=button(getString(R.string.log_out),true,()->{
            if(policy!=null&&policy.signOut){signOutAwaiting=true;
                modeIntentGeneration=services.navigation().registerModeGeneration();controller.signOut();}
        });
        fill(identityBlock,logout);section(identityBlock,12);

        formBlock=vertical();formBlock.setPadding(dp(16),dp(16),dp(16),dp(16));
        formBlock.setBackground(ShopControls.surface(this,SURFACE,ThemeTokens.CONTROL_OUTLINE,16));
        TextView emailLabel=text(getString(R.string.email_address),14,INK,true);fill(formBlock,emailLabel);
        email=new EditText(this);email.setId(View.generateViewId());emailLabel.setLabelFor(email.getId());
        email.setSingleLine(true);email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setImeOptions(EditorInfo.IME_ACTION_NEXT);email.setHint(R.string.email_address);
        email.setSaveEnabled(false);ShopControls.field(this,email);
        if(Build.VERSION.SDK_INT>=26)email.setAutofillHints(View.AUTOFILL_HINT_EMAIL_ADDRESS);
        fill(formBlock,email);space(formBlock,12);

        TextView passwordLabel=text(getString(R.string.password_label),14,INK,true);fill(formBlock,passwordLabel);
        LinearLayout passwordRow=horizontal();
        password=new EditText(this);password.setId(View.generateViewId());passwordLabel.setLabelFor(password.getId());
        password.setSingleLine(true);password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        password.setTransformationMethod(PasswordTransformationMethod.getInstance());
        password.setImeOptions(EditorInfo.IME_ACTION_DONE);password.setHint(R.string.password_hint);
        password.setSaveEnabled(false);ShopControls.field(this,password);
        if(Build.VERSION.SDK_INT>=26)password.setAutofillHints(View.AUTOFILL_HINT_PASSWORD);
        passwordRow.addView(password,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));
        reveal=button(getString(R.string.show_password_short),false,this::togglePassword);
        reveal.setMinWidth(dp(48));reveal.setMinHeight(dp(48));
        reveal.setContentDescription(getString(R.string.show_password));
        passwordRow.addView(reveal,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,ViewGroup.LayoutParams.WRAP_CONTENT));
        fill(formBlock,passwordRow);space(formBlock,16);
        submit=button("",true,this::submitForm);fill(formBlock,submit);space(formBlock,8);
        toggle=button("",false,this::toggleMode);fill(formBlock,toggle);
        password.setOnEditorActionListener((v,action,event)->{
            if(action==EditorInfo.IME_ACTION_DONE){submitForm();return true;}return false;
        });
        section(formBlock,12);
        retryStatus=button(getString(R.string.retry),false,()->{if(policy!=null&&policy.retry)controller.retry();});
        action(retryStatus);
        retryPending=button(getString(R.string.retry_pending_signout),false,()->{
            if(policy!=null&&policy.retryPending)controller.retryPending();
        });action(retryPending);
        resetStatus=button(getString(R.string.reset_local_session),false,this::confirmReset);action(resetStatus);
    }
    private void section(View child,int bottomDp){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.bottomMargin=dp(bottomDp);
        content.addView(child,params);
    }
    private void action(Button child){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);params.topMargin=dp(8);
        content.addView(child,params);
    }
    void renderState(AuthState state){
        if(!active||isDestroyed())return;
        AuthState previous=currentState;currentState=state;
        if(previous!=null&&previous.kind==AuthState.Kind.SIGNING_IN&&state.kind!=AuthState.Kind.SIGNING_IN)clearPassword();
        if(resetAwaiting&&state.kind==AuthState.Kind.SIGNED_OUT){
            resetAwaiting=false;completeLoginMode();
        }else if(resetAwaiting&&state.kind==AuthState.Kind.LOCAL_STORAGE_ERROR&&
            !controller.isResetOutcomeUncertain()){resetAwaiting=false;}
        if(signOutAwaiting&&(state.kind==AuthState.Kind.SIGNED_OUT||state.kind==AuthState.Kind.REVOCATION_PENDING||
            state.kind==AuthState.Kind.REVOCATION_FAILED||state.kind==AuthState.Kind.EXPIRED)){
            signOutAwaiting=false;completeLoginMode();
        }else if(signOutAwaiting&&(state.kind==AuthState.Kind.LOCAL_STORAGE_ERROR||state.kind==AuthState.Kind.ERROR)){
            signOutAwaiting=false;
        }
        policy=AuthViewPolicy.derive(state,mode,controller.canRetry(),controller.canResetLocal());
        heading.setText(policy.identity?R.string.your_account:policy.form?
            mode==AuthViewPolicy.Mode.REGISTER?R.string.create_account_title:R.string.welcome_back:R.string.account);
        int statusId=statusText(policy.status);
        CharSequence next=statusId==0?"":getString(statusId);
        if(!next.toString().contentEquals(status.getText()))status.setText(next);
        status.setTextColor(policy.verified?ThemeTokens.SUCCESS:isError(policy.status)?ThemeTokens.ERROR:MUTED);
        status.setVisibility(next.length()==0?View.GONE:View.VISIBLE);
        pendingNote.setText(R.string.previous_signout_pending);
        pendingNote.setVisibility(policy.pendingNote?View.VISIBLE:View.GONE);
        identityBlock.setVisibility(policy.identity?View.VISIBLE:View.GONE);
        identity.setText(state.user==null?"":getString(policy.verified?R.string.verified_account_email:R.string.saved_account_email,state.user.email));
        logout.setVisibility(policy.signOut?View.VISIBLE:View.GONE);
        formBlock.setVisibility(policy.form?View.VISIBLE:View.GONE);
        submit.setText(mode==AuthViewPolicy.Mode.REGISTER?R.string.register:R.string.log_in);
        toggle.setText(mode==AuthViewPolicy.Mode.REGISTER?R.string.already_registered:R.string.create_account);
        toggle.setSelected(mode==AuthViewPolicy.Mode.REGISTER);
        toggle.setContentDescription(getString(mode==AuthViewPolicy.Mode.REGISTER?R.string.already_registered:R.string.create_account));
        submit.setEnabled(policy.submit);toggle.setEnabled(policy.changeMode);
        retryStatus.setVisibility(policy.retry?View.VISIBLE:View.GONE);
        retryPending.setVisibility(policy.retryPending?View.VISIBLE:View.GONE);
        resetStatus.setVisibility(policy.reset?View.VISIBLE:View.GONE);
        if(!policy.form&&state.kind!=AuthState.Kind.SIGNING_IN)clearPassword();
    }
    private int statusText(AuthViewPolicy.Status value){
        switch(value){
            case CHECKING:return R.string.checking_account;
            case UNVERIFIED:return R.string.session_unverified;
            case VERIFIED:return R.string.signed_in;
            case EXPIRED:return R.string.session_expired;
            case SIGNING_IN:return mode==AuthViewPolicy.Mode.REGISTER?R.string.creating_account:R.string.logging_in;
            case SIGNING_OUT:return R.string.signing_out;
            case REVOKING:return R.string.retrying_signout;
            case OFFLINE_USER:return R.string.offline_session;
            case OFFLINE_FORM:return R.string.connection_retry;
            case VERIFY_ERROR:return R.string.session_verify_error;
            case INVALID:return mode==AuthViewPolicy.Mode.REGISTER?R.string.auth_validation_error:R.string.auth_invalid;
            case DUPLICATE:return R.string.auth_exists;
            case LIMITED:return R.string.auth_limited;
            case REQUEST_ERROR:return R.string.auth_error;
            case STORAGE_ERROR:return R.string.session_storage_error;
            case CAPACITY:return R.string.auth_capacity_error;
            case REVOCATION_PENDING:return R.string.session_revocation_pending;
            case REVOCATION_FAILED:return R.string.session_revocation_error;
            case REVOCATION_PENDING_USER:return R.string.previous_signout_pending_user;
            case REVOCATION_FAILED_USER:return R.string.previous_signout_failed_user;
            case RESETTING:return R.string.resetting_local_session;
            default:return 0;
        }
    }
    private static boolean isError(AuthViewPolicy.Status value){
        switch(value){
            case OFFLINE_USER:case OFFLINE_FORM:case VERIFY_ERROR:case INVALID:case DUPLICATE:
            case LIMITED:case REQUEST_ERROR:case STORAGE_ERROR:case CAPACITY:
            case REVOCATION_FAILED:case REVOCATION_FAILED_USER:return true;
            default:return false;
        }
    }
    private void submitForm(){
        if(policy==null||!policy.submit)return;
        String address=email.getText().toString().trim(),secret=password.getText().toString();
        AuthViewPolicy.Invalid invalid=AuthViewPolicy.validate(address,secret);
        if(invalid==AuthViewPolicy.Invalid.EMAIL){email.setError(getString(R.string.invalid_email));email.requestFocus();return;}
        if(invalid==AuthViewPolicy.Invalid.PASSWORD){password.setError(getString(R.string.invalid_password));password.requestFocus();return;}
        controller.signIn(address,secret,mode==AuthViewPolicy.Mode.REGISTER);
    }
    private void toggleMode(){
        if(policy==null||!policy.changeMode)return;
        clearPassword();
        mode=mode==AuthViewPolicy.Mode.REGISTER?AuthViewPolicy.Mode.LOGIN:AuthViewPolicy.Mode.REGISTER;
        saveMode();renderState(currentState);
    }
    private void togglePassword(){
        passwordVisible=!passwordVisible;
        int position=password.getSelectionStart();
        password.setTransformationMethod(passwordVisible?null:PasswordTransformationMethod.getInstance());
        password.setSelection(Math.max(0,Math.min(position,password.length())));
        int label=passwordVisible?R.string.hide_password:R.string.show_password;
        reveal.setText(passwordVisible?R.string.hide_password_short:R.string.show_password_short);
        reveal.setContentDescription(getString(label));
    }
    private void clearPassword(){
        if(password!=null&&password.length()>0)password.setText("");
        if(passwordVisible){passwordVisible=false;password.setTransformationMethod(PasswordTransformationMethod.getInstance());
            reveal.setText(R.string.show_password_short);reveal.setContentDescription(getString(R.string.show_password));}
    }
    private void confirmReset(){
        if(policy==null||!policy.reset)return;
        new android.app.AlertDialog.Builder(this).setTitle(R.string.reset_local_session)
            .setMessage(R.string.reset_local_session_warning)
            .setNegativeButton(android.R.string.cancel,null)
            .setPositiveButton(R.string.reset_local_session,(dialog,which)->{
                if(policy==null||!policy.reset)return;
                resetAwaiting=true;modeIntentGeneration=services.navigation().registerModeGeneration();
                clearPassword();controller.resetLocal();
            }).show();
    }
    private void saveMode(){if(ownsRoute(services.navigation().current()))services.navigation().registerMode(mode==AuthViewPolicy.Mode.REGISTER);}
    /** A hidden completion may change form mode only if its original choice still owns it. */
    private void completeLoginMode(){
        NavigationState navigation=services.navigation();
        if(modeIntentGeneration<0)return;
        if(!ownsRoute(navigation.current())){deferredLoginGeneration=modeIntentGeneration;return;}
        if(navigation.registerModeGeneration()==modeIntentGeneration)navigation.registerMode(false);
        mode=navigation.registerMode()?AuthViewPolicy.Mode.REGISTER:AuthViewPolicy.Mode.LOGIN;
        modeIntentGeneration=-1;deferredLoginGeneration=-1;
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        if(!ownsRoute(services.navigation().current()))return;
        if(deferredLoginGeneration>=0){
            if(services.navigation().registerModeGeneration()==deferredLoginGeneration)
                services.navigation().registerMode(false);
            deferredLoginGeneration=-1;modeIntentGeneration=-1;
        }
        AuthViewPolicy.Mode restored=services.navigation().registerMode()?AuthViewPolicy.Mode.REGISTER:AuthViewPolicy.Mode.LOGIN;
        if(mode!=restored){mode=restored;clearPassword();if(currentState!=null)renderState(currentState);}
    }
    @Override protected void captureNavigationAnchor(){saveMode();}
    @Override protected void onSaveInstanceState(Bundle state){
        clearPassword();saveMode();state.putBoolean("register",mode==AuthViewPolicy.Mode.REGISTER);
        state.putBoolean("reset_awaiting",resetAwaiting);
        state.putBoolean("signout_awaiting",signOutAwaiting);
        state.putLong("mode_intent_generation",modeIntentGeneration);
        state.putLong("deferred_login_generation",deferredLoginGeneration);
        super.onSaveInstanceState(state);
    }
    @Override protected void onStop(){clearPassword();super.onStop();}
    @Override protected void onDestroy(){
        active=false;clearPassword();
        try{if(authObserver!=null)authObserver.close();}catch(Exception ignored){}
        if(controller!=null)controller.close();super.onDestroy();
    }
}
