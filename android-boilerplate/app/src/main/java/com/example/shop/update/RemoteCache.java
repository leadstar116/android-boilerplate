package com.example.shop.update;

import com.example.shop.network.StrictJson;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.json.JSONObject;

/** Two validated slots; old unchecksummed metadata is never trusted for freshness. */
public final class RemoteCache {
    public static final int MAX_RECORD_BYTES=700000;
    private static final long MAX_ID=9007199254740991L;
    public interface Store {byte[] read(int slot) throws Exception;void write(int slot,byte[] bytes) throws Exception;}
    public static final class CorruptSlot extends Exception {public CorruptSlot(){super("Remote cache slot exceeds limit");}}
    public static final class StalePublication extends Exception {public StalePublication(){super("Older screen publication");}}
    public static final class ConflictingPublication extends Exception {public ConflictingPublication(){super("Conflicting screen publication");}}
    public static final class Record {
        public final String variant,raw,hash,etag;
        public final long generation,revisionId;
        public final boolean trustedMetadata;
        public final ScreenManifest manifest;
        private Record(String variant,String raw,String hash,String etag,long generation,long revisionId,
            ScreenManifest manifest,boolean trustedMetadata){
            this.variant=variant;this.raw=raw;this.hash=hash;this.etag=etag;
            this.generation=generation;this.revisionId=revisionId;this.manifest=manifest;this.trustedMetadata=trustedMetadata;
        }
    }
    private final Store store;
    public RemoteCache(Store store){this.store=store;}
    private static String hex(byte[] bytes){
        char[] alphabet="0123456789abcdef".toCharArray(),out=new char[bytes.length*2];
        for(int i=0;i<bytes.length;i++){out[i*2]=alphabet[(bytes[i]>>4)&15];out[i*2+1]=alphabet[bytes[i]&15];}
        return new String(out);
    }
    public static String digest(String raw) throws Exception {
        return hex(MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
    }
    public static Record validated(String variant,String raw,String hash,String etag,long generation,long revisionId) throws Exception {
        if(!("v1".equals(variant)||ScreenManifest.MODERN_VARIANT.equals(variant))||raw==null||
            hash==null||!hash.matches("[0-9a-f]{64}")||!hash.equals(digest(raw))||
            etag==null||!etag.equals("\""+hash+"\"")||generation<0||revisionId<0||
            generation>MAX_ID||revisionId>MAX_ID||
            (ScreenManifest.MODERN_VARIANT.equals(variant)&&(generation<1||revisionId<1)))
            throw new IllegalArgumentException("Invalid remote representation");
        ScreenManifest manifest="v1".equals(variant)?ScreenManifest.parse(raw):ScreenManifest.parseModern(raw);
        return new Record(variant,raw,hash,etag,generation,revisionId,manifest,true);
    }
    private static void field(DataOutputStream out,String value) throws Exception {
        byte[] bytes=value.getBytes(StandardCharsets.UTF_8);out.writeInt(bytes.length);out.write(bytes);
    }
    /** Domain-separated, length-prefixed SHA-256 of all persisted fields. */
    private static String recordHash(String variant,String raw,String hash,String etag,long generation,long revisionId) throws Exception {
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);
        field(out,"shop.remote-cache.v2");field(out,variant);field(out,Long.toString(generation));
        field(out,Long.toString(revisionId));field(out,etag);field(out,hash);field(out,raw);
        out.flush();return hex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
    }
    private static long exact(JSONObject data,String key) throws Exception {
        Object value=data.get(key);if(!(value instanceof Integer||value instanceof Long))throw new IllegalArgumentException("Invalid cache metadata");
        return ((Number)value).longValue();
    }
    private static String string(JSONObject data,String key) throws Exception {
        Object value=data.get(key);if(!(value instanceof String))throw new IllegalArgumentException("Invalid cache metadata");return (String)value;
    }
    private Record decode(byte[] bytes) throws Exception {
        if(bytes==null)return null;if(bytes.length>MAX_RECORD_BYTES)throw new IllegalArgumentException("Remote cache too large");
        String text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        JSONObject data=StrictJson.object(text);
        String variant=string(data,"variant"),raw=string(data,"raw"),hash=string(data,"hash"),etag=string(data,"etag");
        if(data.length()==6&&data.has("generation")&&data.has("revisionId")&&!data.has("formatVersion")){
            // Old six-field records can supply offline content, but never ordering or a conditional ETag.
            exact(data,"generation");exact(data,"revisionId");
            if(!hash.matches("[0-9a-f]{64}")||!hash.equals(digest(raw)))
                throw new IllegalArgumentException("Invalid legacy cache");
            ScreenManifest manifest="v1".equals(variant)?ScreenManifest.parse(raw):
                ScreenManifest.MODERN_VARIANT.equals(variant)?ScreenManifest.parseModern(raw):null;
            if(manifest==null)throw new IllegalArgumentException("Invalid legacy variant");
            return new Record(variant,raw,hash,"\""+hash+"\"",0,0,manifest,false);
        }
        if(data.length()!=8||!data.has("formatVersion")||!data.has("recordHash")||exact(data,"formatVersion")!=2)
            throw new IllegalArgumentException("Invalid cache version");
        long generation=exact(data,"generation"),revisionId=exact(data,"revisionId");
        if(!string(data,"recordHash").equals(recordHash(variant,raw,hash,etag,generation,revisionId)))
            throw new IllegalArgumentException("Cache metadata checksum mismatch");
        return validated(variant,raw,hash,etag,generation,revisionId);
    }
    private Record slot(int index){try{return decode(store.read(index));}catch(Exception invalid){return null;}}
    private Record strictSlot(int index) throws Exception {
        byte[] bytes;try{bytes=store.read(index);}catch(CorruptSlot corrupt){return null;}
        try{return decode(bytes);}catch(Exception invalid){return null;}
    }
    private static Record newer(Record a,Record b,String variant,boolean trusted){
        if(a==null||!variant.equals(a.variant)||a.trustedMetadata!=trusted)a=null;
        if(b==null||!variant.equals(b.variant)||b.trustedMetadata!=trusted)b=null;
        if(a==null)return b;if(b==null)return a;return a.generation>=b.generation?a:b;
    }
    public synchronized Record modern(){return newer(slot(0),slot(1),ScreenManifest.MODERN_VARIANT,true);}
    public synchronized Record best(){
        Record a=slot(0),b=slot(1),found=newer(a,b,ScreenManifest.MODERN_VARIANT,true);
        if(found!=null)return found;
        found=newer(a,b,ScreenManifest.MODERN_VARIANT,false);if(found!=null)return found;
        found=newer(a,b,"v1",true);return found!=null?found:newer(a,b,"v1",false);
    }
    public synchronized Record put(Record candidate) throws Exception {
        Record a=strictSlot(0),b=strictSlot(1),current=newer(a,b,candidate.variant,true);
        if(current!=null&&candidate.generation<=current.generation){
            if(candidate.generation<current.generation)throw new StalePublication();
            if(candidate.revisionId==current.revisionId&&candidate.hash.equals(current.hash)&&
                candidate.etag.equals(current.etag)&&candidate.raw.equals(current.raw))return current;
            throw new ConflictingPublication();
        }
        int target;
        if(a==null)target=0;else if(b==null)target=1;
        else if(a.variant.equals("v1")&&!b.variant.equals("v1"))target=0;
        else if(b.variant.equals("v1")&&!a.variant.equals("v1"))target=1;
        else if(!a.trustedMetadata&&b.trustedMetadata)target=0;
        else if(!b.trustedMetadata&&a.trustedMetadata)target=1;
        else target=a.generation<=b.generation?0:1;
        JSONObject data=new JSONObject().put("formatVersion",2).put("variant",candidate.variant).put("raw",candidate.raw)
            .put("hash",candidate.hash).put("etag",candidate.etag).put("generation",candidate.generation)
            .put("revisionId",candidate.revisionId).put("recordHash",recordHash(candidate.variant,candidate.raw,
                candidate.hash,candidate.etag,candidate.generation,candidate.revisionId));
        byte[] bytes=data.toString().getBytes(StandardCharsets.UTF_8);
        if(bytes.length>MAX_RECORD_BYTES)throw new IllegalArgumentException("Remote cache too large");
        store.write(target,bytes);
        Record verified=decode(store.read(target));
        if(verified==null||!verified.trustedMetadata||!verified.hash.equals(candidate.hash)||
            !verified.raw.equals(candidate.raw)||verified.generation!=candidate.generation||
            verified.revisionId!=candidate.revisionId||!verified.variant.equals(candidate.variant))
            throw new IllegalStateException("Remote cache readback failed");
        return verified;
    }
}
