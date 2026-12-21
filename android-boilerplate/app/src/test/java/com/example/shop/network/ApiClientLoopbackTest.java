package com.example.shop.network;

import com.sun.net.httpserver.HttpServer;
import org.json.JSONObject;
import org.json.JSONArray;
import com.example.shop.model.CategorySnapshotValidator;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

/** Real local HttpURLConnection traffic; never reaches a production endpoint. */
public final class ApiClientLoopbackTest {
    private HttpServer server;private ApiClient client;
    @Before public void start() throws Exception{
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        client=new ApiClient("http://127.0.0.1:"+server.getAddress().getPort());
    }
    @After public void stop(){if(server!=null)server.stop(0);if(client!=null)client.close();}
    private static void respond(com.sun.net.httpserver.HttpExchange exchange,int status,String body) throws IOException{
        byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type","application/json; charset=utf-8");
        if(status==204||status==304){exchange.sendResponseHeaders(status,-1);exchange.close();return;}
        exchange.sendResponseHeaders(status,bytes.length);
        try(java.io.OutputStream out=exchange.getResponseBody()){out.write(bytes);}
    }
    @Test public void getRetriesReal503AndKeepsConditionalAndBearerHeaders() throws Exception{
        AtomicInteger calls=new AtomicInteger();
        server.createContext("/api/v1/test",exchange->{
            assertEquals("Bearer test-token",exchange.getRequestHeaders().getFirst("Authorization"));
            assertEquals("old",exchange.getRequestHeaders().getFirst("If-None-Match"));
            if(calls.incrementAndGet()==1)respond(exchange,503,"{\"error\":\"retry\"}");
            else {exchange.getResponseHeaders().set("ETag","new");respond(exchange,200,"{\"ok\":true}");}
        });server.start();
        ApiClient.Response result=client.request("GET","/api/v1/test",null,"test-token","old");
        assertEquals(2,calls.get());assertTrue(result.body.getBoolean("ok"));assertEquals("new",result.etag);
    }
    @Test public void actual204AndConditional304HaveNoInventedJson() throws Exception{
        server.createContext("/api/v1/auth/logout",exchange->respond(exchange,204,""));
        server.createContext("/api/v1/screens",exchange->respond(exchange,304,""));server.start();
        assertNull(client.request("POST","/api/v1/auth/logout",null,"token",null).body);
        assertNull(client.request("GET","/api/v1/screens",null,null,"old").body);
    }
    @Test public void post503IsNotReplayedAfterTransmission() throws Exception{
        AtomicInteger calls=new AtomicInteger();
        server.createContext("/api/v1/auth/login",exchange->{calls.incrementAndGet();
            exchange.getRequestBody().readAllBytes();respond(exchange,503,"{\"error\":\"unavailable\"}");
        });server.start();
        try{client.request("POST","/api/v1/auth/login",new JSONObject().put("email","x"),null,null);fail();}
        catch(ApiClient.ApiException error){assertEquals(503,error.status);}
        assertEquals(1,calls.get());
    }
    @Test public void authoritativeCategoryFixtureSurvivesRealHttpAndJavaValidation() throws Exception{
        Path base=Paths.get("").toAbsolutePath(),fixture=null;
        for(int i=0;i<6;i++,base=base.getParent()){
            if(base==null)break;
            Path candidate=base.resolve("category-hash-v1-vectors.json");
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
        server.createContext("/api/v1/categories",exchange->respond(exchange,200,payload));server.start();
        assertEquals(7,CategorySnapshotValidator.validate(client.get("/api/v1/categories"),null).records.size());
    }
    @Test public void slowTrickleCannotOutrunTotalDeadline() throws Exception{
        CountDownLatch sentFirst=new CountDownLatch(1);
        server.createContext("/api/v1/trickle",exchange->{
            exchange.getResponseHeaders().set("Content-Type","application/json");
            exchange.sendResponseHeaders(200,0);
            try(java.io.OutputStream out=exchange.getResponseBody()){
                out.write('{');out.flush();sentFirst.countDown();
                try{Thread.sleep(1_000);}catch(InterruptedException ignored){Thread.currentThread().interrupt();}
                out.write('}');
            }catch(IOException ignored){}
        });server.start();
        ScheduledExecutorService watchdog=Executors.newSingleThreadScheduledExecutor();
        RequestContext context=new RequestContext(RequestContext.SYSTEM,150);
        AtomicReference<Exception> failure=new AtomicReference<>();
        Thread worker=new Thread(()->{context.enter();try{client.get("/api/v1/trickle");}
            catch(Exception error){failure.set(error);}finally{context.leave();}});
        try{
            worker.start();assertTrue(sentFirst.await(1,TimeUnit.SECONDS));
            watchdog.schedule(context::expire,150,TimeUnit.MILLISECONDS);
            worker.join(1_000);assertFalse(worker.isAlive());
            assertTrue(failure.get() instanceof NetworkFailure);
            assertEquals(NetworkFailure.Kind.TIMEOUT,((NetworkFailure)failure.get()).kind);
        }finally{context.cancel();watchdog.shutdownNow();}
    }
}
