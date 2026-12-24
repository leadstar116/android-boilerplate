package com.example.shop.ui;

import android.app.Instrumentation;
import android.content.Intent;
import android.text.method.PasswordTransformationMethod;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import com.example.shop.R;
import com.example.shop.data.AuthUser;
import com.example.shop.presentation.AuthController;
import com.example.shop.presentation.AuthState;
import java.lang.reflect.Field;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Prepared native Account checks; run on an isolated API24 and current test profile. */
@RunWith(AndroidJUnit4.class)
public final class AuthDeviceTest {
    private AuthActivity launch(){
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
        NavigationState nav=((com.example.shop.ShopApplication)instrument.getTargetContext().getApplicationContext()).services().navigation();
        nav.resetForTests();nav.select(NavigationState.Tab.ACCOUNT);
        AuthActivity activity=(AuthActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),AuthActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        instrument.waitForIdleSync();
        // These checks inject presentation states; stop the startup request/observer to avoid socket timing.
        instrument.runOnMainSync(()->{
            try{
                Field controller=AuthActivity.class.getDeclaredField("controller");controller.setAccessible(true);
                ((AuthController)controller.get(activity)).close();
                Field observer=AuthActivity.class.getDeclaredField("authObserver");observer.setAccessible(true);
                ((AutoCloseable)observer.get(activity)).close();
            }catch(Exception error){throw new AssertionError(error);}
        });
        return activity;
    }
    @Test public void formModeFieldsRevealAndCapacityAreNativeAndConsistent(){
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();AuthActivity activity=launch();
        try{
            instrument.runOnMainSync(()->activity.renderState(new AuthState(AuthState.Kind.SIGNED_OUT,null,false,0)));
            assertTrue((activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
            ScrollView scroll=find(activity.getWindow().getDecorView(),ScrollView.class);
            assertNotNull(scroll);assertTrue(scroll.getHeight()>=activity.dp(48));
            Button toggle=button(activity,activity.getString(R.string.create_account));
            assertNotNull(toggle);assertNotNull(button(activity,activity.getString(R.string.log_in)));
            assertNotNull(label(activity,activity.getString(R.string.email_address)));
            assertNotNull(label(activity,activity.getString(R.string.password_label)));
            EditText[] fields=fields(activity);assertEquals(2,fields.length);
            assertTrue(fields[1].getTransformationMethod() instanceof PasswordTransformationMethod);
            assertEquals(EditorInfo.IME_ACTION_NEXT,fields[0].getImeOptions()&EditorInfo.IME_MASK_ACTION);
            assertEquals(EditorInfo.IME_ACTION_DONE,fields[1].getImeOptions()&EditorInfo.IME_MASK_ACTION);
            instrument.runOnMainSync(()->button(activity,activity.getString(R.string.log_in)).performClick());
            assertNotNull(fields[0].getError());assertTrue(fields[0].hasFocus());
            instrument.runOnMainSync(()->{fields[0].setText("synthetic@example.com");fields[1].setText("short");
                button(activity,activity.getString(R.string.log_in)).performClick();});
            assertNotNull(fields[1].getError());assertTrue(fields[1].hasFocus());
            instrument.runOnMainSync(()->{
                fields[0].setText("synthetic@example.com");fields[1].setText("test-secret-123");
                fields[1].setSelection(4);
                button(activity,activity.getString(R.string.show_password_short)).performClick();
            });
            assertNull(fields[1].getTransformationMethod());assertEquals(4,fields[1].getSelectionStart());
            Button hide=button(activity,activity.getString(R.string.hide_password_short));
            assertNotNull(hide);assertTrue(hide.getHeight()>=activity.dp(48));
            assertEquals(activity.getString(R.string.hide_password),hide.getContentDescription());
            instrument.runOnMainSync(toggle::performClick);
            assertNotNull(button(activity,activity.getString(R.string.register)));
            assertNotNull(label(activity,activity.getString(R.string.create_account_title)));
            assertEquals("synthetic@example.com",fields[0].getText().toString());
            assertEquals(0,fields[1].length());
            instrument.runOnMainSync(()->activity.renderState(new AuthState(AuthState.Kind.CAPACITY_ERROR,null,true,0)));
            assertFalse(button(activity,activity.getString(R.string.register)).isEnabled());
            assertNotNull(button(activity,activity.getString(R.string.retry_pending_signout)));
            instrument.runOnMainSync(()->button(activity,activity.getString(R.string.already_registered)).performClick());
            assertFalse(button(activity,activity.getString(R.string.log_in)).isEnabled());
        }finally{instrument.runOnMainSync(activity::finishAffinity);}
    }
    @Test public void recreationKeepsRegisterModeButClearsPassword() throws Exception {
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();AuthActivity activity=launch();
        try{
            instrument.runOnMainSync(()->{
                activity.renderState(new AuthState(AuthState.Kind.SIGNED_OUT,null,false,0));
                button(activity,activity.getString(R.string.create_account)).performClick();
                fields(activity)[0].setText("synthetic@example.com");
                fields(activity)[1].setText("synthetic-secret");
                activity.recreate();
            });
            AuthActivity resumed=null;long deadline=android.os.SystemClock.uptimeMillis()+10000;
            while(android.os.SystemClock.uptimeMillis()<deadline){
                final AuthActivity[] candidate={null};
                instrument.runOnMainSync(()->{
                    for(android.app.Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                        if(a instanceof AuthActivity&&a!=activity)candidate[0]=(AuthActivity)a;
                });
                if(candidate[0]!=null){resumed=candidate[0];break;}
                Thread.sleep(50);
            }
            assertNotNull(resumed);instrument.waitForIdleSync();
            assertEquals(0,fields(resumed)[1].length());
            assertTrue(fields(resumed)[1].getTransformationMethod() instanceof PasswordTransformationMethod);
            assertNotNull(button(resumed,resumed.getString(R.string.register)));
        }finally{instrument.runOnMainSync(()->{
            for(android.app.Activity a:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
                if(a instanceof AuthActivity){a.finishAffinity();return;}
            activity.finishAffinity();
        });}
    }
    @Test public void confirmedResetFromRegisterRendersLoginAndNeverShowsStaleSuccess() throws Exception {
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();AuthActivity activity=launch();
        try{
            instrument.runOnMainSync(()->{
                activity.renderState(new AuthState(AuthState.Kind.SIGNED_OUT,null,false,0));
                button(activity,activity.getString(R.string.create_account)).performClick();
            });
            assertNotNull(button(activity,activity.getString(R.string.register)));
            Field awaiting=AuthActivity.class.getDeclaredField("resetAwaiting");awaiting.setAccessible(true);
            Field owner=AuthActivity.class.getDeclaredField("modeIntentGeneration");owner.setAccessible(true);
            instrument.runOnMainSync(()->{
                try{awaiting.setBoolean(activity,true);owner.setLong(activity,
                    ((com.example.shop.ShopApplication)activity.getApplication()).services().navigation().registerModeGeneration());}
                catch(IllegalAccessException error){throw new AssertionError(error);}
                activity.renderState(new AuthState(AuthState.Kind.RESETTING,null,false,0));
            });
            assertNull(button(activity,activity.getString(R.string.register)));
            instrument.runOnMainSync(()->activity.renderState(new AuthState(AuthState.Kind.SIGNED_OUT,null,false,0)));
            assertNotNull(button(activity,activity.getString(R.string.log_in)));
            assertNotNull(label(activity,activity.getString(R.string.welcome_back)));
            assertNull(label(activity,activity.getString(R.string.create_account_title)));
            assertFalse(((com.example.shop.ShopApplication)activity.getApplication()).services().navigation().registerMode());
            instrument.runOnMainSync(()->button(activity,activity.getString(R.string.create_account)).performClick());
            assertNotNull(button(activity,activity.getString(R.string.register)));
            instrument.runOnMainSync(()->{
                try{awaiting.setBoolean(activity,true);owner.setLong(activity,
                    ((com.example.shop.ShopApplication)activity.getApplication()).services().navigation().registerModeGeneration());}
                catch(IllegalAccessException error){throw new AssertionError(error);}
                activity.renderState(new AuthState(AuthState.Kind.LOCAL_STORAGE_ERROR,null,false,0));
            });
            assertNotNull(button(activity,activity.getString(R.string.register)));
            assertTrue(((com.example.shop.ShopApplication)activity.getApplication()).services().navigation().registerMode());
            instrument.runOnMainSync(()->activity.renderState(new AuthState(AuthState.Kind.OFFLINE,new AuthUser(5,"synthetic@example.com"),true,0)));
            assertNull(label(activity,activity.getString(R.string.signed_in)));
            assertNotNull(label(activity,activity.getString(R.string.offline_session)));
            assertNotNull(label(activity,activity.getString(R.string.previous_signout_pending)));
        }finally{instrument.runOnMainSync(activity::finishAffinity);}
    }
    @Test public void hiddenResetAndSignoutCompletionRespectNewerAccountMode() throws Exception {
        for(boolean reset:new boolean[]{true,false})for(boolean newerChoice:new boolean[]{false,true}){
            Instrumentation instrument=InstrumentationRegistry.getInstrumentation();AuthActivity activity=launch();
            try{
                NavigationState nav=((com.example.shop.ShopApplication)activity.getApplication()).services().navigation();
                Field awaiting=AuthActivity.class.getDeclaredField(reset?"resetAwaiting":"signOutAwaiting");
                Field owner=AuthActivity.class.getDeclaredField("modeIntentGeneration");
                awaiting.setAccessible(true);owner.setAccessible(true);
                instrument.runOnMainSync(()->{
                    activity.renderState(new AuthState(AuthState.Kind.SIGNED_OUT,null,false,0));
                    button(activity,activity.getString(R.string.create_account)).performClick();
                    try{awaiting.setBoolean(activity,true);owner.setLong(activity,nav.registerModeGeneration());}
                    catch(IllegalAccessException error){throw new AssertionError(error);}
                    activity.renderState(new AuthState(reset?AuthState.Kind.RESETTING:AuthState.Kind.SIGNING_OUT,
                        null,false,0));
                    if(reset)nav.remote("about");else nav.select(NavigationState.Tab.SHOP);
                    activity.renderState(new AuthState(AuthState.Kind.SIGNED_OUT,null,false,0));
                    if(newerChoice){nav.registerMode(false);nav.registerMode(true);}
                });
                assertTrue(nav.registerMode()); // Hidden Activity must not write the newer route's anchor.
                instrument.runOnMainSync(()->{
                    if(reset)nav.back();else nav.select(NavigationState.Tab.ACCOUNT);
                    activity.onNewIntent(new Intent(activity,AuthActivity.class));
                });
                assertEquals(newerChoice,nav.registerMode());
                assertNotNull(button(activity,activity.getString(newerChoice?R.string.register:R.string.log_in)));
            }finally{instrument.runOnMainSync(activity::finishAffinity);}
        }
    }
    private static EditText[] fields(AuthActivity activity){
        java.util.ArrayList<EditText> found=new java.util.ArrayList<>();collect(activity.getWindow().getDecorView(),found);
        return found.toArray(new EditText[0]);
    }
    private static void collect(View view,java.util.List<EditText> found){
        if(view instanceof EditText)found.add((EditText)view);
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)collect(group.getChildAt(i),found);}
    }
    private static Button button(AuthActivity activity,String text){
        return findText(activity.getWindow().getDecorView(),text,Button.class);
    }
    private static TextView label(AuthActivity activity,String text){
        return findText(activity.getWindow().getDecorView(),text,TextView.class);
    }
    private static <T extends TextView> T findText(View view,String text,Class<T> type){
        if(type.isInstance(view)&&view.isShown()&&text.contentEquals(((TextView)view).getText()))return type.cast(view);
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){
            T found=findText(group.getChildAt(i),text,type);if(found!=null)return found;
        }}return null;
    }
    private static <T extends View> T find(View view,Class<T> type){
        if(type.isInstance(view))return type.cast(view);
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){
            T found=find(group.getChildAt(i),type);if(found!=null)return found;
        }}return null;
    }
}
