package com.example.shop.network;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class StrictJsonTest {
    private static void reject(String wire) throws Exception {
        try{StrictJson.object(wire);fail("Accepted invalid JSON");}
        catch(NetworkFailure error){assertEquals(NetworkFailure.Kind.PROTOCOL,error.kind);}
    }
    @Test public void rejectsAmbiguousKeysControlsCommentsAndNumberGrammar() throws Exception{
        for(String wire:new String[]{"{\"a\":1,\"\\u0061\":2}","{\"a\":\"\n\"}","{/*x*/\"a\":1}",
            "{\"a\":+1}","{\"a\":1.}","{\"a\":1e}","{\"a\":--1}","{\"a\":00}",
            "{\"a\":\"\\uD800\"}","{\"a\":\"\\uDC00\"}","{\"a\":\"\\u0ZZZ\"}",
            "{\"a\":1}\u0000","{\"a\":1}\f","{\"a\":1e2147483647}"})reject(wire);
    }
    @Test public void enforcesDepthAndValueBounds() throws Exception{
        StringBuilder deep=new StringBuilder("{\"a\":");
        for(int i=0;i<65;i++)deep.append('[');
        deep.append('0');for(int i=0;i<65;i++)deep.append(']');deep.append('}');
        reject(deep.toString());
        StringBuilder values=new StringBuilder("{\"a\":[");
        for(int i=0;i<100_001;i++){if(i>0)values.append(',');values.append('0');}
        values.append("]}");reject(values.toString());
    }
    @Test public void preservesSafeIntegerAndValidEscapedUnicode() throws Exception{
        JSONObject value=StrictJson.object("{\"id\":9007199254740991,\"title\":\"\\uD83D\\uDE80\\n\",\"zero\":-0}");
        assertEquals(9_007_199_254_740_991L,value.getLong("id"));
        assertEquals("🚀\n",value.getString("title"));
        assertTrue(value.get("id") instanceof Long);
    }
}
