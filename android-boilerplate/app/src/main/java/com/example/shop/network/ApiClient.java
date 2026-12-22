package com.example.shop.network;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.URLEncoder;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Executor;
import java.util.function.DoubleSupplier;
import javax.net.ssl.SSLException;

/** Shared bounded API v1 transport. Repositories validate endpoint-specific JSON. */
public final class ApiClient implements AutoCloseable {
    public static final int MAX_BODY_BYTES=2_000_000;
    public static final long DEADLINE_MILLIS=15_000;
    public interface ConnectionFactory {HttpURLConnection open(URL url) throws IOException;}
    public interface Waiter {void waitMillis(long millis,RequestContext context) throws NetworkFailure;}
    private final String baseUrl;
    private final ConnectionFactory connections;
    private final RequestContext.Clock clock;
    private final Waiter waiter;
    private final DoubleSupplier jitter;
    private final ScheduledExecutorService scheduler;
    private final Executor cleanup;
    private final Runnable beforeOutcome;
    private boolean ownsScheduler;
    public ApiClient(String baseUrl){this(baseUrl,url->(HttpURLConnection)url.openConnection(),RequestContext.SYSTEM,
        (delay,context)->context.await(delay),Math::random,Executors.newSingleThreadScheduledExecutor(r->{
            Thread t=new Thread(r,"shop-network-deadline");t.setDaemon(true);return t;
        }));ownsScheduler=true;}
    public ApiClient(String baseUrl,ScheduledExecutorService scheduler){
        this(baseUrl,url->(HttpURLConnection)url.openConnection(),RequestContext.SYSTEM,(delay,context)->context.await(delay),Math::random,scheduler);
    }
    public ApiClient(String baseUrl,ScheduledExecutorService scheduler,Executor cleanup){
        this(baseUrl,url->(HttpURLConnection)url.openConnection(),RequestContext.SYSTEM,(delay,context)->context.await(delay),Math::random,scheduler,cleanup);
    }
    public ApiClient(String baseUrl,ConnectionFactory connections,RequestContext.Clock clock,Waiter waiter,
        DoubleSupplier jitter,ScheduledExecutorService scheduler){
        this(baseUrl,connections,clock,waiter,jitter,scheduler,null);
    }
    public ApiClient(String baseUrl,ConnectionFactory connections,RequestContext.Clock clock,Waiter waiter,
        DoubleSupplier jitter,ScheduledExecutorService scheduler,Executor cleanup){
        this(baseUrl,connections,clock,waiter,jitter,scheduler,cleanup,()->{});
    }
    ApiClient(String baseUrl,ConnectionFactory connections,RequestContext.Clock clock,Waiter waiter,
        DoubleSupplier jitter,ScheduledExecutorService scheduler,Executor cleanup,Runnable beforeOutcome){
        if(baseUrl==null||!(baseUrl.startsWith("https://")||baseUrl.startsWith("http://")))throw new IllegalArgumentException("Invalid API base URL");
        this.baseUrl=baseUrl.replaceAll("/+$","");this.connections=connections;this.clock=clock;
        this.waiter=waiter;this.jitter=jitter;this.scheduler=scheduler;this.cleanup=cleanup;this.beforeOutcome=beforeOutcome;
    }
    @Override public void close(){if(ownsScheduler)scheduler.shutdownNow();}
    public static String encode(String value){
        try{return URLEncoder.encode(value,"UTF-8");}catch(Exception error){throw new IllegalStateException(error);}
    }
    public String imageUrl(String path){
        return path!=null&&path.matches("/images/[A-Za-z0-9_./-]+")&&!path.contains("..")?baseUrl+path:null;
    }
    public static final class ApiException extends NetworkFailure {
        public final int status;
        public final String retryAfter;
        ApiException(int status,String retryAfter){
            super(status==429?Kind.RATE_LIMIT:Kind.HTTP,"Request failed ("+status+")");
            this.status=status;this.retryAfter=retryAfter;
        }
    }
    public static final class Response {
        public final int status;
        /** Null for endpoint-appropriate 204, conditional 304, and HEAD. */
        public final JSONObject body;
        public final String etag;
        /** Exact decoded UTF-8 response text, before JSONObject can reorder fields. */
        public final String raw,digest,generation,revisionId;
        Response(int status,JSONObject body,String etag,String raw,String digest,String generation,String revisionId){
            this.status=status;this.body=body;this.etag=etag;this.raw=raw;
            this.digest=digest;this.generation=generation;this.revisionId=revisionId;
        }
    }
    public JSONObject get(String path) throws Exception{
        Response response=request("GET",path,null,null,null);
        if(response.body==null)throw new NetworkFailure(NetworkFailure.Kind.PROTOCOL,"Unexpected empty response");
        return response.body;
    }
    public Response request(String method,String path,JSONObject payload,String token,String etag) throws Exception{
        if(path==null||!path.startsWith("/api/v1/")||path.contains("\r")||path.contains("\n")||
            !("GET".equals(method)||"HEAD".equals(method)||"POST".equals(method))||
            payload!=null&&!"POST".equals(method))throw new IllegalArgumentException("Invalid API request");
        RequestContext context=RequestContext.current();boolean owned=context==null;
        ScheduledFuture<?> alarm=null;
        if(owned){context=cleanup==null?new RequestContext(clock,DEADLINE_MILLIS):new RequestContext(clock,DEADLINE_MILLIS,cleanup);context.enter();}
        try{
            if(owned){RequestContext target=context;alarm=scheduler.schedule(target::expire,DEADLINE_MILLIS,TimeUnit.MILLISECONDS);}
            int attempts="GET".equals(method)||"HEAD".equals(method)?3:1;
            for(int attempt=1;attempt<=attempts;attempt++){
                context.check();
                Response response;
                try{response=once(context,method,path,payload,token,etag);}
                catch(ApiException error){
                    if(attempt==attempts||!transientStatus(error.status))throw error;
                    long delay=retryAfterDelay(error.retryAfter,attempt);
                    if(delay<0||delay>=context.remainingMillis())throw error;
                    waiter.waitMillis(delay,context);
                    continue;
                }catch(NetworkFailure error){
                    if(attempt==attempts||!transientFailure(error)||context.remainingMillis()==0)throw error;
                    long delay=backoff(attempt);
                    if(delay>=context.remainingMillis())throw error;
                    waiter.waitMillis(delay,context);
                    continue;
                }
                beforeOutcome.run();
                context.claimOutcome(owned,null);
                return response;
            }
            throw new IllegalStateException("Unreachable retry state");
        }catch(Exception error){
            // The terminal reason wins over platform exceptions or stale status once it was recorded.
            // Active programmer errors are rethrown unchanged.
            context.claimOutcome(owned,error);
            throw error;
        }finally{if(alarm!=null)alarm.cancel(false);if(owned){context.leave();context.finish();}}
    }
    private Response once(RequestContext context,String method,String path,JSONObject payload,String token,String etag) throws Exception{
        HttpURLConnection c=null;
        try{
            c=connections.open(new URL(baseUrl+path));context.connection(c);
            int left=(int)Math.min(Integer.MAX_VALUE,context.remainingMillis());context.check();
            c.setConnectTimeout(Math.max(1,Math.min(8_000,left)));
            c.setReadTimeout(Math.max(1,Math.min(10_000,left)));
            c.setInstanceFollowRedirects(false);c.setRequestMethod(method);
            c.setRequestProperty("Accept","application/json");
            if(token!=null&&!token.isEmpty())c.setRequestProperty("Authorization","Bearer "+token);
            if(etag!=null&&!etag.isEmpty())c.setRequestProperty("If-None-Match",etag);
            if("POST".equals(method)){
                byte[] bytes=payload==null?new byte[0]:payload.toString().getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=utf-8");
                c.setFixedLengthStreamingMode(bytes.length);
                OutputStream out=c.getOutputStream();
                try{context.stream(out);}catch(NetworkFailure error){if(context.needsWorkerCleanup())out.close();throw error;}
                try{out.write(bytes);context.check();}finally{if(context.releaseStream(out))out.close();}
            }
            int status=c.getResponseCode();context.check();
            String responseEtag=c.getHeaderField("ETag");
            String digest=c.getHeaderField("X-Screen-SHA256");
            String generation=c.getHeaderField("X-Screen-Generation");
            String revisionId=c.getHeaderField("X-Screen-Revision-Id");
            if(status<200||status>599)throw new NetworkFailure(NetworkFailure.Kind.PROTOCOL,"Invalid HTTP response");
            if(status==304){
                if(!"GET".equals(method)||etag==null||etag.isEmpty())
                    throw new NetworkFailure(NetworkFailure.Kind.PROTOCOL,"Unexpected conditional response");
                ensureNoBody(context,c);
                return new Response(status,null,responseEtag,null,digest,generation,revisionId);
            }
            if(status==204){
                if(!("POST".equals(method)&&"/api/v1/auth/logout".equals(path))||c.getContentLengthLong()>0)
                    throw new NetworkFailure(NetworkFailure.Kind.PROTOCOL,"Unexpected empty response");
                ensureNoBody(context,c);
                return new Response(status,null,responseEtag,null,digest,generation,revisionId);
            }
            if(status>=300&&status<400)throw new NetworkFailure(NetworkFailure.Kind.PROTOCOL,"Unexpected redirect");
            if(status>=400)throw new ApiException(status,c.getHeaderField("Retry-After"));
            if("HEAD".equals(method))return new Response(status,null,responseEtag,null,digest,generation,revisionId);
            String type=c.getContentType();
            if(type==null||!type.toLowerCase(Locale.US).matches("application/json(?:\\s*;\\s*charset=\\\"?utf-8\\\"?)?\\s*"))
                throw new NetworkFailure(NetworkFailure.Kind.PROTOCOL,"Invalid response content type");
            long length=c.getContentLengthLong();
            if(length>MAX_BODY_BYTES)throw new NetworkFailure(NetworkFailure.Kind.BODY_LIMIT,"Response too large");
            byte[] bytes=read(context,c.getInputStream(),length);
            String raw;
            try{raw=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();}
            catch(CharacterCodingException error){throw new NetworkFailure(NetworkFailure.Kind.PROTOCOL,"Invalid response encoding",error);}
            return new Response(status,StrictJson.object(raw),responseEtag,raw,digest,generation,revisionId);
        }catch(NetworkFailure error){throw error;}
        catch(SSLException error){throw new NetworkFailure(NetworkFailure.Kind.TLS,"Secure connection failed",error);}
        catch(EOFException error){context.check();throw new NetworkFailure(NetworkFailure.Kind.PROTOCOL,"Truncated response",error);}
        catch(SocketTimeoutException error){context.check();throw new NetworkFailure(NetworkFailure.Kind.TIMEOUT,"Request timed out",error);}
        catch(UnknownHostException|ConnectException|NoRouteToHostException error){context.check();throw new NetworkFailure(NetworkFailure.Kind.OFFLINE,"Connection unavailable",error);}
        catch(IOException error){context.check();throw new NetworkFailure(NetworkFailure.Kind.TRANSPORT,"Connection interrupted",error);}
        finally{if(c!=null){
            try{if(context.isActive()||context.needsWorkerCleanup()){InputStream error=c.getErrorStream();if(error!=null)error.close();}}
            catch(IOException|RuntimeException ignored){}
            if(context.releaseConnection(c))try{c.disconnect();}catch(RuntimeException ignored){}
        }}
    }
    private byte[] read(RequestContext context,InputStream input,long declared) throws IOException{
        if(input==null)throw new NetworkFailure(NetworkFailure.Kind.PROTOCOL,"Missing response body");
        try{context.stream(input);}catch(NetworkFailure error){if(context.needsWorkerCleanup())input.close();throw error;}
        try(ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[8192];int count,total=0;
            while((count=input.read(buffer))!=-1){
                context.check();total+=count;
                if(total>MAX_BODY_BYTES)throw new NetworkFailure(NetworkFailure.Kind.BODY_LIMIT,"Response too large");
                out.write(buffer,0,count);
            }
            context.check();
            if(declared>=0&&total!=declared)throw new NetworkFailure(NetworkFailure.Kind.PROTOCOL,"Truncated response");
            return out.toByteArray();
        }finally{if(context.releaseStream(input))input.close();}
    }
    private void ensureNoBody(RequestContext context,HttpURLConnection c) throws IOException{
        InputStream input=c.getInputStream();
        if(input==null)return;
        try{context.stream(input);}catch(NetworkFailure error){if(context.needsWorkerCleanup())input.close();throw error;}
        try{
            if(input.read()!=-1)throw new NetworkFailure(NetworkFailure.Kind.PROTOCOL,"Unexpected response body");
            context.check();
        }finally{if(context.releaseStream(input))input.close();}
    }
    private static boolean transientStatus(int status){return status==408||status==429||status==502||status==503||status==504;}
    private static boolean transientFailure(NetworkFailure error){
        return error.kind==NetworkFailure.Kind.OFFLINE||error.kind==NetworkFailure.Kind.TIMEOUT||error.kind==NetworkFailure.Kind.TRANSPORT;
    }
    private long backoff(int attempt){
        double random=Math.max(0,Math.min(1,jitter.getAsDouble()));
        return Math.min(2_000,Math.round((attempt==1?250:500)*(0.75+0.5*random)));
    }
    private long retryAfterDelay(String value,int attempt){
        if(value==null||value.trim().isEmpty())return backoff(attempt);
        String trimmed=value.trim();long delay;
        try{
            if(trimmed.matches("[0-9]+")){
                long seconds=Long.parseLong(trimmed);
                if(seconds>2)return -1;delay=seconds*1_000;
            }else{
                java.util.Date date=parseHttpDate(trimmed);
                if(date==null)return backoff(attempt);
                delay=Math.max(0,date.getTime()-clock.wallTimeMillis());
            }
        }catch(NumberFormatException error){return -1;}
        return delay>2_000?-1:delay;
    }
    private static java.util.Date parseHttpDate(String text){
        for(String pattern:new String[]{"EEE, dd MMM yyyy HH:mm:ss 'GMT'",
            "EEEE, dd-MMM-yy HH:mm:ss 'GMT'","EEE MMM  d HH:mm:ss yyyy","EEE MMM dd HH:mm:ss yyyy"}){
            SimpleDateFormat format=new SimpleDateFormat(pattern,Locale.US);
            format.setTimeZone(TimeZone.getTimeZone("GMT"));format.setLenient(false);
            ParsePosition position=new ParsePosition(0);
            java.util.Date value=format.parse(text,position);
            if(value!=null&&position.getIndex()==text.length())return value;
        }
        return null;
    }
}
