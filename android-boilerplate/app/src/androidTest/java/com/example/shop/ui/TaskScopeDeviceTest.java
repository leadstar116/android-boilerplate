package com.example.shop.ui;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.shop.network.RequestContext;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

/** Prepared device proof for Activity-style scope cancellation and main callback suppression. */
@RunWith(AndroidJUnit4.class)
public final class TaskScopeDeviceTest {
    @Test public void closeCancelsActiveWaitAndSuppressesUiCallback() throws Exception{
        ThreadPoolExecutor io=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(1));
        ScheduledThreadPoolExecutor timers=new ScheduledThreadPoolExecutor(1);
        timers.setRemoveOnCancelPolicy(true);
        TaskScope scope=new TaskScope(io,timers);
        CountDownLatch entered=new CountDownLatch(1);AtomicInteger callbacks=new AtomicInteger();
        try{
            scope.call(()->{
                entered.countDown();RequestContext.current().await(10_000);return true;
            },(value,error)->callbacks.incrementAndGet());
            assertTrue(entered.await(2,TimeUnit.SECONDS));
            scope.close();io.shutdown();
            assertTrue(io.awaitTermination(2,TimeUnit.SECONDS));
            assertEquals(0,callbacks.get());
        }finally{scope.close();io.shutdownNow();timers.shutdownNow();}
    }
}
