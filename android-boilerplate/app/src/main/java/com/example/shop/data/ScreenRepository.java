package com.example.shop.data;

import android.content.Context;
import android.content.SharedPreferences;
import com.example.shop.network.ApiClient;
import com.example.shop.network.RequestContext;
import com.example.shop.update.RemoteCache;
import com.example.shop.update.ScreenManifest;
import java.util.concurrent.atomic.AtomicLong;

/** Negotiated remote pages. Network I/O never holds the cache lock. */
public final class ScreenRepository {
    public static final class UnsupportedUpdate extends Exception {public UnsupportedUpdate(){super("Screen update unsupported");}}
    public static final class ValidationFailure extends Exception {public ValidationFailure(Throwable cause){super("Invalid screen update",cause);}}
    public static final class Reply {
        public final int status;public final String raw,etag,hash,generation,revisionId;
        public Reply(int status,String raw,String etag,String hash,String generation,String revisionId){
            this.status=status;this.raw=raw;this.etag=etag;this.hash=hash;this.generation=generation;this.revisionId=revisionId;
        }
    }
    public interface Fetcher {Reply fetch(String etag) throws Exception;}
    public interface Legacy {String json();String etag();boolean clear();}
    private static final String PATH="/api/v1/screens/v2?capabilities=core-v1";
    private final RemoteCache cache;
    private final Fetcher fetcher;
    private final Legacy legacy;
    private final AtomicLong intent=new AtomicLong();
    private final Object commitGate=new Object();
    public ScreenRepository(Context context,ApiClient api){
        SharedPreferences prefs=context.getSharedPreferences("screens",Context.MODE_PRIVATE);
        cache=new RemoteCache(new RemoteCacheFiles(context));
        fetcher=tag->{
            ApiClient.Response response=api.request("GET",PATH,null,null,tag);
            return new Reply(response.status,response.raw,response.etag,response.digest,response.generation,response.revisionId);
        };
        legacy=new Legacy(){
            public String json(){return prefs.getString("json",null);}
            public String etag(){return prefs.getString("etag",null);}
            public boolean clear(){return prefs.edit().remove("json").remove("etag").commit();}
        };
    }
    public ScreenRepository(RemoteCache cache,Fetcher fetcher,Legacy legacy){
        this.cache=cache;this.fetcher=fetcher;this.legacy=legacy;
    }
    private synchronized void migrateLegacy(){
        if(cache.best()!=null||legacy==null)return;
        try{
            String raw=legacy.json();if(raw==null)return;
            String hash=RemoteCache.digest(raw);
            RemoteCache.Record record=RemoteCache.validated("v1",raw,hash,"\""+hash+"\"",0,0);
            cache.put(record); // verified durable write before removing the old source
            legacy.clear();
        }catch(Exception ignored){/* Invalid source or failed write stays available for later diagnosis/retry. */}
    }
    public ScreenManifest cached(){migrateLegacy();RemoteCache.Record record=cache.best();return record==null?null:record.manifest;}
    private static long positive(String value) throws ValidationFailure {
        if(value==null||!value.matches("[1-9][0-9]{0,18}"))throw new ValidationFailure(null);
        try{long parsed=Long.parseLong(value);if(parsed>0&&parsed<=9007199254740991L)return parsed;}catch(NumberFormatException ignored){}
        throw new ValidationFailure(null);
    }
    private ScreenManifest publish(long mine,RemoteCache.Record candidate) throws Exception {
        synchronized(commitGate){
            RequestContext.checkCurrent();
            if(mine!=intent.get())return cached();
            try{return cache.put(candidate).manifest;}
            catch(RemoteCache.StalePublication older){
                RemoteCache.Record good=cache.modern();if(good!=null&&good.generation>=candidate.generation)return good.manifest;
                throw older;
            }
        }
    }
    public ScreenManifest refresh() throws Exception {
        long mine; synchronized(commitGate){mine=intent.incrementAndGet();}migrateLegacy();
        RemoteCache.Record offered=cache.modern();
        Reply reply;
        try{reply=fetcher.fetch(offered==null?null:offered.etag);}
        catch(ApiClient.ApiException error){if(error.status==406)throw new UnsupportedUpdate();throw error;}
        if(reply.status==304){
            RemoteCache.Record good=cache.modern();
            if(offered!=null&&good!=null&&good.etag.equals(offered.etag)&&reply.etag!=null&&reply.etag.equals(offered.etag)
                &&good.hash.equals(reply.hash)){
                long generation=positive(reply.generation),revisionId=positive(reply.revisionId);
                if(generation==good.generation&&revisionId==good.revisionId)return good.manifest;
                if(generation<good.generation)return good.manifest;
                try{return publish(mine,RemoteCache.validated(ScreenManifest.MODERN_VARIANT,good.raw,good.hash,
                    good.etag,generation,revisionId));}
                catch(IllegalArgumentException invalid){throw new ValidationFailure(invalid);}
            }
            reply=fetcher.fetch(null); // one unconditional recovery, within the same TaskScope budget
        }
        if(reply.status==406)throw new UnsupportedUpdate();
        if(reply.status!=200||reply.raw==null)throw new ValidationFailure(null);
        RemoteCache.Record candidate;
        try{candidate=RemoteCache.validated(ScreenManifest.MODERN_VARIANT,reply.raw,reply.hash,reply.etag,
            positive(reply.generation),positive(reply.revisionId));}
        catch(Exception error){throw new ValidationFailure(error);}
        return publish(mine,candidate);
    }
}
