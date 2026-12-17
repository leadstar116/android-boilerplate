package com.example.shop.update;
import org.json.JSONException;
import org.junit.Test;
import static org.junit.Assert.*;

public class ScreenManifestTest {
    private String manifest(String blocks) {
        return "{\"schemaVersion\":1,\"revision\":\"2.0\",\"pages\":[{\"id\":\"new-page\",\"title\":\"New page\",\"blocks\":["+blocks+"]}]}";
    }
    @Test public void acceptsNewServerPageWithoutNativeCode() throws Exception {
        ScreenManifest m=ScreenManifest.parse(manifest("{\"type\":\"heading\",\"text\":\"New offer\"},{\"type\":\"button\",\"text\":\"Browse\",\"action\":{\"type\":\"catalog\",\"categoryId\":2}}"));
        assertEquals("2.0",m.revision);assertEquals(2,m.pages.get("new-page").blocks.size());assertEquals(2,m.pages.get("new-page").blocks.get(1).action.categoryId);
    }
    @Test(expected=JSONException.class) public void rejectsExecutableBlocks() throws Exception {
        ScreenManifest.parse(manifest("{\"type\":\"script\",\"text\":\"anything\"}"));
    }
    @Test(expected=JSONException.class) public void rejectsUnknownSchemas() throws Exception {
        ScreenManifest.parse(manifest("").replace("\"schemaVersion\":1","\"schemaVersion\":2"));
    }
    @Test(expected=JSONException.class) public void rejectsExternalImages() throws Exception {
        ScreenManifest.parse(manifest("{\"type\":\"image\",\"path\":\"https://example.com/test.png\"}"));
    }
    @Test(expected=JSONException.class) public void rejectsUnresolvedLinks() throws Exception {
        ScreenManifest.parse(manifest("{\"type\":\"button\",\"text\":\"Next\",\"action\":{\"type\":\"screen\",\"screenId\":\"missing\"}}"));
    }
    @Test(expected=JSONException.class) public void rejectsUnsupportedActions() throws Exception {
        ScreenManifest.parse(manifest("{\"type\":\"button\",\"text\":\"Open\",\"action\":{\"type\":\"intent\"}}"));
    }
}
