package com.example.shop.network;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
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
}
