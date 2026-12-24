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
            public Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done){done.done(attempts[0]>=2?AuthRepository.Local.missing(true,false):AuthRepository.Local.unverified(account()),null);return ()->{};}
            public Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done){done.done(AuthRepository.Verification.valid(account()),null);return ()->{};}
            public Cancellable signIn(String e,String p,boolean r,ScreenLoader.Callback<AuthUser> done){return ()->{};}
            public Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done){
                if(attempts[0]++==0)done.done(null,new AuthRepository.LocalStorageFailure(new IllegalStateException()));
                else done.done(AuthRepository.Logout.PENDING,null);
                return ()->{};
            }
            public Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done){done.done(AuthRepository.Logout.SIGNED_OUT,null);return ()->{};}
            public Cancellable resetLocal(ScreenLoader.Callback<Boolean> done){done.done(true,null);return ()->{};}
        },states::add);
        controller.start();controller.signOut();
        assertEquals(AuthState.Kind.LOCAL_STORAGE_ERROR,states.get(states.size()-1).kind);
        assertTrue(controller.canRetry());controller.retry();AuthState last=states.get(states.size()-1);
        assertEquals(AuthState.Kind.REVOCATION_PENDING,last.kind);assertNull(last.user);assertTrue(last.revocationPending);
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
    @Test public void durableLedgerEventReconcilesSuppressedSignoutCallbackAndAck(){
        List<AuthState> states=new ArrayList<>();final int[] stage={0};
        @SuppressWarnings("unchecked") ScreenLoader.Callback<AuthRepository.Logout>[] delayed=new ScreenLoader.Callback[1];
        AuthController controller=new AuthController(new AuthController.Port(){
            public Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done){
                done.done(stage[0]==0?AuthRepository.Local.unverified(account()):AuthRepository.Local.missing(stage[0]==1,false),null);return ()->{};
            }
            public Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done){done.done(AuthRepository.Verification.valid(account()),null);return ()->{};}
            public Cancellable signIn(String e,String p,boolean r,ScreenLoader.Callback<AuthUser> done){return ()->{};}
            public Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done){delayed[0]=done;return ()->{};}
            public Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
            public Cancellable resetLocal(ScreenLoader.Callback<Boolean> done){return ()->{};}
        },states::add);
        controller.start();assertEquals(AuthState.Kind.VALID,states.get(states.size()-1).kind);
        controller.signOut();stage[0]=1;controller.onLedgerChanged();
        assertEquals(AuthState.Kind.REVOCATION_PENDING,states.get(states.size()-1).kind);
        assertNull(states.get(states.size()-1).user);
        delayed[0].done(null,new IllegalStateException("late callback"));
        assertEquals(AuthState.Kind.REVOCATION_PENDING,states.get(states.size()-1).kind);
        stage[0]=2;controller.onLedgerChanged();
        assertEquals(AuthState.Kind.SIGNED_OUT,states.get(states.size()-1).kind);
    }
    @Test public void resetShowsProgressPreventsDuplicateAndOnlySuccessReturnsSignedOut(){
        class Port implements AuthController.Port {
            int reads,resets;ScreenLoader.Callback<Boolean> reset;
            public Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done){
                reads++;if(reads==1)done.done(null,new AuthRepository.LocalStorageFailure(new IllegalStateException()));
                else done.done(AuthRepository.Local.missing(false,false),null);return ()->{};
            }
            public Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done){return ()->{};}
            public Cancellable signIn(String e,String p,boolean r,ScreenLoader.Callback<AuthUser> done){return ()->{};}
            public Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
            public Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
            public Cancellable resetLocal(ScreenLoader.Callback<Boolean> done){resets++;reset=done;return ()->{};}
        }
        Port port=new Port();List<AuthState> states=new ArrayList<>();
        AuthController controller=new AuthController(port,states::add);
        controller.start();assertEquals(AuthState.Kind.LOCAL_STORAGE_ERROR,states.get(states.size()-1).kind);
        controller.resetLocal();controller.resetLocal();assertEquals(1,port.resets);
        assertEquals(AuthState.Kind.RESETTING,states.get(states.size()-1).kind);
        assertFalse(controller.canResetLocal());
        port.reset.done(false,null);assertEquals(AuthState.Kind.LOCAL_STORAGE_ERROR,states.get(states.size()-1).kind);
        assertEquals(1,port.reads);
        controller.resetLocal();assertEquals(2,port.resets);
        port.reset.done(true,null);assertEquals(AuthState.Kind.SIGNED_OUT,states.get(states.size()-1).kind);
        assertEquals(2,port.reads);
    }
    @Test public void capacityBlocksNewLoginUntilPendingLedgerActuallyClears(){
        class Port implements AuthController.Port {
            int signIns,retries,reads;boolean pending=true;
            public Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done){
                reads++;done.done(AuthRepository.Local.missing(pending,pending),null);return ()->{};
            }
            public Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done){return ()->{};}
            public Cancellable signIn(String e,String p,boolean r,ScreenLoader.Callback<AuthUser> done){
                signIns++;done.done(null,new AuthRepository.CapacityFailure());return ()->{};
            }
            public Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
            public Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done){
                retries++;done.done(pending?AuthRepository.Logout.REVOCATION_FAILED:AuthRepository.Logout.SIGNED_OUT,null);return ()->{};
            }
            public Cancellable resetLocal(ScreenLoader.Callback<Boolean> done){return ()->{};}
        }
        Port port=new Port();List<AuthState> states=new ArrayList<>();
        AuthController controller=new AuthController(port,states::add);
        controller.start();controller.signIn("a@example.com","12345678",false);
        assertEquals(AuthState.Kind.CAPACITY_ERROR,states.get(states.size()-1).kind);
        controller.signIn("a@example.com","12345678",true);assertEquals(1,port.signIns);
        controller.retryPending();assertEquals(1,port.retries);
        assertEquals(AuthState.Kind.CAPACITY_ERROR,states.get(states.size()-1).kind);
        controller.onLedgerChanged();assertEquals(AuthState.Kind.CAPACITY_ERROR,states.get(states.size()-1).kind);
        port.pending=false;controller.onLedgerChanged();
        assertEquals(AuthState.Kind.SIGNED_OUT,states.get(states.size()-1).kind);
        controller.signIn("a@example.com","12345678",false);assertEquals(2,port.signIns);
    }
    @Test public void pendingRetryCannotReplaceSavedSessionVerification(){
        List<AuthState> states=new ArrayList<>();
        @SuppressWarnings("unchecked") ScreenLoader.Callback<AuthRepository.Verification>[] verification=new ScreenLoader.Callback[1];
        final int[] retries={0};
        AuthController controller=new AuthController(new AuthController.Port(){
            public Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done){done.done(AuthRepository.Local.unverified(account(),true),null);return ()->{};}
            public Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done){verification[0]=done;return ()->{};}
            public Cancellable signIn(String e,String p,boolean r,ScreenLoader.Callback<AuthUser> done){return ()->{};}
            public Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
            public Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done){retries[0]++;return ()->{};}
            public Cancellable resetLocal(ScreenLoader.Callback<Boolean> done){return ()->{};}
        },states::add);
        controller.start();controller.retryPending();assertEquals(0,retries[0]);
        verification[0].done(AuthRepository.Verification.valid(account()),null);
        assertEquals(AuthState.Kind.VALID,states.get(states.size()-1).kind);
        controller.retryPending();assertEquals(1,retries[0]);
    }
    @Test public void retryingPreviousSignoutNeverSignsOutNewerVerifiedAccount(){
        List<AuthState> states=new ArrayList<>();final int[] attempts={0};
        AuthController controller=new AuthController(new AuthController.Port(){
            public Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done){done.done(AuthRepository.Local.unverified(account(),true),null);return ()->{};}
            public Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done){done.done(AuthRepository.Verification.valid(account()),null);return ()->{};}
            public Cancellable signIn(String e,String p,boolean r,ScreenLoader.Callback<AuthUser> done){return ()->{};}
            public Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
            public Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done){
                if(attempts[0]++==0)done.done(AuthRepository.Logout.ACTIVE_ACCOUNT,null);
                else done.done(null,new NetworkFailure(NetworkFailure.Kind.OFFLINE,"offline"));
                return ()->{};
            }
            public Cancellable resetLocal(ScreenLoader.Callback<Boolean> done){return ()->{};}
        },states::add);
        controller.start();
        for(int i=0;i<2;i++){
            controller.retryPending();
            AuthState latest=states.get(states.size()-1);
            assertEquals(AuthState.Kind.VALID,latest.kind);
            assertNotNull(latest.user);assertTrue(latest.revocationPending);
        }
        assertEquals(2,attempts[0]);
    }
}
