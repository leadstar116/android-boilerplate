package com.example.shop.network;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.After;
import org.junit.Test;
import static org.junit.Assert.*;

/** Deterministic boundaries reproduced by the independent terminal-outcome probe. */
public final class ApiClientRaceTest {
    private final ScheduledExecutorService scheduler=Executors.newSingleThreadScheduledExecutor();
    @After public void stop(){scheduler.shutdownNow();}
    private static final class PausedConnection extends HttpURLConnection {
        int status=200;
        final CountDownLatch headerEntered=new CountDownLatch(1),resumeHeader=new CountDownLatch(1);
        final CountDownLatch statusEntered=new CountDownLatch(1),resumeStatus=new CountDownLatch(1);
        final CountDownLatch bodyEntered=new CountDownLatch(1),resumeBody=new CountDownLatch(1);
        boolean pauseHeader,failHeader,failStatus;
        boolean pauseStatus,pauseBody;
        PausedConnection() throws Exception{super(new URL("http://127.0.0.1/api/v1/test"));}
        public void connect(){}public void disconnect(){}public boolean usingProxy(){return false;}
        @Override public int getResponseCode(){
            if(pauseStatus){statusEntered.countDown();awaitUninterruptibly(resumeStatus);}
            if(failStatus)throw new IllegalStateException("platform status failure");
            return status;
        }
        @Override public String getHeaderField(String key){
            if("ETag".equals(key)&&pauseHeader){
                headerEntered.countDown();awaitUninterruptibly(resumeHeader);
                if(failHeader)throw new RuntimeException(new NullPointerException("platform disconnected"));
            }
            return "tag";
        }
        @Override public long getContentLengthLong(){return status==304?123:status==204?0:-1;}
        @Override public String getContentType(){return "application/json";}
        @Override public OutputStream getOutputStream(){return new ByteArrayOutputStream();}
        @Override public InputStream getInputStream(){
            if(pauseBody)return new InputStream(){
                @Override public int read(){
                    bodyEntered.countDown();awaitUninterruptibly(resumeBody);
                    throw new RuntimeException(new NullPointerException("platform body failure"));
                }
            };
            return new ByteArrayInputStream((status==204||status==304?"":"{}").getBytes(StandardCharsets.UTF_8));
        }
    }
    private static void awaitUninterruptibly(CountDownLatch latch){
        boolean interrupted=false;
        while(true)try{latch.await();break;}catch(InterruptedException error){interrupted=true;}
        if(interrupted)Thread.currentThread().interrupt();
    }
    private ApiClient client(PausedConnection connection,Runnable beforeOutcome){
        return new ApiClient("http://127.0.0.1",url->connection,RequestContext.SYSTEM,
            (delay,context)->context.await(delay),()->0.5,scheduler,null,beforeOutcome);
    }
    private static final class Run {
        final AtomicReference<Object> result=new AtomicReference<>();
        final Thread worker;
        Run(RequestContext context,ApiClient client,String method,String tag){
            worker=new Thread(()->{
                context.enter();
                try{result.set(client.request(method,"/api/v1/"+("POST".equals(method)?"auth/logout":"test"),null,null,tag));}
                catch(Exception error){result.set(error);}
                finally{context.leave();}
            });
            worker.start();
        }
        Object finish() throws Exception{worker.join(2_000);assertFalse(worker.isAlive());return result.get();}
    }
    private static void typed(Object result,NetworkFailure.Kind kind){
        assertTrue("Expected typed failure, got "+result,result instanceof NetworkFailure);
        assertEquals(kind,((NetworkFailure)result).kind);
    }
    @Test public void expiryDuringEtagReadWinsForHeadJson204304AndHttpError() throws Exception{
        for(int status:new int[]{200,204,304,401}){
            PausedConnection connection=new PausedConnection();connection.status=status;connection.pauseHeader=true;
            String method=status==204?"POST":status==200?"HEAD":"GET";
            RequestContext context=new RequestContext(RequestContext.SYSTEM,5_000);
            Run run=new Run(context,client(connection,()->{}),method,status==304?"old":null);
            assertTrue(connection.headerEntered.await(1,TimeUnit.SECONDS));
            assertTrue(context.expire());connection.resumeHeader.countDown();
            typed(run.finish(),NetworkFailure.Kind.TIMEOUT);
        }
        PausedConnection json=new PausedConnection();json.pauseHeader=true;
        RequestContext context=new RequestContext(RequestContext.SYSTEM,5_000);
        Run run=new Run(context,client(json,()->{}),"GET",null);
        assertTrue(json.headerEntered.await(1,TimeUnit.SECONDS));
        assertTrue(context.expire());json.resumeHeader.countDown();
        typed(run.finish(),NetworkFailure.Kind.TIMEOUT);
    }
    @Test public void postParseBoundaryChoosesCancelOrExpiryAndKeepsActiveProgrammerError() throws Exception{
        for(boolean cancel:new boolean[]{false,true}){
            PausedConnection connection=new PausedConnection();
            CountDownLatch parsed=new CountDownLatch(1),resume=new CountDownLatch(1);
            RequestContext context=new RequestContext(RequestContext.SYSTEM,5_000);
            Run run=new Run(context,client(connection,()->{parsed.countDown();awaitUninterruptibly(resume);}),"GET",null);
            assertTrue(parsed.await(1,TimeUnit.SECONDS));
            assertTrue(cancel?context.cancel():context.expire());resume.countDown();
            typed(run.finish(),cancel?NetworkFailure.Kind.CANCELLED:NetworkFailure.Kind.TIMEOUT);
        }
        PausedConnection active=new PausedConnection();
        IllegalStateException programmer=new IllegalStateException("active programmer error");
        try{client(active,()->{throw programmer;}).request("GET","/api/v1/test",null,null,null);fail();}
        catch(IllegalStateException error){assertSame(programmer,error);}
    }
    @Test public void platformRuntimeAfterTerminalIsTypedWithCauseButActiveRuntimeIsPreserved() throws Exception{
        PausedConnection connection=new PausedConnection();connection.pauseHeader=true;connection.failHeader=true;
        RequestContext context=new RequestContext(RequestContext.SYSTEM,5_000);
        Run run=new Run(context,client(connection,()->{}),"HEAD",null);
        assertTrue(connection.headerEntered.await(1,TimeUnit.SECONDS));
        assertTrue(context.expire());connection.resumeHeader.countDown();
        Object outcome=run.finish();typed(outcome,NetworkFailure.Kind.TIMEOUT);
        assertTrue(((NetworkFailure)outcome).getCause() instanceof RuntimeException);
        PausedConnection active=new PausedConnection();active.failStatus=true;
        try{client(active,()->{}).request("GET","/api/v1/test",null,null,null);fail();}
        catch(IllegalStateException error){assertEquals("platform status failure",error.getMessage());}
    }
    @Test public void statusAndBodyRuntimeAfterExpiryUseTypedBoundary() throws Exception{
        PausedConnection status=new PausedConnection();status.pauseStatus=true;status.failStatus=true;
        RequestContext first=new RequestContext(RequestContext.SYSTEM,5_000);
        Run statusRun=new Run(first,client(status,()->{}),"GET",null);
        assertTrue(status.statusEntered.await(1,TimeUnit.SECONDS));
        assertTrue(first.expire());status.resumeStatus.countDown();
        Object firstResult=statusRun.finish();typed(firstResult,NetworkFailure.Kind.TIMEOUT);
        assertTrue(((NetworkFailure)firstResult).getCause() instanceof IllegalStateException);

        PausedConnection body=new PausedConnection();body.pauseBody=true;
        RequestContext second=new RequestContext(RequestContext.SYSTEM,5_000);
        Run bodyRun=new Run(second,client(body,()->{}),"GET",null);
        assertTrue(body.bodyEntered.await(1,TimeUnit.SECONDS));
        assertTrue(second.expire());body.resumeBody.countDown();
        Object secondResult=bodyRun.finish();typed(secondResult,NetworkFailure.Kind.TIMEOUT);
        assertTrue(((NetworkFailure)secondResult).getCause() instanceof RuntimeException);
    }
    @Test public void completedResponseWinsOverLaterExpiry() throws Exception{
        PausedConnection connection=new PausedConnection();connection.pauseHeader=true;
        RequestContext context=new RequestContext(RequestContext.SYSTEM,5_000);
        Run run=new Run(context,client(connection,()->{}),"HEAD",null);
        assertTrue(connection.headerEntered.await(1,TimeUnit.SECONDS));
        connection.resumeHeader.countDown();Object response=run.finish();
        assertTrue(response instanceof ApiClient.Response);
        assertEquals(200,((ApiClient.Response)response).status);
        assertTrue(context.expire()); // External scope remains available for subsequent work.
    }
    @Test public void ownedRequestClaimsSuccessBeforeLaterExpiry() throws Exception{
        PausedConnection connection=new PausedConnection();
        AtomicReference<RequestContext> scope=new AtomicReference<>();
        ApiClient client=new ApiClient("http://127.0.0.1",url->{
            scope.set(RequestContext.current());return connection;
        },RequestContext.SYSTEM,(delay,context)->context.await(delay),()->0.5,scheduler);
        assertEquals(200,client.request("HEAD","/api/v1/test",null,null,null).status);
        assertNotNull(scope.get());assertFalse(scope.get().expire());
    }
}
