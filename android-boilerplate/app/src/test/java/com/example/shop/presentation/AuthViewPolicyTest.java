package com.example.shop.presentation;

import com.example.shop.data.AuthUser;
import org.junit.Test;
import static org.junit.Assert.*;

public final class AuthViewPolicyTest {
    private static final AuthUser USER=new AuthUser(7,"demo@example.com");
    private static AuthViewPolicy policy(AuthState.Kind kind,boolean user,boolean pending,int status,
                                         boolean retry,boolean reset,AuthViewPolicy.Mode mode){
        return AuthViewPolicy.derive(new AuthState(kind,user?USER:null,pending,status),mode,retry,reset);
    }
    @Test public void onlyServerValidStateIsVerifiedAcrossEntireMatrix(){
        for(AuthState.Kind kind:AuthState.Kind.values())for(boolean user:new boolean[]{false,true})
            for(boolean pending:new boolean[]{false,true})for(AuthViewPolicy.Mode mode:AuthViewPolicy.Mode.values()){
                AuthViewPolicy result=policy(kind,user,pending,0,true,true,mode);
                assertEquals(kind==AuthState.Kind.VALID&&user,result.verified);
                if(kind==AuthState.Kind.VALID&&user)assertEquals(AuthViewPolicy.Status.VERIFIED,result.status);
                if(kind!=AuthState.Kind.VALID)assertNotEquals(AuthViewPolicy.Status.VERIFIED,result.status);
                if(kind==AuthState.Kind.VALID&&!user)assertNotEquals(AuthViewPolicy.Status.VERIFIED,result.status);
                if(kind==AuthState.Kind.CHECKING){assertFalse(result.identity);assertFalse(result.form);}
                if(kind==AuthState.Kind.UNVERIFIED){assertFalse(result.retryPending);assertFalse(result.submit);}
                if((kind==AuthState.Kind.EXPIRED||kind==AuthState.Kind.SIGNED_OUT))assertTrue(result.form);
                if(kind==AuthState.Kind.SIGNING_IN||kind==AuthState.Kind.SIGNING_OUT||
                    kind==AuthState.Kind.REVOKING||kind==AuthState.Kind.RESETTING){
                    assertFalse(result.submit);assertFalse(result.changeMode);assertFalse(result.retry);
                    assertFalse(result.retryPending);assertFalse(result.reset);
                }
                if(kind==AuthState.Kind.CAPACITY_ERROR)assertFalse(result.submit);
                if(pending&&kind==AuthState.Kind.VALID)assertTrue(result.retryPending);
            }
    }
    @Test public void safeHttpAndRecoveryPresentationIsModeSensitive(){
        assertEquals(AuthViewPolicy.Status.INVALID,policy(AuthState.Kind.ERROR,false,false,401,false,false,AuthViewPolicy.Mode.LOGIN).status);
        assertEquals(AuthViewPolicy.Status.INVALID,policy(AuthState.Kind.ERROR,false,false,400,false,false,AuthViewPolicy.Mode.REGISTER).status);
        assertEquals(AuthViewPolicy.Status.DUPLICATE,policy(AuthState.Kind.ERROR,false,false,409,false,false,AuthViewPolicy.Mode.REGISTER).status);
        assertEquals(AuthViewPolicy.Status.REQUEST_ERROR,policy(AuthState.Kind.ERROR,false,false,409,false,false,AuthViewPolicy.Mode.LOGIN).status);
        for(AuthViewPolicy.Mode mode:AuthViewPolicy.Mode.values()){
            assertEquals(AuthViewPolicy.Status.LIMITED,policy(AuthState.Kind.ERROR,false,false,429,false,false,mode).status);
            assertEquals(AuthViewPolicy.Status.OFFLINE_FORM,policy(AuthState.Kind.OFFLINE,false,false,0,false,false,mode).status);
            AuthViewPolicy capacity=policy(AuthState.Kind.CAPACITY_ERROR,false,true,0,true,false,mode);
            assertFalse(capacity.submit);assertTrue(capacity.retryPending);assertTrue(capacity.changeMode);
        }
        AuthViewPolicy local=policy(AuthState.Kind.LOCAL_STORAGE_ERROR,true,true,0,true,true,AuthViewPolicy.Mode.REGISTER);
        assertTrue(local.identity);assertTrue(local.signOut);assertTrue(local.reset);assertTrue(local.retryPending);
        assertFalse(local.verified);
        AuthViewPolicy expired=policy(AuthState.Kind.EXPIRED,false,true,0,true,false,AuthViewPolicy.Mode.LOGIN);
        assertTrue(expired.form);assertTrue(expired.retryPending);assertFalse(expired.retry);
        assertEquals(AuthViewPolicy.Status.REVOCATION_PENDING_USER,
            policy(AuthState.Kind.REVOCATION_PENDING,true,true,0,false,false,AuthViewPolicy.Mode.LOGIN).status);
        assertEquals(AuthViewPolicy.Status.REVOCATION_FAILED_USER,
            policy(AuthState.Kind.REVOCATION_FAILED,true,true,0,false,false,AuthViewPolicy.Mode.LOGIN).status);
    }
    @Test public void emailAndPasswordValidationMatchesExistingApiBounds(){
        assertEquals(AuthViewPolicy.Invalid.NONE,AuthViewPolicy.validate("demo@example.com","12345678"));
        assertEquals(AuthViewPolicy.Invalid.EMAIL,AuthViewPolicy.validate("bad address","12345678"));
        assertEquals(AuthViewPolicy.Invalid.EMAIL,AuthViewPolicy.validate("a@b","12345678"));
        assertEquals(AuthViewPolicy.Invalid.EMAIL,AuthViewPolicy.validate("a".repeat(250)+"@b.co","12345678"));
        assertEquals(AuthViewPolicy.Invalid.PASSWORD,AuthViewPolicy.validate("demo@example.com","short"));
        assertEquals(AuthViewPolicy.Invalid.NONE,AuthViewPolicy.validate("demo@example.com","x".repeat(128)));
        assertEquals(AuthViewPolicy.Invalid.PASSWORD,AuthViewPolicy.validate("demo@example.com","x".repeat(129)));
    }
}
