package com.example.shop.ui;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.shop.network.RequestContext;
import com.example.shop.network.ApiClient;
import com.example.shop.presentation.Cancellable;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.net.ServerSocket;
import java.net.Socket;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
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
    @Test public void slowRealSocketCancelReturnsPromptlyWithoutUiCallback() throws Exception{
        ServerSocket server=new ServerSocket(0,1,java.net.InetAddress.getByName("127.0.0.1"));
        CountDownLatch received=new CountDownLatch(1),release=new CountDownLatch(1);
        Thread peer=new Thread(()->{
            try(Socket socket=server.accept()){
                InputStream input=socket.getInputStream();int ending=0,value;
                while((value=input.read())!=-1){
                    ending=((ending<<8)|value)&0xffffffff;
                    if(ending==0x0d0a0d0a)break;
                }
                socket.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\n\r\n{".getBytes(StandardCharsets.US_ASCII));
                socket.getOutputStream().flush();received.countDown();release.await(2,TimeUnit.SECONDS);
            }catch(Exception ignored){}
        });peer.setDaemon(true);peer.start();
        ThreadPoolExecutor io=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(1));
        ScheduledThreadPoolExecutor timer=new ScheduledThreadPoolExecutor(1);
        ApiClient client=new ApiClient("http://127.0.0.1:"+server.getLocalPort());
        TaskScope scope=new TaskScope(io,timer);AtomicInteger callbacks=new AtomicInteger();
        try{
            Cancellable request=scope.call(()->client.get("/api/v1/slow"),(value,error)->callbacks.incrementAndGet());
            assertTrue(received.await(2,TimeUnit.SECONDS));
            Thread ui=new Thread(request::cancel);ui.start();ui.join(300);assertFalse(ui.isAlive());
            release.countDown();io.shutdown();assertTrue(io.awaitTermination(2,TimeUnit.SECONDS));
            assertEquals(0,callbacks.get());
        }finally{scope.close();release.countDown();io.shutdownNow();timer.shutdownNow();client.close();server.close();}
    }
}
