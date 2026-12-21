package com.example.shop.network;

import com.example.shop.model.CategorySnapshotValidator;
import com.example.shop.model.Product;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/** Actual loopback HTTP traffic with a Gradle-compatible test-only socket server. */
public final class ApiClientLoopbackTest {
    private LoopbackServer server;private ApiClient client;
    @Before public void start() throws Exception{
        server=new LoopbackServer();client=new ApiClient("http://127.0.0.1:"+server.port());
    }
    @After public void stop() throws Exception{client.close();server.close();}
    private static void response(OutputStream out,int status,String body) throws Exception{LoopbackServer.respond(out,status,body,null);}
    private static NetworkFailure failed(ApiClient client,String method,String path,JSONObject body,String tag) throws Exception{
        try{client.request(method,path,body,null,tag);fail("Expected transport failure");return null;}
        catch(NetworkFailure error){return error;}
    }
    @Test public void getRetriesReal503AndKeepsConditionalAndBearerHeaders() throws Exception{
        AtomicInteger calls=new AtomicInteger();
        server.route("/api/v1/test",(request,out)->{
            assertEquals("Bearer test-token",request.header("Authorization"));
            assertEquals("old",request.header("If-None-Match"));
            if(calls.incrementAndGet()==1)response(out,503,"{\"error\":\"retry\"}");
            else LoopbackServer.respond(out,200,"{\"ok\":true}",java.util.Collections.singletonMap("ETag","new"));
        });
        ApiClient.Response result=client.request("GET","/api/v1/test",null,"test-token","old");
        assertEquals(2,calls.get());assertTrue(result.body.getBoolean("ok"));assertEquals("new",result.etag);
    }
    @Test public void actual204AndConditional304HaveNoInventedJson() throws Exception{
        AtomicInteger logout=new AtomicInteger(),screens=new AtomicInteger();
        server.route("/api/v1/auth/logout",(request,out)->{logout.incrementAndGet();response(out,204,"");});
        server.route("/api/v1/screens",(request,out)->{screens.incrementAndGet();response(out,304,"");});
        assertNull(client.request("POST","/api/v1/auth/logout",null,"token",null).body);
        assertNull(client.request("GET","/api/v1/screens",null,null,"old").body);
        assertEquals(1,logout.get());assertEquals(1,screens.get());
    }
    @Test public void post503IsNotReplayedAfterTransmission() throws Exception{
        AtomicInteger calls=new AtomicInteger();
        server.route("/api/v1/auth/login",(request,out)->{calls.incrementAndGet();response(out,503,"{\"error\":\"unavailable\"}");});
        try{client.request("POST","/api/v1/auth/login",new JSONObject().put("email","x"),null,null);fail();}
        catch(ApiClient.ApiException error){assertEquals(503,error.status);}
        assertEquals(1,calls.get());
    }
    @Test public void authoritativeCategoryFixtureSurvivesRealHttpAndJavaValidation() throws Exception{
        Path base=Paths.get("").toAbsolutePath(),fixture=null;
        for(int i=0;i<6;i++,base=base.getParent()){
            if(base==null)break;Path candidate=base.resolve("category-hash-v1-vectors.json");
            if(Files.isRegularFile(candidate)){fixture=candidate;break;}
        }
        assertNotNull(fixture);
        JSONObject vectors=new JSONObject(new String(Files.readAllBytes(fixture),StandardCharsets.UTF_8));
        Map<Long,JSONObject> records=new HashMap<>();JSONArray original=vectors.getJSONArray("records");
        for(int i=0;i<original.length();i++){
            JSONObject row=original.getJSONObject(i);
            records.put(row.getLong("id"),new JSONObject().put("id",row.getLong("id"))
                .put("title",row.getString("title")).put("sortOrder",row.getInt("sortOrder"))
                .put("hash",row.getString("sha256")));
        }
        JSONObject expected=vectors.getJSONArray("snapshots").getJSONObject(2);
        JSONArray ids=expected.getJSONArray("orderedRecordIds"),ordered=new JSONArray();
        for(int i=0;i<ids.length();i++)ordered.put(records.get(ids.getLong(i)));
        String payload=new JSONObject().put("hash",expected.getString("sha256"))
            .put("unchanged",false).put("categories",ordered).toString();
        AtomicInteger calls=new AtomicInteger();
        server.route("/api/v1/categories",(request,out)->{calls.incrementAndGet();response(out,200,payload);});
        assertEquals(7,CategorySnapshotValidator.validate(client.get("/api/v1/categories"),null).records.size());
        assertEquals(1,calls.get());
    }
    @Test public void slowTrickleCannotOutrunTotalDeadline() throws Exception{
        CountDownLatch sentFirst=new CountDownLatch(1),release=new CountDownLatch(1);
        server.route("/api/v1/trickle",(request,out)->{
            out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nConnection: close\r\n\r\n{".getBytes(StandardCharsets.US_ASCII));
            out.flush();sentFirst.countDown();release.await(2,TimeUnit.SECONDS);
            try{out.write('}');out.flush();}catch(Exception ignored){}
        });
        RequestContext context=new RequestContext(RequestContext.SYSTEM,150);
        AtomicReference<Exception> failure=new AtomicReference<>();
        Thread worker=new Thread(()->{context.enter();try{client.get("/api/v1/trickle");}
            catch(Exception error){failure.set(error);}finally{context.leave();}});
        try{
            worker.start();assertTrue(sentFirst.await(1,TimeUnit.SECONDS));context.expire();
            worker.join(1_000);assertFalse(worker.isAlive());
            assertTrue(failure.get() instanceof NetworkFailure);
            assertEquals(NetworkFailure.Kind.TIMEOUT,((NetworkFailure)failure.get()).kind);
        }finally{release.countDown();context.cancel();}
    }
    @Test public void malformedWireJsonIsProtocolAndNeverRetried() throws Exception{
        String[] malformed={"{'ok':true}","{ok:true}","{\"ok\":true,}","{\"ok\":true}\0YES",
            "{\"v\":01}","{\"x\":1,\"x\":2}","{\"x\":\"\\q\"}","{\"x\":\"\u0001\"}",
            "[]","{} false","{\"x\":\"\\uD800\"}","{\"x\":.5}"};
        AtomicInteger count=new AtomicInteger();
        server.route("/api/v1/bad",(request,out)->{count.incrementAndGet();response(out,200,malformed[count.get()-1]);});
        for(String ignored:malformed)assertEquals(NetworkFailure.Kind.PROTOCOL,failed(client,"GET","/api/v1/bad",null,null).kind);
        assertEquals(malformed.length,count.get());
        server.route("/api/v1/utf8",(request,out)->LoopbackServer.respond(out,200,new byte[]{(byte)0xff},null));
        assertEquals(NetworkFailure.Kind.PROTOCOL,failed(client,"GET","/api/v1/utf8",null,null).kind);
    }
    @Test public void validUnicodeEscapesAndNestedObjectsSurvive() throws Exception{
        server.route("/api/v1/valid",(request,out)->response(out,200,"{\"name\":\"\\uD83D\\uDE80\\n\",\"array\":[0,-2,1.25e2,true,null,{\"a\":1}]}"));
        JSONObject result=client.get("/api/v1/valid");
        assertEquals("🚀\n",result.getString("name"));assertEquals(6,result.getJSONArray("array").length());
    }
    @Test public void normalProductPageAndDetailRemainUsable() throws Exception{
        String product="{\"id\":1,\"categoryId\":2,\"priceCents\":399,\"title\":\"Lamp\",\"category\":\"Home\",\"description\":\"Desk\",\"imagePath\":\"/images/lamp.png\"}";
        server.route("/api/v1/products",(request,out)->response(out,200,"{\"items\":["+product+"],\"nextCursor\":null}"));
        server.route("/api/v1/products/1",(request,out)->response(out,200,product));
        JSONObject page=client.get("/api/v1/products?limit=20");
        assertEquals(1,page.getJSONArray("items").length());
        assertEquals(399,Product.fromJson(page.getJSONArray("items").getJSONObject(0)).priceCents);
        assertEquals("Lamp",Product.fromJson(client.get("/api/v1/products/1")).title);
    }
    @Test public void ambiguousEofNeverReplaysAnyPostIncludingEmptyLogout() throws Exception{
        for(String endpoint:new String[]{"register","login","logout"}){
            AtomicInteger count=new AtomicInteger();String path="/api/v1/auth/"+endpoint;
            server.route(path,(request,out)->{
                assertEquals("POST",request.method);count.incrementAndGet();
                assertEquals("logout".equals(endpoint)?0:7,request.body.length);
            });
            JSONObject body="logout".equals(endpoint)?null:new JSONObject().put("x",1);
            try{client.request("POST",path,body,"secret",null);fail();}catch(NetworkFailure expected){}
            assertEquals(endpoint,1,count.get());
        }
    }
    @Test public void conditional304RepresentationLengthIsAllowedButUnconditionalIsNot() throws Exception{
        AtomicInteger count=new AtomicInteger();
        server.route("/api/v1/screens",(request,out)->{
            count.incrementAndGet();
            out.write("HTTP/1.1 304 Not Modified\r\nContent-Length: 123\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));out.flush();
        });
        assertEquals(304,client.request("GET","/api/v1/screens",null,null,"old").status);
        assertEquals(NetworkFailure.Kind.PROTOCOL,failed(client,"GET","/api/v1/screens",null,null).kind);
        assertEquals(2,count.get());
    }
    @Test public void realSlowBodyCancellationReturnsPromptlyAndWorkerEnds() throws Exception{
        CountDownLatch received=new CountDownLatch(1),release=new CountDownLatch(1);
        server.route("/api/v1/slow",(request,out)->{
            out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nConnection: close\r\n\r\n{".getBytes(StandardCharsets.US_ASCII));
            out.flush();received.countDown();release.await(2,TimeUnit.SECONDS);
        });
        RequestContext context=new RequestContext(RequestContext.SYSTEM,5_000);
        AtomicReference<Exception> outcome=new AtomicReference<>();
        Thread worker=new Thread(()->{context.enter();try{client.get("/api/v1/slow");}
            catch(Exception error){outcome.set(error);}finally{context.leave();}});
        try{
            worker.start();assertTrue(received.await(1,TimeUnit.SECONDS));
            Thread ui=new Thread(context::cancel);ui.start();ui.join(300);
            assertFalse("Caller blocked in physical close",ui.isAlive());
            release.countDown();worker.join(2_000);assertFalse(worker.isAlive());
            assertTrue(outcome.get() instanceof NetworkFailure);
            assertEquals(NetworkFailure.Kind.CANCELLED,((NetworkFailure)outcome.get()).kind);
        }finally{context.cancel();release.countDown();}
    }
    @Test public void ambiguousPostDeadlineTransmitsOnlyOnce() throws Exception{
        AtomicInteger count=new AtomicInteger();CountDownLatch received=new CountDownLatch(1),release=new CountDownLatch(1);
        server.route("/api/v1/auth/logout",(request,out)->{
            count.incrementAndGet();received.countDown();release.await(2,TimeUnit.SECONDS);
        });
        RequestContext context=new RequestContext(RequestContext.SYSTEM,150);
        AtomicReference<Exception> outcome=new AtomicReference<>();
        Thread worker=new Thread(()->{context.enter();try{client.request("POST","/api/v1/auth/logout",null,"token",null);}
            catch(Exception error){outcome.set(error);}finally{context.leave();}});
        try{
            worker.start();assertTrue(received.await(1,TimeUnit.SECONDS));context.expire();
            release.countDown();worker.join(2_000);assertFalse(worker.isAlive());
            assertEquals(1,count.get());assertEquals(NetworkFailure.Kind.TIMEOUT,((NetworkFailure)outcome.get()).kind);
        }finally{context.cancel();release.countDown();}
    }
    @Test public void twoHundredSlowTrickleExpiriesAreAlwaysTypedTimeouts() throws Exception{
        for(int iteration=0;iteration<200;iteration++){
            try(LoopbackServer wire=new LoopbackServer();ApiClient transport=new ApiClient("http://127.0.0.1:"+wire.port())){
                CountDownLatch firstByte=new CountDownLatch(1),release=new CountDownLatch(1);
                AtomicInteger received=new AtomicInteger();AtomicReference<Exception> outcome=new AtomicReference<>();
                wire.route("/api/v1/trickle",(request,out)->{
                    received.incrementAndGet();
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nConnection: close\r\n\r\n{".getBytes(StandardCharsets.US_ASCII));
                    out.flush();firstByte.countDown();release.await(2,TimeUnit.SECONDS);
                });
                RequestContext context=new RequestContext(RequestContext.SYSTEM,5_000);
                Thread worker=new Thread(()->{context.enter();try{transport.get("/api/v1/trickle");}
                    catch(Exception error){outcome.set(error);}finally{context.leave();}});
                try{
                    worker.start();assertTrue("iteration "+iteration,firstByte.await(1,TimeUnit.SECONDS));
                    assertTrue(context.expire());worker.join(1_000);
                    assertFalse("blocked worker iteration "+iteration,worker.isAlive());
                    assertTrue("iteration "+iteration+" outcome "+outcome.get(),outcome.get() instanceof NetworkFailure);
                    assertEquals("iteration "+iteration,NetworkFailure.Kind.TIMEOUT,((NetworkFailure)outcome.get()).kind);
                    assertEquals("iteration "+iteration,1,received.get());
                }finally{release.countDown();context.cancel();worker.join(2_000);}
            }
        }
    }
}
