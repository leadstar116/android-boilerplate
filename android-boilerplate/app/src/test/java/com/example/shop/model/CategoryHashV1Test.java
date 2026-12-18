package com.example.shop.model;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class CategoryHashV1Test {
    private static JSONObject fixture(String relative) throws Exception{
        Path base=Paths.get("").toAbsolutePath();
        for(int i=0;i<6;i++,base=base.getParent()){
            Path file=base.resolve(relative);
            if(Files.isRegularFile(file))return new JSONObject(new String(Files.readAllBytes(file),StandardCharsets.UTF_8));
        }
        throw new IllegalStateException("Fixture missing: "+relative);
    }
    @Test public void originalAuthoritativeVectors() throws Exception{
        JSONObject vectors=fixture("category-hash-v1-vectors.json");
        JSONArray records=vectors.getJSONArray("records");Map<Long,Category> byId=new HashMap<>();
        for(int i=0;i<records.length();i++){
            JSONObject row=records.getJSONObject(i);long id=row.getLong("id");String title=row.getString("title");int order=row.getInt("sortOrder");
            String canonical=row.getString("canonical");
            assertEquals(canonical,CategoryHashV1.recordJson(id,title,order));
            assertArrayEquals(canonical.getBytes(StandardCharsets.UTF_8),CategoryHashV1.recordBytes(id,title,order));
            assertEquals(row.getString("sha256"),CategoryHashV1.recordHash(id,title,order));
            byId.put(id,new Category(id,title,order,row.getString("sha256")));
        }
        JSONArray snapshots=vectors.getJSONArray("snapshots");
        for(int i=0;i<snapshots.length();i++){
            JSONObject expected=snapshots.getJSONObject(i);JSONArray ids=expected.getJSONArray("orderedRecordIds");List<Category> ordered=new ArrayList<>();
            for(int j=0;j<ids.length();j++)ordered.add(byId.get(ids.getLong(j)));
            assertEquals(expected.getString("canonical"),CategoryHashV1.snapshotJson(ordered));
            assertEquals(expected.getString("sha256"),CategoryHashV1.snapshotHash(ordered));
        }
    }
    @Test public void extendedValidAndInvalidResponses() throws Exception{
        JSONObject vectors=fixture("fixtures/category-hash-v1-vectors.json");JSONArray valid=vectors.getJSONArray("valid");
        for(int i=0;i<valid.length();i++){
            JSONObject expected=valid.getJSONObject(i);JSONArray rows=expected.getJSONArray("records");JSONArray bodyRows=new JSONArray();
            for(int j=0;j<rows.length();j++){
                JSONObject row=rows.getJSONObject(j);long id=row.getLong("id");String title=row.getString("title");int order=row.getInt("sortOrder");
                assertEquals(row.getString("canonical"),CategoryHashV1.recordJson(id,title,order));
                assertEquals(row.getString("utf8Hex"),hex(CategoryHashV1.recordBytes(id,title,order)));
                assertEquals(row.getString("hash"),CategoryHashV1.recordHash(id,title,order));
                bodyRows.put(new JSONObject().put("id",id).put("title",title).put("sortOrder",order).put("hash",row.getString("hash")));
            }
            JSONObject body=new JSONObject().put("hash",expected.getString("hash")).put("unchanged",false).put("categories",bodyRows);
            CategorySnapshotValidator.Snapshot snapshot=CategorySnapshotValidator.validate(body,null);
            assertEquals(expected.getString("canonical"),CategoryHashV1.snapshotJson(snapshot.records));
            assertEquals(expected.getString("utf8Hex"),hex(CategoryHashV1.snapshotBytes(snapshot.records)));
            assertEquals(expected.getString("hash"),snapshot.hash);
        }
        JSONArray invalid=vectors.getJSONArray("invalid");
        for(int i=0;i<invalid.length();i++){
            JSONObject item=invalid.getJSONObject(i);
            try{CategorySnapshotValidator.validate(item.getJSONObject("response"),null);fail(item.getString("name"));}
            catch(JSONException expected){}
        }
    }
    @Test public void unchangedRequiresMatchingTrustedHashAndNoPayload() throws Exception{
        String hash=CategoryHashV1.snapshotHash(new ArrayList<>());
        JSONObject body=new JSONObject().put("hash",hash).put("unchanged",true);
        assertTrue(CategorySnapshotValidator.validate(body,hash).unchanged);
        try{CategorySnapshotValidator.validate(body,null);fail();}catch(JSONException expected){}
    }
    private static String hex(byte[] bytes){
        char[] chars="0123456789abcdef".toCharArray(),result=new char[bytes.length*2];
        for(int i=0;i<bytes.length;i++){result[i*2]=chars[(bytes[i]>>4)&15];result[i*2+1]=chars[bytes[i]&15];}
        return new String(result);
    }
}
