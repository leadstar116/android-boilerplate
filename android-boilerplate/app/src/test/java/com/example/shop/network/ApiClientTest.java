package com.example.shop.network;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javax.net.ssl.SSLHandshakeException;
import static org.junit.Assert.*;

public final class ApiClientTest {
    private final ScheduledExecutorService scheduler=Executors.newSingleThreadScheduledExecutor();
    @After public void stop(){scheduler.shutdownNow();}
    private static final class Clock implements RequestContext.Clock {
        long nanos,wall=1_700_000_000_000L;
        public long nanoTime(){return nanos;}
        public long wallTimeMillis(){return wall;}
        void advance(long millis){nanos+=millis*1_000_000L;wall+=millis;}
    }
    private static final class Stub extends HttpURLConnection {
        int status=200,disconnects;long length=-1;
        String type="application/json; charset=utf-8",etag,retryAfter;
        byte[] body="{}".getBytes(StandardCharsets.UTF_8);
        IOException responseError;
        CountDownLatch responseEntered,responseGate;
        InputStream stream;
        OutputStream output;
        ByteArrayOutputStream written=new ByteArrayOutputStream();
        Stub() throws Exception{super(new URL("http://example.invalid/api/v1/test"));}
        public void connect(){}
        public void disconnect(){disconnects++;if(stream!=null)try{stream.close();}catch(Exception ignored){}}
        public boolean usingProxy(){return false;}
        @Override public int getResponseCode() throws IOException{
            if(responseEntered!=null){responseEntered.countDown();try{responseGate.await();}
                catch(InterruptedException error){Thread.currentThread().interrupt();throw new IOException("interrupted",error);}}
            if(responseError!=null)throw responseError;return status;
        }
        @Override public InputStream getInputStream(){return stream!=null?stream:new ByteArrayInputStream(body);}
        @Override public OutputStream getOutputStream(){return output!=null?output:written;}
        @Override public String getContentType(){return type;}
        @Override public long getContentLengthLong(){return length;}
        @Override public String getHeaderField(String name){
            if("ETag".equalsIgnoreCase(name))return etag;
            return "Retry-After".equalsIgnoreCase(name)?retryAfter:null;
        }
    }
    private static final class Source implements ApiClient.ConnectionFactory {
        final Queue<Stub> pending=new ArrayDeque<>();final List<Stub> used=new ArrayList<>();
        Source(Stub... values){for(Stub value:values)pending.add(value);}
        public HttpURLConnection open(URL url){Stub next=pending.remove();used.add(next);return next;}
    }
    private ApiClient client(Source source,Clock clock,List<Long> waits){
        return new ApiClient("http://example.invalid",source,clock,(delay,context)->{
            waits.add(delay);clock.advance(delay);context.check();
        },()->0.5,scheduler);
    }
    private static Stub status(int value) throws Exception{
        Stub stub=new Stub();stub.status=value;
        if(value==204||value==304)stub.body=new byte[0];
        return stub;
    }
    private static NetworkFailure failure(ApiClient client,String method,JSONObject body,String etag) throws Exception{
        try{client.request(method,"/api/v1/test",body,null,etag);fail("Expected failure");return null;}
        catch(NetworkFailure error){return error;}
    }
    @Test public void safeGetRetries503AndPreservesHeadersAndEtag() throws Exception{
        Stub first=status(503),second=status(200);second.etag="new";second.body="{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
        Source source=new Source(first,second);Clock clock=new Clock();List<Long> waits=new ArrayList<>();
        ApiClient client=client(source,clock,waits);
        ApiClient.Response result=client.request("GET","/api/v1/test",null,"secret","old");
        assertEquals(200,result.status);assertTrue(result.body.getBoolean("ok"));assertEquals("new",result.etag);
        assertEquals(2,source.used.size());assertEquals(1,waits.size());assertEquals(250L,(long)waits.get(0));
        for(Stub stub:source.used){assertEquals("Bearer secret",stub.getRequestProperty("Authorization"));
            assertEquals("old",stub.getRequestProperty("If-None-Match"));assertEquals(1,stub.disconnects);}
    }
    @Test public void rateLimitSecondsDateInvalidAndHugeAreBounded() throws Exception{
        Clock clock=new Clock();List<Long> waits=new ArrayList<>();
        Stub seconds=status(429);seconds.retryAfter="1";
        Source source=new Source(seconds,status(200));
        assertEquals(0,client(source,clock,waits).get("/api/v1/test").length());
        assertEquals(1_000L,(long)waits.get(0));
        Stub date=status(429);date.retryAfter="Tue, 14 Nov 2023 22:13:22 GMT";
        waits.clear();source=new Source(date,status(200));client(source,clock,waits).get("/api/v1/test");
        assertEquals(1_000L,(long)waits.get(0));
        Stub obsolete=status(429);obsolete.retryAfter="Tuesday, 14-Nov-23 22:13:23 GMT";
        waits.clear();source=new Source(obsolete,status(200));client(source,clock,waits).get("/api/v1/test");
        assertEquals(1_000L,(long)waits.get(0));
        Stub invalid=status(429);invalid.retryAfter="invalid";
        waits.clear();source=new Source(invalid,status(200));client(source,clock,waits).get("/api/v1/test");
        assertEquals(250L,(long)waits.get(0));
        Stub huge=status(429);huge.retryAfter="999999999999";
        source=new Source(huge,status(200));
        assertEquals(NetworkFailure.Kind.RATE_LIMIT,failure(client(source,clock,new ArrayList<>()),"GET",null,null).kind);
        assertEquals(1,source.used.size());
    }
    @Test public void permanentAndMalformedResponsesAreNeverRetried() throws Exception{
        for(int status:new int[]{400,401,403,404,500,302}){
            Source source=new Source(status(status),status(200));NetworkFailure error=failure(client(source,new Clock(),new ArrayList<>()),"GET",null,null);
            assertEquals(1,source.used.size());assertEquals(status==302?NetworkFailure.Kind.PROTOCOL:NetworkFailure.Kind.HTTP,error.kind);
        }
        Stub tls=status(200);tls.responseError=new SSLHandshakeException("private server detail");
        Source source=new Source(tls,status(200));
        assertEquals(NetworkFailure.Kind.TLS,failure(client(source,new Clock(),new ArrayList<>()),"GET",null,null).kind);
        assertEquals(1,source.used.size());
        for(int mode=0;mode<6;mode++){
            Stub bad=status(200);
            if(mode==0)bad.body="{".getBytes(StandardCharsets.UTF_8);
            if(mode==1)bad.body=new byte[]{(byte)0xff};
            if(mode==2)bad.type="text/html";
            if(mode==3)bad.length=MAX_PLUS_ONE;
            if(mode==4)bad.length=100;
            if(mode==5)bad.body="{} {}".getBytes(StandardCharsets.UTF_8);
            source=new Source(bad,status(200));
            NetworkFailure error=failure(client(source,new Clock(),new ArrayList<>()),"GET",null,null);
            assertEquals(1,source.used.size());
            assertEquals(mode==3?NetworkFailure.Kind.BODY_LIMIT:NetworkFailure.Kind.PROTOCOL,error.kind);
        }
    }
    private static final long MAX_PLUS_ONE=ApiClient.MAX_BODY_BYTES+1L;
    @Test public void postIsNeverRetriedAnd204And304AreEndpointSpecific() throws Exception{
        Source source=new Source(status(503),status(200));
        assertEquals(503,((ApiClient.ApiException)failure(client(source,new Clock(),new ArrayList<>()),"POST",new JSONObject().put("x",1),null)).status);
        assertEquals(1,source.used.size());
        Stub empty=status(204);source=new Source(empty);
        ApiClient client=client(source,new Clock(),new ArrayList<>());
        assertNull(client.request("POST","/api/v1/auth/logout",null,null,null).body);
        assertEquals(NetworkFailure.Kind.PROTOCOL,failure(client(new Source(status(204)),new Clock(),new ArrayList<>()),"GET",null,null).kind);
        Stub unchanged=status(304);unchanged.etag="tag";
        assertEquals(304,client(new Source(unchanged),new Clock(),new ArrayList<>()).request("GET","/api/v1/test",null,null,"old").status);
        assertEquals(NetworkFailure.Kind.PROTOCOL,failure(client(new Source(status(304)),new Clock(),new ArrayList<>()),"GET",null,null).kind);
        Stub invalidBody=status(304);invalidBody.body="{}".getBytes(StandardCharsets.UTF_8);
        Source invalidSource=new Source(invalidBody);
        try{client(invalidSource,new Clock(),new ArrayList<>()).request("GET","/api/v1/test",null,null,"old");fail();}
        catch(NetworkFailure error){assertEquals(NetworkFailure.Kind.PROTOCOL,error.kind);}
    }
    @Test public void retryDeadlineAndCancellationStopFurtherAttempts() throws Exception{
        Clock firstClock=new Clock();Stub first=status(503);Source source=new Source(first,status(200));
        ApiClient client=new ApiClient("http://example.invalid",source,firstClock,(delay,context)->{
            firstClock.advance(ApiClient.DEADLINE_MILLIS);context.check();
        },()->0.5,scheduler);
        assertEquals(NetworkFailure.Kind.TIMEOUT,failure(client,"GET",null,null).kind);
        assertEquals(1,source.used.size());
        Clock secondClock=new Clock();source=new Source(status(503),status(200));
        ApiClient cancellable=new ApiClient("http://example.invalid",source,secondClock,(delay,context)->{
            context.cancel();context.check();
        },()->0.5,scheduler);
        assertEquals(NetworkFailure.Kind.CANCELLED,failure(cancellable,"GET",null,null).kind);
        assertEquals(1,source.used.size());
    }
    @Test public void transientTimeoutRetriesAtMostThreeAndBadBodiesNeverDo() throws Exception{
        Stub timeout=status(200);timeout.responseError=new SocketTimeoutException("timed out");
        Source source=new Source(timeout,status(503),status(200));
        List<Long> waits=new ArrayList<>();
        assertNotNull(client(source,new Clock(),waits).get("/api/v1/test"));
        assertEquals(3,source.used.size());assertEquals(2,waits.size());
        source=new Source(status(503),status(503),status(503),status(200));
        assertEquals(503,((ApiClient.ApiException)failure(client(source,new Clock(),new ArrayList<>()),"GET",null,null)).status);
        assertEquals(3,source.used.size());
        Stub streamed=status(200);streamed.body=new byte[ApiClient.MAX_BODY_BYTES+1];
        source=new Source(streamed,status(200));
        assertEquals(NetworkFailure.Kind.BODY_LIMIT,failure(client(source,new Clock(),new ArrayList<>()),"GET",null,null).kind);
        assertEquals(1,source.used.size());
    }
    @Test public void connectionAndBlockedReadCloseOnCancellation() throws Exception{
        CountDownLatch reading=new CountDownLatch(1);AtomicReference<Exception> outcome=new AtomicReference<>();
        Stub stub=status(200);
        stub.stream=new InputStream(){
            boolean closed;
            @Override public synchronized int read() throws IOException{
                reading.countDown();while(!closed)try{wait();}catch(InterruptedException ignored){}
                throw new IOException("closed");
            }
            @Override public synchronized void close(){closed=true;notifyAll();}
        };
        RequestContext context=new RequestContext(RequestContext.SYSTEM,5_000);
        ApiClient client=client(new Source(stub),new Clock(),new ArrayList<>());
        Thread worker=new Thread(()->{context.enter();try{client.get("/api/v1/test");}
            catch(Exception error){outcome.set(error);}finally{context.leave();}});
        worker.start();assertTrue(reading.await(1,TimeUnit.SECONDS));
        context.cancel();worker.join(1_000);
        assertFalse(worker.isAlive());assertTrue(outcome.get() instanceof NetworkFailure);
        assertEquals(NetworkFailure.Kind.CANCELLED,((NetworkFailure)outcome.get()).kind);
        assertTrue(stub.disconnects>0);
    }
    @Test public void watchdogStopsAReadThatNeverReachesEndOfBody() throws Exception{
        CountDownLatch reading=new CountDownLatch(1);AtomicReference<Exception> outcome=new AtomicReference<>();
        Stub stub=status(200);
        stub.stream=new InputStream(){
            boolean closed;
            @Override public synchronized int read() throws IOException{
                reading.countDown();while(!closed)try{wait();}catch(InterruptedException ignored){}
                throw new IOException("closed");
            }
            @Override public synchronized void close(){closed=true;notifyAll();}
        };
        RequestContext context=new RequestContext(RequestContext.SYSTEM,100);
        ApiClient client=client(new Source(stub),new Clock(),new ArrayList<>());
        Thread worker=new Thread(()->{context.enter();try{client.get("/api/v1/test");}
            catch(Exception error){outcome.set(error);}finally{context.leave();}});
        worker.start();assertTrue(reading.await(1,TimeUnit.SECONDS));
        scheduler.schedule(context::expire,100,TimeUnit.MILLISECONDS);
        worker.join(1_000);
        assertFalse(worker.isAlive());assertTrue(outcome.get() instanceof NetworkFailure);
        assertEquals(NetworkFailure.Kind.TIMEOUT,((NetworkFailure)outcome.get()).kind);
    }
    @Test public void cancellationClosesBlockedPostOutputWithoutReplay() throws Exception{
        CountDownLatch writing=new CountDownLatch(1);AtomicReference<Exception> outcome=new AtomicReference<>();
        Stub stub=status(200);
        stub.output=new OutputStream(){
            boolean closed;
            @Override public synchronized void write(int value) throws IOException{
                writing.countDown();while(!closed)try{wait();}catch(InterruptedException ignored){}
                throw new IOException("closed");
            }
            @Override public synchronized void close(){closed=true;notifyAll();}
        };
        Source source=new Source(stub,status(200));
        RequestContext context=new RequestContext(RequestContext.SYSTEM,5_000);
        ApiClient client=client(source,new Clock(),new ArrayList<>());
        Thread worker=new Thread(()->{context.enter();try{
            client.request("POST","/api/v1/test",new JSONObject().put("key","value"),null,null);
        }catch(Exception error){outcome.set(error);}finally{context.leave();}});
        worker.start();assertTrue(writing.await(1,TimeUnit.SECONDS));context.cancel();worker.join(1_000);
        assertFalse(worker.isAlive());assertEquals(1,source.used.size());
        assertEquals(NetworkFailure.Kind.CANCELLED,((NetworkFailure)outcome.get()).kind);
    }
    @Test public void saturatedCleanupFallsBackToWorkerFinallyWithoutBlockingCaller() throws Exception{
        CountDownLatch entered=new CountDownLatch(1),gate=new CountDownLatch(1);
        AtomicReference<Exception> outcome=new AtomicReference<>();Stub stub=status(200);
        stub.responseEntered=entered;stub.responseGate=gate;
        RequestContext context=new RequestContext(RequestContext.SYSTEM,2_000,
            task->{throw new RejectedExecutionException("saturated");});
        ApiClient client=client(new Source(stub),new Clock(),new ArrayList<>());
        Thread worker=new Thread(()->{context.enter();try{client.get("/api/v1/test");}
            catch(Exception error){outcome.set(error);}finally{context.leave();}});
        try{
            worker.start();
            assertTrue(entered.await(1,TimeUnit.SECONDS));
            assertTrue(context.cancel());assertTrue(context.needsWorkerCleanup());
            gate.countDown();worker.join(1_000);assertFalse(worker.isAlive());
            assertEquals(NetworkFailure.Kind.CANCELLED,((NetworkFailure)outcome.get()).kind);
        }finally{gate.countDown();}
        assertTrue("disconnects="+stub.disconnects+" cleanupRejected="+context.needsWorkerCleanup(),stub.disconnects>0);
    }
}
