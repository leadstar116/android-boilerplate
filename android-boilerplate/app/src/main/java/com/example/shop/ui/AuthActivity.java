package com.example.shop.ui;

import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;

public final class AuthActivity extends AppActivity {
    private LinearLayout content;
    private boolean register,busy;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();titleBar("Account");content=scrollContent();register=state!=null&&state.getBoolean("register");
        fill(content,text("Checking account…",16,MUTED,false));
        tasks.run(app.auth::current,session->{
            if(session==null){form();return;}
            account(session.optJSONObject("user"),"Checking session…");
            tasks.run(app.auth::verify,verified->{if(verified==null)form();else account(verified.optJSONObject("user"),"Signed in");},
                error->account(session.optJSONObject("user"),"Offline · session not verified"));
        },e->form());
    }
    private void form(){
        busy=false;content.removeAllViews();
        fill(content,text(register?"Create your account":"Welcome back",24,INK,true));space(content,16);
        EditText email=new EditText(this);email.setSingleLine(true);email.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);email.setHint("Email address");tint(email);fill(content,email);
        space(content,10);
        EditText password=new EditText(this);password.setSingleLine(true);password.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);password.setHint("Password (8+ characters)");tint(password);fill(content,password);
        space(content,16);TextView message=text("",14,MUTED,false);fill(content,message);
        Button submit=button(register?"Register":"Log in",true,()->{});
        Button toggle=button(register?"Already registered? Log in":"Create account",false,()->{if(!busy){register=!register;form();}});
        submit.setOnClickListener(v->{
            if(busy)return;
            String address=email.getText().toString().trim(),secret=password.getText().toString();
            if(!android.util.Patterns.EMAIL_ADDRESS.matcher(address).matches()){email.setError("Enter a valid email");return;}
            if(secret.length()<8||secret.length()>128){password.setError("Use 8–128 characters");return;}
            busy=true;submit.setEnabled(false);toggle.setEnabled(false);message.setText("Please wait…");
            tasks.run(()->app.auth.signIn(address,secret,register),session->{busy=false;password.setText("");account(session.optJSONObject("user"),"Signed in");},
                error->{busy=false;submit.setEnabled(true);toggle.setEnabled(true);message.setText(error instanceof com.example.shop.network.ApiClient.ApiException?error.getMessage():"Could not connect. Try again.");});
        });
        fill(content,submit);space(content,8);fill(content,toggle);
    }
    private void account(JSONObject user,String note){
        content.removeAllViews();fill(content,text("Your account",24,INK,true));space(content,12);
        fill(content,text(user==null?"":user.optString("email"),16,INK,false));space(content,8);fill(content,text(note,14,MUTED,false));space(content,20);
        Button signout=button("Log out",true,()->{});fill(content,signout);
        signout.setOnClickListener(v->{signout.setEnabled(false);tasks.run(()->{app.auth.signOut();return true;},ok->{register=false;form();},error->{register=false;form();Toast.makeText(this,"Logged out locally; server could not be reached.",Toast.LENGTH_LONG).show();});});
    }
    @Override protected void onSaveInstanceState(Bundle state){state.putBoolean("register",register);super.onSaveInstanceState(state);}
}
