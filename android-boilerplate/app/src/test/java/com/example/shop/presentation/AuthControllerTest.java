package com.example.shop.presentation;

import com.example.shop.data.AuthRepository;
import com.example.shop.data.AuthUser;
import org.junit.Test;
import com.example.shop.network.NetworkFailure;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class AuthControllerTest {
    private static AuthUser account(){return new AuthUser(1,"a@example.com");}
    @Test public void failedVerificationIsUnverifiedAndCanRetry() throws Exception {
        List<AuthState> states=new ArrayList<>();
        @SuppressWarnings("unchecked") ScreenLoader.Callback<AuthRepository.Verification>[] verify=new ScreenLoader.Callback[2];
        final int[] calls={0};
        AuthController controller=new AuthController(new AuthController.Port(){
            public Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done){done.done(AuthRepository.Local.unverified(account()),null);return ()->{};}
            public Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done){verify[calls[0]++]=done;return ()->{};}
            public Cancellable signIn(String e,String p,boolean r,ScreenLoader.Callback<AuthUser> done){return ()->{};}
            public Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
            public Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
            public Cancellable resetLocal(ScreenLoader.Callback<Boolean> done){return ()->{};}
        },states::add);
        controller.start();assertEquals(AuthState.Kind.UNVERIFIED,states.get(states.size()-1).kind);
        verify[0].done(null,new NetworkFailure(NetworkFailure.Kind.OFFLINE,"Connection unavailable"));
        AuthState offline=states.get(states.size()-1);
        assertEquals(AuthState.Kind.OFFLINE,offline.kind);assertNotNull(offline.user);assertTrue(controller.canRetry());
        for(AuthState state:states)assertNotEquals(AuthState.Kind.VALID,state.kind);
        controller.retry();verify[1].done(AuthRepository.Verification.valid(offline.user),null);
        assertEquals(AuthState.Kind.VALID,states.get(states.size()-1).kind);
    }
    @Test public void expiredSessionNeverLooksValid(){
        List<AuthState> states=new ArrayList<>();
        AuthController controller=new AuthController(new AuthController.Port(){
            public Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done){done.done(AuthRepository.Local.unverified(account()),null);return ()->{};}
            public Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done){done.done(AuthRepository.Verification.expired(),null);return ()->{};}
            public Cancellable signIn(String e,String p,boolean r,ScreenLoader.Callback<AuthUser> done){return ()->{};}
            public Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
            public Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
            public Cancellable resetLocal(ScreenLoader.Callback<Boolean> done){return ()->{};}
        },states::add);
        controller.start();AuthState last=states.get(states.size()-1);
        assertEquals(AuthState.Kind.EXPIRED,last.kind);assertNull(last.user);
    }
    @Test public void serverErrorRemainsUnverifiedAndRetryable(){
        List<AuthState> states=new ArrayList<>();
        AuthController controller=new AuthController(new AuthController.Port(){
            public Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done){done.done(AuthRepository.Local.unverified(account()),null);return ()->{};}
            public Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done){done.done(null,new IllegalStateException("server"));return ()->{};}
            public Cancellable signIn(String e,String p,boolean r,ScreenLoader.Callback<AuthUser> done){return ()->{};}
            public Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
            public Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
            public Cancellable resetLocal(ScreenLoader.Callback<Boolean> done){return ()->{};}
        },states::add);
        controller.start();
        assertEquals(AuthState.Kind.ERROR,states.get(states.size()-1).kind);
        assertTrue(controller.canRetry());
        for(AuthState state:states)assertNotEquals(AuthState.Kind.VALID,state.kind);
    }
    @Test public void localStorageAndRemoteRevocationHaveDifferentStates(){
        List<AuthState> states=new ArrayList<>();final int[] attempts={0};
        AuthController controller=new AuthController(new AuthController.Port(){
            public Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done){done.done(AuthRepository.Local.unverified(account()),null);return ()->{};}
            public Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done){done.done(AuthRepository.Verification.valid(account()),null);return ()->{};}
            public Cancellable signIn(String e,String p,boolean r,ScreenLoader.Callback<AuthUser> done){return ()->{};}
            public Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done){
                if(attempts[0]++==0)done.done(null,new AuthRepository.LocalStorageFailure(new IllegalStateException()));
                else done.done(AuthRepository.Logout.REVOCATION_FAILED,null);
                return ()->{};
            }
            public Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done){done.done(AuthRepository.Logout.SIGNED_OUT,null);return ()->{};}
            public Cancellable resetLocal(ScreenLoader.Callback<Boolean> done){done.done(true,null);return ()->{};}
        },states::add);
        controller.start();controller.signOut();
        assertEquals(AuthState.Kind.LOCAL_STORAGE_ERROR,states.get(states.size()-1).kind);assertTrue(controller.canRetry());
        controller.retry();AuthState last=states.get(states.size()-1);
        assertEquals(AuthState.Kind.REVOCATION_FAILED,last.kind);assertNull(last.user);
        assertTrue(controller.canRetry());controller.retry();
        assertEquals(AuthState.Kind.SIGNED_OUT,states.get(states.size()-1).kind);
    }
    @Test public void verifiedAccountCanExposeOldPendingSignoutWithoutToken(){
        List<AuthState> states=new ArrayList<>();
        AuthController controller=new AuthController(new AuthController.Port(){
            public Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done){done.done(AuthRepository.Local.unverified(account(),true),null);return ()->{};}
            public Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done){done.done(AuthRepository.Verification.valid(account()),null);return ()->{};}
            public Cancellable signIn(String e,String p,boolean r,ScreenLoader.Callback<AuthUser> done){return ()->{};}
            public Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
            public Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done){done.done(AuthRepository.Logout.ACTIVE_ACCOUNT,null);return ()->{};}
            public Cancellable resetLocal(ScreenLoader.Callback<Boolean> done){return ()->{};}
        },states::add);
        controller.start();AuthState latest=states.get(states.size()-1);
        assertEquals(AuthState.Kind.VALID,latest.kind);assertTrue(latest.revocationPending);
        assertEquals("a@example.com",latest.user.email);
        assertEquals(2,latest.user.getClass().getDeclaredFields().length);
    }
}
