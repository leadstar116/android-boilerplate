package com.example.shop.data;

import com.example.shop.model.Category;
import com.example.shop.model.CategoryHashV1;
import com.example.shop.model.CategorySnapshotValidator;
import org.json.JSONArray;
import org.json.JSONObject;
import com.example.shop.network.RequestContext;
import com.example.shop.network.NetworkFailure;
import org.junit.Test;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;

public class CategorySynchronizerTest {
    private static Category category(long id,String title,int order){return new Category(id,title,order,CategoryHashV1.recordHash(id,title,order));}
    private static JSONObject full(List<Category> rows) throws Exception{
        JSONArray array=new JSONArray();
        for(Category row:rows)array.put(new JSONObject().put("id",row.id).put("title",row.title).put("sortOrder",row.sortOrder).put("hash",row.hash));
        return new JSONObject().put("hash",CategoryHashV1.snapshotHash(rows)).put("unchanged",false).put("categories",array);
    }
    private static final class Cache implements CategorySynchronizer.Cache {
        List<Category> rows=new ArrayList<>();String hash;int merges,reads;boolean corruptAfterFirstRead;
        public String trustedHash(){reads++;return corruptAfterFirstRead&&reads>1?null:hash;}
        public List<Category> list(){return new ArrayList<>(rows);}
        public void merge(CategorySnapshotValidator.Snapshot snapshot){merges++;rows=new ArrayList<>(snapshot.records);hash=snapshot.hash;}
    }
    @Test public void unchangedVerifiedCachePerformsNoMerge() throws Exception{
        Category row=category(1,"Home",0);Cache cache=new Cache();cache.rows.add(row);cache.hash=CategoryHashV1.snapshotHash(cache.rows);
        List<String> paths=new ArrayList<>();
        CategorySynchronizer sync=new CategorySynchronizer(path->{paths.add(path);return new JSONObject().put("hash",cache.hash).put("unchanged",true);},cache);
        assertEquals(1,sync.refresh().size());assertEquals(0,cache.merges);
        assertTrue(paths.get(0).contains("?hash="));
    }
    @Test public void staleLocalHashTriggersExactlyOneUnconditionalRepair() throws Exception{
        Category row=category(1,"New",0);Cache cache=new Cache();cache.hash=CategoryHashV1.snapshotHash(Collections.singletonList(row));cache.corruptAfterFirstRead=true;
        List<String> paths=new ArrayList<>();
        CategorySynchronizer sync=new CategorySynchronizer(path->{
            paths.add(path);
            if(paths.size()==1)return new JSONObject().put("hash",cache.hash).put("unchanged",true);
            return full(Collections.singletonList(row));
        },cache);
        assertEquals("New",sync.refresh().get(0).title);
        assertEquals(2,paths.size());assertEquals("/api/v1/categories",paths.get(1));assertEquals(1,cache.merges);
    }
    @Test public void invalidLocalStartsUnconditionalAndVerifiedEmptyCanDelete() throws Exception{
        Cache cache=new Cache();cache.rows.add(category(1,"Old",0));cache.hash=null;
        List<String> paths=new ArrayList<>();
        CategorySynchronizer sync=new CategorySynchronizer(path->{paths.add(path);return full(Collections.emptyList());},cache);
        assertTrue(sync.refresh().isEmpty());assertEquals(Collections.singletonList("/api/v1/categories"),paths);assertEquals(1,cache.merges);
    }
    @Test public void rejectedPayloadAndNetworkFailureLeaveCachedRowsUntouched() throws Exception{
        Cache cache=new Cache();Category saved=category(1,"Saved",0);cache.rows.add(saved);
        String old=CategoryHashV1.snapshotHash(cache.rows);cache.hash=old;
        CategorySynchronizer bad=new CategorySynchronizer(path->new JSONObject().put("hash",old).put("unchanged",false),cache);
        try{bad.refresh();fail();}catch(org.json.JSONException expected){}
        assertEquals(0,cache.merges);assertEquals(old,cache.hash);assertEquals(saved.title,cache.list().get(0).title);
        CategorySynchronizer offline=new CategorySynchronizer(path->{throw new IOException("offline");},cache);
        try{offline.refresh();fail();}catch(IOException expected){}
        assertEquals(0,cache.merges);
    }
    @Test public void unchangedWithoutTrustedMarkerIsRejected() throws Exception{
        Cache cache=new Cache();String empty=CategoryHashV1.snapshotHash(Collections.emptyList());
        CategorySynchronizer sync=new CategorySynchronizer(path->new JSONObject().put("hash",empty).put("unchanged",true),cache);
        try{sync.refresh();fail();}catch(org.json.JSONException expected){}
        assertEquals(0,cache.merges);
    }
    @Test public void cancelledResponseCannotStartCacheMerge() throws Exception{
        Cache cache=new Cache();Category old=category(1,"Saved",0);cache.rows.add(old);
        RequestContext context=new RequestContext(RequestContext.SYSTEM,2_000);
        CategorySynchronizer sync=new CategorySynchronizer(path->{
            context.cancel();return full(Collections.singletonList(category(2,"Fresh",1)));
        },cache);
        context.enter();
        try{sync.refresh();fail();}catch(NetworkFailure error){assertEquals(NetworkFailure.Kind.CANCELLED,error.kind);}
        finally{context.leave();}
        assertEquals(0,cache.merges);assertEquals("Saved",cache.list().get(0).title);
    }
}
