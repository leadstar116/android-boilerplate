package com.example.shop.update;

import com.example.shop.network.StrictJson;
import java.nio.charset.StandardCharsets;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.security.MessageDigest;
import java.util.Locale;
import org.json.JSONObject;

/** Two independently atomic, validated representations. A failed write leaves the other slot intact. */
public final class RemoteCache {
    public interface Store {byte[] read(int slot) throws Exception;void write(int slot,byte[] bytes) throws Exception;}
    public static final class Record {
        public final String variant,raw,hash,etag;
        public final long generation,revisionId;
        public final ScreenManifest manifest;
        private Record(String variant,String raw,String hash,String etag,long generation,long revisionId,ScreenManifest manifest){
            this.variant=variant;this.raw=raw;this.hash=hash;this.etag=etag;
            this.generation=generation;this.revisionId=revisionId;this.manifest=manifest;
        }
    }
    private final Store store;
    public RemoteCache(Store store){this.store=store;}
    public static String digest(String raw) throws Exception {
        byte[] bytes=MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
        StringBuilder result=new StringBuilder(64);for(byte value:bytes)result.append(String.format(Locale.US,"%02x",value&255));return result.toString();
    }
    public static Record validated(String variant,String raw,String hash,String etag,long generation,long revisionId) throws Exception {
        if(!("v1".equals(variant)||ScreenManifest.MODERN_VARIANT.equals(variant))||raw==null||
            hash==null||!hash.matches("[0-9a-f]{64}")||!hash.equals(digest(raw))||
            etag==null||!etag.equals("\""+hash+"\"")||generation<0||revisionId<0||
            generation>9007199254740991L||revisionId>9007199254740991L||
            (ScreenManifest.MODERN_VARIANT.equals(variant)&&(generation<1||revisionId<1)))
            throw new IllegalArgumentException("Invalid remote representation");
        ScreenManifest manifest="v1".equals(variant)?ScreenManifest.parse(raw):ScreenManifest.parseModern(raw);
        return new Record(variant,raw,hash,etag,generation,revisionId,manifest);
    }
    private static long exact(JSONObject object,String key) throws Exception {
        Object raw=object.get(key);if(!(raw instanceof Integer||raw instanceof Long))throw new IllegalArgumentException("Invalid cache metadata");
        return ((Number)raw).longValue();
    }
    private Record decode(byte[] bytes) throws Exception {
        if(bytes==null)return null;
        if(bytes.length>700000)throw new IllegalArgumentException("Remote cache too large");
        String text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        JSONObject data=StrictJson.object(text);
        if(data.length()!=6||!data.has("variant")||!data.has("raw")||!data.has("hash")||!data.has("etag")||
            !data.has("generation")||!data.has("revisionId"))throw new IllegalArgumentException("Invalid cache record");
        for(String name:new String[]{"variant","raw","hash","etag"})if(!(data.get(name) instanceof String))
            throw new IllegalArgumentException("Invalid cache metadata");
        return validated((String)data.get("variant"),(String)data.get("raw"),(String)data.get("hash"),
            (String)data.get("etag"),exact(data,"generation"),exact(data,"revisionId"));
    }
    private Record slot(int number){try{return decode(store.read(number));}catch(Exception ignored){return null;}}
    public synchronized Record modern(){Record a=slot(0),b=slot(1);return newer(a,b,ScreenManifest.MODERN_VARIANT);}
    public synchronized Record best(){
        Record a=slot(0),b=slot(1),modern=newer(a,b,ScreenManifest.MODERN_VARIANT);
        return modern!=null?modern:newer(a,b,"v1");
    }
    private static Record newer(Record a,Record b,String variant){
        if(a==null||!variant.equals(a.variant))return b!=null&&variant.equals(b.variant)?b:null;
        if(b==null||!variant.equals(b.variant))return a;
        return a.generation>=b.generation?a:b;
    }
    public synchronized Record put(Record candidate) throws Exception {
        Record a=slot(0),b=slot(1),current=newer(a,b,candidate.variant);
        if(current!=null&&candidate.generation<=current.generation){
            if(candidate.generation==current.generation&&candidate.hash.equals(current.hash))return current;
            throw new IllegalStateException("Older remote publication");
        }
        int target;
        if(a==null)target=0;else if(b==null)target=1;
        else if(a.variant.equals("v1")&&!b.variant.equals("v1"))target=0;
        else if(b.variant.equals("v1")&&!a.variant.equals("v1"))target=1;
        else target=a.generation<=b.generation?0:1;
        JSONObject data=new JSONObject().put("variant",candidate.variant).put("raw",candidate.raw)
            .put("hash",candidate.hash).put("etag",candidate.etag)
            .put("generation",candidate.generation).put("revisionId",candidate.revisionId);
        byte[] bytes=data.toString().getBytes(StandardCharsets.UTF_8);
        if(bytes.length>700000)throw new IllegalArgumentException("Remote cache too large");
        store.write(target,bytes);
        Record verified=decode(store.read(target));
        if(verified==null||!verified.hash.equals(candidate.hash)||verified.generation!=candidate.generation)
            throw new IllegalStateException("Remote cache readback failed");
        return verified;
    }
}
