package com.example.shop.ui;

import com.example.shop.network.NetworkFailure;
import com.example.shop.network.RequestContext;
import com.example.shop.presentation.Cancellable;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import java.util.concurrent.ArrayBlockingQueue;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

public final class TaskScopeTest {
    private ThreadPoolExecutor io;private ScheduledThreadPoolExecutor timer;private Dispatcher main;
    private static final class BlockingDisconnect extends HttpURLConnection {
        final CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        BlockingDisconnect() throws Exception{super(new URL("http://127.0.0.1/"));}
        public void connect(){}public boolean usingProxy(){return false;}
        public void disconnect(){
            entered.countDown();boolean interrupted=false;
            while(true)try{release.await();break;}catch(InterruptedException error){interrupted=true;}
            if(interrupted)Thread.currentThread().interrupt();
        }
    }
    private static final class Dispatcher implements TaskScope.Dispatcher {
        final LinkedBlockingQueue<Runnable> callbacks=new LinkedBlockingQueue<>();
        public void post(Runnable task){callbacks.add(task);}
        public void clear(){callbacks.clear();}
        void next() throws Exception{Runnable call=callbacks.poll(2,TimeUnit.SECONDS);assertNotNull(call);call.run();}
    }
    @Before public void start(){
        io=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(1));
        timer=new ScheduledThreadPoolExecutor(1);timer.setRemoveOnCancelPolicy(true);main=new Dispatcher();
    }
    @After public void stop(){io.shutdownNow();timer.shutdownNow();}
    @Test public void saturationReturnsTypedQueueFailureAndNeverRunsOnCaller() throws Exception{
        TaskScope scope=new TaskScope(io,timer,main,2_000);
        CountDownLatch started=new CountDownLatch(1),release=new CountDownLatch(1);
        scope.call(()->{started.countDown();release.await();return 1;},(value,error)->{});
        assertTrue(started.await(1,TimeUnit.SECONDS));
        scope.call(()->2,(value,error)->{});
        AtomicReference<Exception> failed=new AtomicReference<>();
        Thread caller=Thread.currentThread();
        scope.call(()->{fail("Rejected work ran");return 3;},(value,error)->{
            assertSame(caller,Thread.currentThread());failed.set(error);
        });
        main.next();assertEquals(NetworkFailure.Kind.QUEUE,((NetworkFailure)failed.get()).kind);
        release.countDown();scope.close();
    }
    @Test public void queuedCancellationRemovesWorkAndNoCallback() throws Exception{
        TaskScope scope=new TaskScope(io,timer,main,2_000);
        CountDownLatch started=new CountDownLatch(1),release=new CountDownLatch(1);
        scope.call(()->{started.countDown();release.await();return 1;},(value,error)->{});
        assertTrue(started.await(1,TimeUnit.SECONDS));
        AtomicInteger ran=new AtomicInteger(),callbacks=new AtomicInteger();
        Cancellable queued=scope.call(()->{ran.incrementAndGet();return 2;},(value,error)->callbacks.incrementAndGet());
        queued.cancel();release.countDown();
        io.shutdown();assertTrue(io.awaitTermination(1,TimeUnit.SECONDS));
        while(!main.callbacks.isEmpty())main.next();
        assertEquals(0,ran.get());assertEquals(0,callbacks.get());scope.close();
    }
    @Test public void queuedDeadlineReportsTimeoutAndDoesNotExecute() throws Exception{
        TaskScope scope=new TaskScope(io,timer,main,100);
        CountDownLatch started=new CountDownLatch(1),release=new CountDownLatch(1);
        io.execute(()->{started.countDown();try{release.await();}catch(InterruptedException ignored){Thread.currentThread().interrupt();}});
        assertTrue(started.await(1,TimeUnit.SECONDS));
        AtomicInteger ran=new AtomicInteger();AtomicReference<Exception> result=new AtomicReference<>();
        scope.call(()->{ran.incrementAndGet();return 2;},(value,error)->result.set(error));
        main.next();
        assertNotNull(result.get());assertEquals(NetworkFailure.Kind.TIMEOUT,((NetworkFailure)result.get()).kind);
        release.countDown();io.shutdown();assertTrue(io.awaitTermination(1,TimeUnit.SECONDS));
        assertEquals(0,ran.get());scope.close();
    }
    @Test public void closeCancelsActiveWaitWithoutLateCallback() throws Exception{
        TaskScope scope=new TaskScope(io,timer,main,2_000);
        CountDownLatch active=new CountDownLatch(1);AtomicInteger callbacks=new AtomicInteger();
        scope.call(()->{active.countDown();RequestContext.current().await(1_500);return 1;},
            (value,error)->callbacks.incrementAndGet());
        assertTrue(active.await(1,TimeUnit.SECONDS));scope.close();
        io.shutdown();assertTrue(io.awaitTermination(1,TimeUnit.SECONDS));
        assertTrue(main.callbacks.isEmpty());assertEquals(0,callbacks.get());
    }
    @Test public void cancellationSuppressesCallbackAlreadyPostedToMain() throws Exception{
        TaskScope scope=new TaskScope(io,timer,main,2_000);
        AtomicInteger callbacks=new AtomicInteger();
        Cancellable request=scope.call(()->1,(value,error)->callbacks.incrementAndGet());
        io.shutdown();assertTrue(io.awaitTermination(1,TimeUnit.SECONDS));
        request.cancel();main.next();
        assertEquals(0,callbacks.get());scope.close();
    }
    @Test public void blockedPhysicalDisconnectNeverBlocksUiCancellation() throws Exception{
        ThreadPoolExecutor cleanup=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(2));
        BlockingDisconnect connection=new BlockingDisconnect();CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        TaskScope scope=new TaskScope(io,timer,cleanup,main,2_000);
        try{
            Cancellable task=scope.call(()->{
                RequestContext.current().connection(connection);entered.countDown();release.await();return 1;
            },(value,error)->fail("Cancelled callback"));
            assertTrue(entered.await(1,TimeUnit.SECONDS));
            Thread ui=new Thread(task::cancel);ui.start();
            assertTrue(connection.entered.await(1,TimeUnit.SECONDS));
            ui.join(300);assertFalse("UI cancellation waited for disconnect",ui.isAlive());
            while(!main.callbacks.isEmpty())main.next();
        }finally{connection.release.countDown();release.countDown();scope.close();cleanup.shutdownNow();}
    }
    @Test public void blockedFirstCleanupDoesNotDelayAnotherDeadlineAndExpiryWins() throws Exception{
        ThreadPoolExecutor cleanup=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(2));
        BlockingDisconnect connection=new BlockingDisconnect();
        TaskScope first=new TaskScope(io,timer,cleanup,main,150);
        Dispatcher secondMain=new Dispatcher();TaskScope second=new TaskScope(io,timer,cleanup,secondMain,300);
        CountDownLatch entered=new CountDownLatch(1),hold=new CountDownLatch(1);
        AtomicReference<Exception> firstFailure=new AtomicReference<>(),secondFailure=new AtomicReference<>();
        try{
            first.call(()->{
                RequestContext.current().connection(connection);entered.countDown();hold.await();return 1;
            },(value,error)->firstFailure.set(error));
            assertTrue(entered.await(1,TimeUnit.SECONDS));
            assertTrue(connection.entered.await(1,TimeUnit.SECONDS));
            main.next();
            assertEquals(NetworkFailure.Kind.TIMEOUT,((NetworkFailure)firstFailure.get()).kind);
            CountDownLatch occupied=new CountDownLatch(1),unblock=new CountDownLatch(1);
            io.execute(()->{occupied.countDown();try{unblock.await();}catch(InterruptedException ignored){}});
            assertTrue(occupied.await(1,TimeUnit.SECONDS));
            second.call(()->2,(value,error)->secondFailure.set(error));
            secondMain.next();
            assertEquals(NetworkFailure.Kind.TIMEOUT,((NetworkFailure)secondFailure.get()).kind);
            unblock.countDown();
        }finally{connection.release.countDown();hold.countDown();first.close();second.close();cleanup.shutdownNow();}
    }
    @Test public void deadlineAlreadyWonStillDeliversTimeoutAfterLateCancel() throws Exception{
        TaskScope scope=new TaskScope(io,timer,main,100);
        CountDownLatch entered=new CountDownLatch(1),release=new CountDownLatch(1);
        io.execute(()->{entered.countDown();try{release.await();}catch(InterruptedException ignored){}});
        assertTrue(entered.await(1,TimeUnit.SECONDS));
        AtomicReference<Exception> result=new AtomicReference<>();
        Cancellable request=scope.call(()->1,(value,error)->result.set(error));
        Runnable posted=main.callbacks.poll(1,TimeUnit.SECONDS);assertNotNull(posted);
        request.cancel();posted.run();
        assertEquals(NetworkFailure.Kind.TIMEOUT,((NetworkFailure)result.get()).kind);
        release.countDown();scope.close();
    }
    @Test public void pooledWorkerHandlesNextRequestWithoutStaleInterrupt() throws Exception{
        TaskScope first=new TaskScope(io,timer,main,2_000);
        CountDownLatch entered=new CountDownLatch(1),exited=new CountDownLatch(1);
        Cancellable cancelled=first.call(()->{
            try{entered.countDown();RequestContext.current().await(1_500);return 1;}
            finally{exited.countDown();}
        },(value,error)->fail("Cancelled callback"));
        assertTrue(entered.await(1,TimeUnit.SECONDS));cancelled.cancel();
        assertTrue(exited.await(1,TimeUnit.SECONDS));
        TaskScope second=new TaskScope(io,timer,main,2_000);
        AtomicReference<Exception> failure=new AtomicReference<>();AtomicInteger value=new AtomicInteger();
        second.call(()->{
            assertFalse(Thread.currentThread().isInterrupted());
            return 2;
        },(result,error)->{failure.set(error);value.set(result==null?0:result);});
        for(int i=0;i<3&&value.get()!=2;i++)main.next();
        assertNull(failure.get());assertEquals(2,value.get());
        first.close();second.close();
    }
}
