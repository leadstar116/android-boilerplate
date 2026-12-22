package com.example.shop.update;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ScreenManifestModernTest {
    private static JSONObject vectors() throws Exception {
        return new JSONObject(new String(Files.readAllBytes(Paths.get("server/test/fixtures/screen-manifest-v2-vectors.json")),StandardCharsets.UTF_8));
    }
    @Test public void sharedVectorsMatchExactBytesOnJava() throws Exception {
        JSONObject fixture=vectors();assertEquals("screen-manifest-v2-vectors.v1",fixture.getString("schema"));
        JSONArray valid=fixture.getJSONArray("valid");
        for(int i=0;i<valid.length();i++){
            JSONObject vector=valid.getJSONObject(i);String raw=vector.getString("raw");
            assertEquals(vector.getString("name"),vector.getString("sha256"),RemoteCache.digest(raw));
            assertNotNull(ScreenManifest.parseModern(raw));
        }
        JSONArray invalid=fixture.getJSONArray("invalid");
        for(int i=0;i<invalid.length();i++)try{
            ScreenManifest.parseModern(invalid.getJSONObject(i).getString("raw"));fail(invalid.getJSONObject(i).getString("name"));
        }catch(org.json.JSONException expected){}
    }
    @Test public void unchangedLegacyParserAcceptsActualLegacyRepresentation() throws Exception {
        String raw=new String(Files.readAllBytes(Paths.get("server/config/screens.json")),StandardCharsets.UTF_8);
        assertEquals(2,ScreenManifest.parse(raw).pages.size());
        try{ScreenManifest.parseModern(raw);fail();}catch(org.json.JSONException expected){}
    }
    @Test public void hundredPagesRemainBoundedAndSafeIdsAreExact() throws Exception {
        StringBuilder raw=new StringBuilder("{\"schemaVersion\":2,\"revision\":\"100\",\"pages\":[");
        for(int i=0;i<100;i++){
            if(i>0)raw.append(',');
            raw.append("{\"id\":\"page").append(i).append("\",\"title\":\"Page\",\"blocks\":[]}");
        }
        raw.append("]}");assertEquals(100,ScreenManifest.parseModern(raw.toString()).pages.size());
        assertFalse(ScreenManifest.imagePath("/images/../bad.png"));
        assertFalse(ScreenManifest.imagePath("/images/%2e%2e/bad.png"));
        assertTrue(ScreenManifest.imagePath("/images/category-2.png"));
    }
}
