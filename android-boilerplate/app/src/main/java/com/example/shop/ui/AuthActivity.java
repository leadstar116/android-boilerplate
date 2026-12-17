package com.example.shop.ui;

import android.os.Bundle;
import android.text.InputType;
import android.widget.*;
import com.example.shop.R;
import com.example.shop.presentation.AuthController;
import com.example.shop.presentation.Cancellable;
import com.example.shop.presentation.ScreenLoader;
import com.example.shop.presentation.ScreenState;
import org.json.JSONObject;

public final class AuthActivity extends AppActivity {
    private LinearLayout content;
    private AuthController controller;
    private boolean register,formVisible,signingOut;
    private EditText email,password;
    private TextView message;
    private Button submit,toggle;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();titleBar(getString(R.string.account));content=scrollContent();register=state!=null&&state.getBoolean("register");
        controller=new AuthController(new AuthController.Port(){
            @Override public Cancellable current(ScreenLoader.Callback<JSONObject> done){
                return tasks.call(services.auth()::current,done);
            }
            @Override public Cancellable verify(ScreenLoader.Callback<JSONObject> done){
                return tasks.call(services.auth()::verify,done);
            }
            @Override public Cancellable signIn(String address,String secret,boolean create,ScreenLoader.Callback<JSONObject> done){
                return tasks.call(()->services.auth().signIn(address,secret,create),done);
            }
            @Override public Cancellable signOut(ScreenLoader.Callback<Boolean> done){
                return tasks.call(()->{services.auth().signOut();return true;},done);
            }
        },this::renderState);
        controller.start();
    }
    private void renderState(ScreenState<JSONObject> state){
        if(state.data!=null){
            if(formVisible&&password!=null)password.setText("");
            formVisible=false;
            String note=state.kind==ScreenState.Kind.LOADING?getString(R.string.checking_session):
                state.kind==ScreenState.Kind.OFFLINE?getString(R.string.offline_session):getString(R.string.signed_in);
            account(state.data.optJSONObject("user"),note);return;
        }
        if(state.kind==ScreenState.Kind.LOADING){
            if(formVisible){submit.setEnabled(false);toggle.setEnabled(false);message.setText(R.string.please_wait);}
            else {content.removeAllViews();fill(content,text(getString(R.string.checking_account),16,MUTED,false));}
            return;
        }
        boolean wasSignout=signingOut;
        if(wasSignout&&(state.kind==ScreenState.Kind.EMPTY||state.kind==ScreenState.Kind.OFFLINE))register=false;
        if(!formVisible)form();
        if(state.kind==ScreenState.Kind.EMPTY)signingOut=false;
        submit.setEnabled(true);toggle.setEnabled(true);
        if(state.kind==ScreenState.Kind.ERROR)message.setText(state.message==null?getString(R.string.connection_retry):state.message);
        else if(state.kind==ScreenState.Kind.OFFLINE){message.setText(wasSignout?R.string.local_logout:R.string.connection_retry);signingOut=false;}
        else message.setText("");
    }
    private void form(){
        formVisible=true;content.removeAllViews();
        fill(content,text(getString(register?R.string.create_account_title:R.string.welcome_back),24,INK,true));space(content,16);
        email=new EditText(this);email.setSingleLine(true);email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        email.setHint(R.string.email_address);tint(email);fill(content,email);space(content,10);
        password=new EditText(this);password.setSingleLine(true);password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        password.setHint(R.string.password_hint);tint(password);fill(content,password);space(content,16);
        message=text("",14,MUTED,false);fill(content,message);
        submit=button(getString(register?R.string.register:R.string.log_in),true,()->signIn());
        toggle=button(getString(register?R.string.already_registered:R.string.create_account),false,()->{register=!register;form();});
        fill(content,submit);space(content,8);fill(content,toggle);
    }
    private void signIn(){
        String address=email.getText().toString().trim(),secret=password.getText().toString();
        if(!android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches()){email.setError(getString(R.string.invalid_email));return;}
        if(secret.length()<8||secret.length()>128){password.setError(getString(R.string.invalid_password));return;}
        controller.signIn(address,secret,register);
    }
    private void account(JSONObject user,String note){
        content.removeAllViews();fill(content,text(getString(R.string.your_account),24,INK,true));space(content,12);
        fill(content,text(user==null?"":user.optString("email"),16,INK,false));space(content,8);
        fill(content,text(note,14,MUTED,false));space(content,20);
        fill(content,button(getString(R.string.log_out),true,()->{signingOut=true;controller.signOut();}));
    }
    @Override protected void onSaveInstanceState(Bundle state){state.putBoolean("register",register);super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){controller.close();super.onDestroy();}
}
