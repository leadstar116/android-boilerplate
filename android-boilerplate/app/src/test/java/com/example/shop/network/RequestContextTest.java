package com.example.shop.network;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

public final class RequestContextTest {
    private static final class Clock implements RequestContext.Clock {
        long now;
        public long nanoTime(){return now;}
        public long wallTimeMillis(){return 0;}
    }
    private static class Connection extends HttpURLConnection {
        final CountDownLatch disconnected=new CountDownLatch(1);
        Connection() throws Exception{super(new URL("http://example.invalid"));}
        public void connect(){}
        public void disconnect(){disconnected.countDown();}
        public boolean usingProxy(){return false;}
    }
    @Test public void cancellationBeforeRegistrationClosesLateConnection() throws Exception{
        RequestContext context=new RequestContext(RequestContext.SYSTEM,1_000);
        assertTrue(context.cancel());assertFalse(context.cancel());
        Connection connection=new Connection();
        try{context.connection(connection);fail();}
        catch(NetworkFailure error){assertEquals(NetworkFailure.Kind.CANCELLED,error.kind);}
        assertTrue(connection.disconnected.await(1,TimeUnit.SECONDS));
    }
    @Test public void monotonicBudgetExpiresWithoutWallClock() throws Exception{
        Clock clock=new Clock();RequestContext context=new RequestContext(clock,100);
        clock.now=99_000_000L;assertEquals(1,context.remainingMillis());
        clock.now=100_000_000L;
        try{context.check();fail();}catch(NetworkFailure error){assertEquals(NetworkFailure.Kind.TIMEOUT,error.kind);}
    }
    @Test public void cancellationClosesRegisteredStreamAndConnection() throws Exception{
        RequestContext context=new RequestContext(RequestContext.SYSTEM,1_000);
        Connection connection=new Connection();context.connection(connection);
        CountDownLatch closed=new CountDownLatch(1);
        ByteArrayInputStream stream=new ByteArrayInputStream(new byte[]{1}){
            @Override public void close(){closed.countDown();}
        };
        context.stream(stream);context.cancel();
        assertTrue(connection.disconnected.await(1,TimeUnit.SECONDS));assertTrue(closed.await(1,TimeUnit.SECONDS));
    }
    @Test public void cancelAfterCompletionDoesNotInterruptFinishedWorker() throws Exception{
        RequestContext context=new RequestContext(RequestContext.SYSTEM,1_000);
        context.enter();context.finish();
        assertFalse(context.cancel());assertFalse(Thread.currentThread().isInterrupted());
        context.leave();
    }
    @Test public void boundedCleanupQueueSaturatesWithoutBlockingCallerAndDrains() throws Exception{
        ThreadPoolExecutor cleanup=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(1));
        CountDownLatch blocking=new CountDownLatch(1),entered=new CountDownLatch(1);
        Connection first=new Connection(){
            @Override public void disconnect(){
                entered.countDown();
                try{blocking.await();}catch(InterruptedException error){Thread.currentThread().interrupt();}
                super.disconnect();
            }
        };
        Connection second=new Connection(),third=new Connection();
        RequestContext a=new RequestContext(RequestContext.SYSTEM,2_000,cleanup);
        RequestContext b=new RequestContext(RequestContext.SYSTEM,2_000,cleanup);
        RequestContext c=new RequestContext(RequestContext.SYSTEM,2_000,cleanup);
        try{
            a.connection(first);assertTrue(a.cancel());assertTrue(entered.await(1,TimeUnit.SECONDS));
            b.connection(second);assertTrue(b.cancel());
            c.connection(third);assertTrue(c.cancel());assertTrue(c.needsWorkerCleanup());
        }finally{blocking.countDown();}
        assertTrue(first.disconnected.await(1,TimeUnit.SECONDS));
        assertTrue(second.disconnected.await(1,TimeUnit.SECONDS));
        // The real request worker owns this fallback, exercised in ApiClientTest.
        third.disconnect();assertTrue(third.disconnected.await(1,TimeUnit.SECONDS));
        cleanup.shutdownNow();
    }
    @Test public void pausedCleanupCannotInterruptWorkerAfterOwnershipRelease() throws Exception{
        CountDownLatch submitting=new CountDownLatch(1),resume=new CountDownLatch(1),registered=new CountDownLatch(1);
        CountDownLatch leave=new CountDownLatch(1),left=new CountDownLatch(1),stopped=new CountDownLatch(1);
        Executor paused=task->{submitting.countDown();await(resume);task.run();};
        RequestContext context=new RequestContext(RequestContext.SYSTEM,5_000,paused);
        Connection connection=new Connection();AtomicBoolean stale=new AtomicBoolean(true);
        Thread worker=new Thread(()->{
            context.enter();
            try{context.connection(connection);}catch(NetworkFailure error){throw new AssertionError(error);}
            registered.countDown();await(leave);context.leave();context.finish();left.countDown();
            while(stopped.getCount()>0)Thread.yield();
            stale.set(Thread.currentThread().isInterrupted());
        });
        Thread canceller=new Thread(()->{try{context.cancel();}finally{stopped.countDown();}});
        try{
            worker.start();assertTrue(registered.await(1,TimeUnit.SECONDS));
            canceller.start();assertTrue(submitting.await(1,TimeUnit.SECONDS));
            leave.countDown();assertTrue(left.await(1,TimeUnit.SECONDS));
            resume.countDown();canceller.join(1_000);worker.join(1_000);
            assertFalse(canceller.isAlive());assertFalse(worker.isAlive());assertFalse(stale.get());
        }finally{leave.countDown();resume.countDown();}
    }
    @Test public void cancellationBeforeWorkerEnterIsTypedWithoutStaleInterrupt() throws Exception{
        RequestContext context=new RequestContext(RequestContext.SYSTEM,2_000);
        assertTrue(context.cancel());
        final boolean[] interrupted={true};
        Thread worker=new Thread(()->{
            context.enter();
            try{context.check();fail();}catch(NetworkFailure error){assertEquals(NetworkFailure.Kind.CANCELLED,error.kind);}
            finally{context.leave();}
            interrupted[0]=Thread.currentThread().isInterrupted();
        });
        worker.start();worker.join(1_000);
        assertFalse(worker.isAlive());assertFalse(interrupted[0]);
    }
    @Test public void releaseDuringPausedCleanupKeepsExactlyOneResourceOwner() throws Exception{
        CountDownLatch submitting=new CountDownLatch(1),resume=new CountDownLatch(1),released=new CountDownLatch(1);
        Executor paused=task->{submitting.countDown();await(resume);task.run();};
        RequestContext context=new RequestContext(RequestContext.SYSTEM,2_000,paused);
        Connection connection=new Connection();context.connection(connection);
        Thread canceller=new Thread(context::cancel);canceller.start();
        assertTrue(submitting.await(1,TimeUnit.SECONDS));
        AtomicBoolean workerOwns=new AtomicBoolean(true);
        Thread worker=new Thread(()->{workerOwns.set(context.releaseConnection(connection));released.countDown();});
        worker.start();assertEquals(1,released.getCount()); // Must wait for dispatch decision.
        resume.countDown();canceller.join(1_000);worker.join(1_000);
        assertFalse(workerOwns.get());assertTrue(connection.disconnected.await(1,TimeUnit.SECONDS));
    }
    @Test public void injectedInlineExecutorCannotClosePlatformConnectionOnCaller() throws Exception{
        AtomicReference<Thread> closedOn=new AtomicReference<>();
        Connection connection=new Connection(){
            @Override public void disconnect(){closedOn.set(Thread.currentThread());super.disconnect();}
        };
        RequestContext context=new RequestContext(RequestContext.SYSTEM,2_000,Runnable::run);
        context.connection(connection);
        Thread caller=Thread.currentThread();
        assertTrue(context.cancel());
        assertTrue(connection.disconnected.await(1,TimeUnit.SECONDS));
        assertNotSame(caller,closedOn.get());
    }
    private static void await(CountDownLatch latch){
        try{if(!latch.await(2,TimeUnit.SECONDS))throw new AssertionError("Latch timed out");}
        catch(InterruptedException error){Thread.currentThread().interrupt();throw new AssertionError(error);}
    }
}
