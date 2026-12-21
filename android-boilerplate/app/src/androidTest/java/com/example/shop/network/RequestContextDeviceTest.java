package com.example.shop.network;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Prepared Android runtime checks for terminal response and worker ownership ordering. */
@RunWith(AndroidJUnit4.class)
public final class RequestContextDeviceTest {
    private static void await(CountDownLatch latch){
        try{if(!latch.await(2,TimeUnit.SECONDS))throw new AssertionError("Timed out");}
        catch(InterruptedException error){Thread.currentThread().interrupt();throw new AssertionError(error);}
    }
    private static void awaitUninterruptibly(CountDownLatch latch){
        boolean interrupted=false;
        while(true)try{latch.await();break;}catch(InterruptedException error){interrupted=true;}
        if(interrupted)Thread.currentThread().interrupt();
    }
    @Test public void headCannotSucceedAfterExpiryDuringHeaderRead() throws Exception{
        CountDownLatch header=new CountDownLatch(1),resume=new CountDownLatch(1);
        HttpURLConnection fake=new HttpURLConnection(new URL("http://127.0.0.1/")){
            public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
            public int getResponseCode(){return 200;}
            public String getHeaderField(String key){
                if("ETag".equals(key)){header.countDown();awaitUninterruptibly(resume);}
                return null;
            }
        };
        ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
        RequestContext context=new RequestContext(RequestContext.SYSTEM,5_000);
        AtomicReference<Object> result=new AtomicReference<>();
        try(ApiClient client=new ApiClient("http://127.0.0.1",url->fake,RequestContext.SYSTEM,
            (delay,scope)->scope.await(delay),()->0.5,timer)){
            Thread worker=new Thread(()->{
                context.enter();
                try{result.set(client.request("HEAD","/api/v1/test",null,null,null));}
                catch(Exception error){result.set(error);}
                finally{context.leave();}
            });
            worker.start();assertTrue(header.await(2,TimeUnit.SECONDS));
            assertTrue(context.expire());resume.countDown();worker.join(2_000);
            assertFalse(worker.isAlive());assertTrue(result.get() instanceof NetworkFailure);
            assertEquals(NetworkFailure.Kind.TIMEOUT,((NetworkFailure)result.get()).kind);
        }finally{resume.countDown();timer.shutdownNow();}
    }
    @Test public void releasedWorkerIsNeverInterruptedByDelayedCancellation() throws Exception{
        CountDownLatch submitting=new CountDownLatch(1),resume=new CountDownLatch(1),ready=new CountDownLatch(1);
        CountDownLatch leave=new CountDownLatch(1),left=new CountDownLatch(1),stopped=new CountDownLatch(1);
        Executor paused=task->{submitting.countDown();await(resume);task.run();};
        RequestContext context=new RequestContext(RequestContext.SYSTEM,5_000,paused);
        HttpURLConnection fake=new HttpURLConnection(new URL("http://127.0.0.1/")){
            public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
        };
        AtomicBoolean stale=new AtomicBoolean(true);
        Thread worker=new Thread(()->{
            context.enter();
            try{context.connection(fake);}catch(NetworkFailure error){throw new AssertionError(error);}
            ready.countDown();await(leave);context.leave();context.finish();left.countDown();
            while(stopped.getCount()>0)Thread.yield();
            stale.set(Thread.currentThread().isInterrupted());
        });
        Thread canceller=new Thread(()->{try{context.cancel();}finally{stopped.countDown();}});
        try{
            worker.start();assertTrue(ready.await(2,TimeUnit.SECONDS));
            canceller.start();assertTrue(submitting.await(2,TimeUnit.SECONDS));
            leave.countDown();assertTrue(left.await(2,TimeUnit.SECONDS));
            resume.countDown();canceller.join(2_000);worker.join(2_000);
            assertFalse(worker.isAlive());assertFalse(canceller.isAlive());assertFalse(stale.get());
        }finally{leave.countDown();resume.countDown();}
    }
}
