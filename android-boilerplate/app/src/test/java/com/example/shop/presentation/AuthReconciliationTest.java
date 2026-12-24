package com.example.shop.presentation;

import com.example.shop.data.AuthRepository;
import com.example.shop.data.AuthUser;
import com.example.shop.network.ApiClient;
import com.example.shop.network.NetworkFailure;
import java.lang.reflect.Constructor;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

/** Callback order is controlled explicitly; no scheduler timing or real credentials. */
public final class AuthReconciliationTest {
    private static final AuthUser USER=new AuthUser(7,"synthetic@example.test");
    private static final AuthUser OTHER=new AuthUser(8,"other@example.test");
    private static final class Port implements AuthController.Port {
        AuthRepository.Local local=AuthRepository.Local.missing(false,false);
        Exception readError;
        boolean holdReads;
        int reads,submits,signouts,resets,signoutCancels;
        final List<ScreenLoader.Callback<AuthRepository.Local>> held=new ArrayList<>();
        ScreenLoader.Callback<AuthUser> submit;
        ScreenLoader.Callback<AuthRepository.Logout> signout;
        ScreenLoader.Callback<Boolean> reset;
        public Cancellable current(ScreenLoader.Callback<AuthRepository.Local> done){
            reads++;if(holdReads)held.add(done);else done.done(local,readError);return ()->{};
        }
        public Cancellable verify(ScreenLoader.Callback<AuthRepository.Verification> done){
            done.done(AuthRepository.Verification.valid(local.user),null);return ()->{};
        }
        public Cancellable signIn(String email,String password,boolean register,ScreenLoader.Callback<AuthUser> done){
            submits++;submit=done;return ()->{};
        }
        public Cancellable signOut(ScreenLoader.Callback<AuthRepository.Logout> done){
            signouts++;signout=done;return ()->signoutCancels++;
        }
        public Cancellable retryRevocation(ScreenLoader.Callback<AuthRepository.Logout> done){return ()->{};}
        public Cancellable resetLocal(ScreenLoader.Callback<Boolean> done){resets++;reset=done;return ()->{};}
        void deliver(int index,AuthRepository.Local value,Exception error){held.get(index).done(value,error);}
    }
    private static final class Case {
        final Port port=new Port();final List<AuthState> states=new ArrayList<>();
        final AuthController controller=new AuthController(port,states::add);
        AuthState state(){return states.get(states.size()-1);}
        void submit(boolean register){controller.signIn(USER.email,"synthetic-secret",register);}
    }
    private static Exception http(int status){
        try{
            Constructor<ApiClient.ApiException> ctor=ApiClient.ApiException.class.getDeclaredConstructor(int.class,String.class);
            ctor.setAccessible(true);return ctor.newInstance(status,null);
        }catch(Exception error){throw new AssertionError(error);}
    }
    @Test public void deferredCapacityReconcilesBeforeExplicitResubmitInBothModes(){
        for(boolean register:new boolean[]{false,true}){
            Case c=new Case();c.port.local=AuthRepository.Local.missing(true,false);c.controller.start();c.submit(register);
            c.port.local=AuthRepository.Local.missing(false,false);c.controller.onLedgerChanged();
            c.port.submit.done(null,new AuthRepository.CapacityFailure());
            assertEquals(AuthState.Kind.SIGNED_OUT,c.state().kind);assertFalse(c.state().revocationPending);
            assertEquals(2,c.port.reads);assertEquals(1,c.port.submits);
            assertTrue(AuthViewPolicy.derive(c.state(),register?AuthViewPolicy.Mode.REGISTER:AuthViewPolicy.Mode.LOGIN,
                c.controller.canRetry(),c.controller.canResetLocal()).submit);
            c.submit(register);assertEquals(2,c.port.submits);
            c.controller.close();
        }
    }
    @Test public void typedFailedSubmitsKeepErrorAndReconcilePendingBeforeOrAfterCallback(){
        Exception[] failures={http(400),http(401),http(409),http(429),
            new NetworkFailure(NetworkFailure.Kind.OFFLINE,"offline"),
            new NetworkFailure(NetworkFailure.Kind.TIMEOUT,"timeout"),
            new AuthRepository.LocalStorageFailure(new IllegalStateException("synthetic"))};
        for(boolean register:new boolean[]{false,true})for(boolean eventBefore:new boolean[]{false,true})
            for(Exception failure:failures){
                Case c=new Case();c.port.local=AuthRepository.Local.missing(true,false);c.controller.start();c.submit(register);
                c.port.local=AuthRepository.Local.missing(false,false);
                if(eventBefore)c.controller.onLedgerChanged();
                c.port.submit.done(null,failure);
                if(!eventBefore)c.controller.onLedgerChanged();
                AuthState.Kind expected=failure instanceof AuthRepository.LocalStorageFailure?AuthState.Kind.LOCAL_STORAGE_ERROR:
                    failure instanceof NetworkFailure&&((NetworkFailure)failure).kind==NetworkFailure.Kind.OFFLINE?
                    AuthState.Kind.OFFLINE:AuthState.Kind.ERROR;
                assertEquals(expected,c.state().kind);
                assertFalse(c.state().revocationPending);assertEquals(2,c.port.reads);assertEquals(1,c.port.submits);
                if(failure instanceof ApiClient.ApiException)
                    assertEquals(((ApiClient.ApiException)failure).status,c.state().httpStatus);
                assertFalse(AuthViewPolicy.derive(c.state(),register?AuthViewPolicy.Mode.REGISTER:AuthViewPolicy.Mode.LOGIN,
                    c.controller.canRetry(),c.controller.canResetLocal()).retryPending);
                c.controller.close();
            }
    }
    @Test public void nullOutcomeAndRepeatedNotificationsCannotReplayRegistrationOrOldRead(){
        Case c=new Case();c.port.local=AuthRepository.Local.missing(true,false);c.controller.start();c.submit(true);
        c.port.local=AuthRepository.Local.missing(false,false);c.controller.onLedgerChanged();c.controller.onLedgerChanged();
        c.port.holdReads=true;c.port.submit.done(null,null);
        assertEquals(2,c.port.reads);assertEquals(AuthState.Kind.ERROR,c.state().kind);
        c.controller.onLedgerChanged();assertEquals(3,c.port.reads);
        c.port.deliver(0,AuthRepository.Local.missing(true,false),null);
        assertTrue(c.state().revocationPending); // First still current until the replacement begins.
        c.port.deliver(1,AuthRepository.Local.missing(false,false),null);
        assertFalse(c.state().revocationPending);assertEquals(1,c.port.submits);
        c.controller.close();
    }
    @Test public void oldAckCannotCancelActiveSignoutAndDurableCommitWinsWithoutCallback(){
        Case c=new Case();c.port.local=AuthRepository.Local.unverified(USER,true);c.controller.start();
        c.controller.signOut();c.port.local=AuthRepository.Local.unverified(USER,false);
        c.controller.onLedgerChanged();assertEquals(AuthState.Kind.SIGNING_OUT,c.state().kind);
        assertEquals(0,c.port.signoutCancels);assertEquals(1,c.port.signouts);assertEquals(2,c.port.reads);
        c.port.local=AuthRepository.Local.missing(true,false);c.controller.onLedgerChanged();
        assertEquals(AuthState.Kind.REVOCATION_PENDING,c.state().kind);assertNull(c.state().user);
        assertEquals(1,c.port.signoutCancels);assertEquals(1,c.port.signouts);
        c.port.signout.done(null,new IllegalStateException("late"));
        assertEquals(AuthState.Kind.REVOCATION_PENDING,c.state().kind);
        c.controller.close();
    }
    @Test public void acknowledgementBeforeSignoutAndCallbackBeforeNotificationStayOrdered(){
        Case c=new Case();c.port.local=AuthRepository.Local.unverified(USER,true);c.controller.start();
        c.port.local=AuthRepository.Local.unverified(USER,false);c.controller.onLedgerChanged();
        assertEquals(AuthState.Kind.VALID,c.state().kind);assertFalse(c.state().revocationPending);
        c.controller.signOut();assertEquals(1,c.port.signouts);
        c.port.local=AuthRepository.Local.missing(true,false);
        c.port.signout.done(AuthRepository.Logout.PENDING,null);
        assertEquals(AuthState.Kind.REVOCATION_PENDING,c.state().kind);
        c.controller.onLedgerChanged();assertEquals(AuthState.Kind.REVOCATION_PENDING,c.state().kind);
        assertEquals(1,c.port.signouts);c.controller.close();
    }
    @Test public void newerDifferentIdentitySupersedesOldSignoutWithoutFalseSignedOut(){
        Case c=new Case();c.port.local=AuthRepository.Local.unverified(USER,true);c.controller.start();
        c.controller.signOut();c.port.local=AuthRepository.Local.unverified(OTHER,false);
        c.controller.onLedgerChanged();
        assertEquals(AuthState.Kind.VALID,c.state().kind);assertEquals(OTHER.id,c.state().user.id);
        assertEquals(1,c.port.signoutCancels);assertEquals(1,c.port.signouts);
        c.port.signout.done(AuthRepository.Logout.PENDING,null);
        assertEquals(AuthState.Kind.VALID,c.state().kind);assertEquals(OTHER.id,c.state().user.id);
        c.controller.close();
    }
    @Test public void deferredSuccessfulSubmitRechecksCurrentWithoutReplayAndCloseDropsLateRead(){
        Case c=new Case();c.port.local=AuthRepository.Local.missing(true,false);c.controller.start();c.submit(true);
        c.port.local=AuthRepository.Local.unverified(USER,false);c.controller.onLedgerChanged();
        c.port.submit.done(USER,null);
        assertEquals(AuthState.Kind.VALID,c.state().kind);assertEquals(1,c.port.submits);
        assertEquals(2,c.port.reads);assertFalse(c.state().revocationPending);
        Case closed=new Case();closed.port.local=AuthRepository.Local.missing(true,false);closed.controller.start();
        closed.submit(false);closed.controller.onLedgerChanged();closed.port.holdReads=true;
        closed.port.submit.done(null,http(401));int count=closed.states.size();closed.controller.close();
        closed.port.deliver(0,AuthRepository.Local.missing(false,false),null);
        assertEquals(count,closed.states.size());assertEquals(1,closed.port.submits);
    }
    @Test public void signoutCallbackAndReadOrderPreserveNewerDurableState(){
        Case c=new Case();c.port.local=AuthRepository.Local.unverified(USER,true);c.controller.start();
        c.controller.signOut();c.port.holdReads=true;c.controller.onLedgerChanged();assertEquals(2,c.port.reads);
        c.port.local=AuthRepository.Local.missing(true,false);c.port.signout.done(AuthRepository.Logout.PENDING,null);
        assertEquals(AuthState.Kind.REVOCATION_PENDING,c.state().kind);
        c.port.deliver(0,AuthRepository.Local.unverified(USER,false),null);
        assertEquals(AuthState.Kind.REVOCATION_PENDING,c.state().kind);
        c.port.holdReads=false;c.port.local=AuthRepository.Local.missing(false,false);c.controller.onLedgerChanged();
        assertEquals(AuthState.Kind.SIGNED_OUT,c.state().kind);assertEquals(1,c.port.signouts);
        c.controller.close();
    }
    @Test public void realSignoutFailureWithActiveLocalIdentityRemainsActionable(){
        Case c=new Case();c.port.local=AuthRepository.Local.unverified(USER,true);c.controller.start();c.controller.signOut();
        c.port.signout.done(null,new AuthRepository.LocalStorageFailure(new IllegalStateException("synthetic")));
        assertEquals(AuthState.Kind.LOCAL_STORAGE_ERROR,c.state().kind);
        assertNotNull(c.state().user);assertTrue(c.controller.canRetry());
        c.port.local=AuthRepository.Local.unverified(USER,false);c.controller.onLedgerChanged();
        assertEquals(AuthState.Kind.LOCAL_STORAGE_ERROR,c.state().kind);
        assertFalse(c.state().revocationPending);assertEquals(1,c.port.signouts);
        c.controller.retry();assertEquals(2,c.port.signouts);c.controller.close();
    }
    @Test public void ambiguousResetNeedsReadableEmptyAndDefinitiveFailureKeepsRecovery(){
        Case confirmed=new Case();confirmed.port.readError=new IllegalStateException("unreadable");confirmed.controller.start();
        confirmed.controller.resetLocal();confirmed.port.readError=null;
        confirmed.port.local=AuthRepository.Local.missing(false,false);confirmed.controller.onLedgerChanged();
        confirmed.port.reset.done(null,new NetworkFailure(NetworkFailure.Kind.TIMEOUT,"timeout"));
        assertEquals(AuthState.Kind.SIGNED_OUT,confirmed.state().kind);assertFalse(confirmed.controller.isResetOutcomeUncertain());
        Case active=new Case();active.port.readError=new IllegalStateException("unreadable");active.controller.start();
        active.controller.resetLocal();active.port.readError=null;active.port.local=AuthRepository.Local.unverified(USER,false);
        active.controller.onLedgerChanged();active.port.reset.done(null,new NetworkFailure(NetworkFailure.Kind.TIMEOUT,"timeout"));
        assertEquals(AuthState.Kind.LOCAL_STORAGE_ERROR,active.state().kind);assertTrue(active.controller.canResetLocal());
        Case failed=new Case();failed.port.readError=new IllegalStateException("unreadable");failed.controller.start();
        failed.controller.resetLocal();failed.port.readError=null;failed.port.local=AuthRepository.Local.missing(false,false);
        failed.controller.onLedgerChanged();failed.port.reset.done(false,null);
        assertEquals(AuthState.Kind.LOCAL_STORAGE_ERROR,failed.state().kind);assertFalse(failed.controller.isResetOutcomeUncertain());
        assertTrue(failed.controller.canResetLocal());
        Case cancelled=new Case();cancelled.port.readError=new IllegalStateException("unreadable");
        cancelled.controller.start();cancelled.controller.resetLocal();cancelled.port.readError=null;
        cancelled.port.local=AuthRepository.Local.missing(false,false);cancelled.controller.onLedgerChanged();
        cancelled.port.reset.done(null,new NetworkFailure(NetworkFailure.Kind.CANCELLED,"cancelled"));
        assertEquals(AuthState.Kind.LOCAL_STORAGE_ERROR,cancelled.state().kind);
        assertFalse(cancelled.controller.isResetOutcomeUncertain());assertEquals(1,cancelled.port.reads);
    }
    @Test public void timeoutBeforeResetEventCanReconcileAndCloseRejectsLateCompletion(){
        Case c=new Case();c.port.readError=new IllegalStateException("unreadable");c.controller.start();c.controller.resetLocal();
        c.port.reset.done(null,new NetworkFailure(NetworkFailure.Kind.TIMEOUT,"timeout"));
        assertEquals(AuthState.Kind.LOCAL_STORAGE_ERROR,c.state().kind);assertTrue(c.controller.isResetOutcomeUncertain());
        c.port.readError=null;c.port.local=AuthRepository.Local.missing(false,false);c.controller.onLedgerChanged();
        assertEquals(AuthState.Kind.SIGNED_OUT,c.state().kind);
        Case closed=new Case();closed.port.readError=new IllegalStateException("unreadable");closed.controller.start();
        closed.controller.resetLocal();int count=closed.states.size();closed.controller.close();
        closed.port.reset.done(true,null);closed.controller.onLedgerChanged();
        assertEquals(count,closed.states.size());
    }
}
