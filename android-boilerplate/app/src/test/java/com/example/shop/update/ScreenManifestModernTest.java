package com.example.shop.update;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import com.example.shop.update.legacy.LegacyScreenManifest;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class ScreenManifestModernTest {
    private static JSONObject vectors() throws Exception {
        return new JSONObject(new String(Files.readAllBytes(FixturePaths.find("server/test/fixtures/screen-manifest-v2-vectors.json")),StandardCharsets.UTF_8));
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
        byte[] bom=hex(fixture.getString("invalidBomHex"));
        try{ScreenManifest.parseModern(new String(bom,StandardCharsets.UTF_8));fail("BOM");}
        catch(org.json.JSONException expected){}
        try{StandardCharsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .decode(java.nio.ByteBuffer.wrap(hex(fixture.getString("invalidUtf8Hex"))));fail("malformed UTF-8");}
        catch(java.nio.charset.CharacterCodingException expected){}
        try{ScreenManifest.parseModern(" ".repeat(fixture.getInt("oversizeBytes")));fail("oversize bytes");}
        catch(org.json.JSONException expected){}
    }
    @Test public void legacyExactByteBoundaryIsAcceptedByFrozenAndCurrentParser() throws Exception {
        String source=new String(Files.readAllBytes(FixturePaths.find("server/config/screens.json")),StandardCharsets.UTF_8);
        String raw=new JSONObject(source).toString();
        String bounded=raw+" ".repeat(65536-raw.getBytes(StandardCharsets.UTF_8).length);
        assertEquals(65536,bounded.getBytes(StandardCharsets.UTF_8).length);
        assertEquals(2,LegacyScreenManifest.parse(bounded).pages.size());
        assertEquals(2,ScreenManifest.parse(bounded).pages.size());
        try{ScreenManifest.parse(bounded+" ");fail("v1 byte limit");}catch(org.json.JSONException expected){}
    }
    @Test public void numericLexemesRejectWithoutApi31Calls() throws Exception {
        String prefix="{\"schemaVersion\":2,\"revision\":\"numeric\",\"pages\":[{\"id\":\"item\",\"title\":\"Item\",\"blocks\":[{\"type\":\"button\",\"text\":\"Open\",\"action\":{\"type\":\"product\",\"productId\":";
        String suffix="}}]}]}";
        assertEquals(9007199254740991L,ScreenManifest.parseModern(prefix+"9007199254740991"+suffix)
            .pages.get("item").blocks.get(0).action.productId);
        for(String value:new String[]{"9007199254740992","9223372036854775807","9223372036854775808",
            "-1","1e0","1.0","\"1\"","1".repeat(1025)}){
            try{ScreenManifest.parseModern(prefix+value+suffix);fail(value.substring(0,Math.min(16,value.length())));}
            catch(org.json.JSONException expected){}
            String category=(prefix+value+suffix).replace("\"product\",\"productId\"","\"catalog\",\"categoryId\"");
            try{ScreenManifest.parseModern(category);fail("category "+value.substring(0,Math.min(16,value.length())));}
            catch(org.json.JSONException expected){}
        }
        String categoryMax=(prefix+"9007199254740991"+suffix)
            .replace("\"product\",\"productId\"","\"catalog\",\"categoryId\"");
        assertEquals(9007199254740991L,ScreenManifest.parseModern(categoryMax)
            .pages.get("item").blocks.get(0).action.categoryId);
        for(String schema:new String[]{"2.0","2e0","9223372036854775808","\"2\""}){
            try{ScreenManifest.parseModern("{\"schemaVersion\":"+schema+",\"revision\":\"x\",\"pages\":[]}");fail(schema);}
            catch(org.json.JSONException expected){}
        }
    }
    private static byte[] hex(String raw){
        byte[] bytes=new byte[raw.length()/2];for(int i=0;i<bytes.length;i++)bytes[i]=(byte)Integer.parseInt(raw.substring(i*2,i*2+2),16);
        return bytes;
    }
    @Test public void frozenLegacyParserAcceptsCompatibleRepresentation() throws Exception {
        String raw=new String(Files.readAllBytes(FixturePaths.find("server/config/screens.json")),StandardCharsets.UTF_8);
        assertEquals(2,LegacyScreenManifest.parse(raw).pages.size());
        assertEquals(2,ScreenManifest.parse(raw).pages.size());
        try{ScreenManifest.parseModern(raw);fail();}catch(org.json.JSONException expected){}
    }
    @Test public void frozenLegacyTextBoundaryRejectsBlankButAllowsSpaceAndUnicode() throws Exception {
        String prefix="{\"schemaVersion\":1,\"revision\":\"rev\",\"pages\":[{\"id\":\"page\",\"title\":\"";
        String suffix="\",\"blocks\":[]}]}";
        for(String title:new String[]{" Leading ","Café 😀","\u00a0"}){
            assertEquals(1,LegacyScreenManifest.parse(prefix+title+suffix).pages.size());
            assertEquals(1,ScreenManifest.parse(prefix+title+suffix).pages.size());
        }
        for(String title:new String[]{" ","   "}){
            try{LegacyScreenManifest.parse(prefix+title+suffix);fail();}catch(org.json.JSONException expected){}
            try{ScreenManifest.parse(prefix+title+suffix);fail();}catch(org.json.JSONException expected){}
        }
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
