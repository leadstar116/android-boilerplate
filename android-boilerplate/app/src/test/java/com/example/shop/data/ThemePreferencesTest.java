package com.example.shop.data;

import org.junit.Test;
import java.util.HashMap;
import java.util.Map;
import static org.junit.Assert.*;

public class ThemePreferencesTest {
    @Test public void defaultPersistedAccentAndOpaqueCustomColor(){
        Map<String,Integer> disk=new HashMap<>();
        ThemePreferences.Store store=new ThemePreferences.Store(){
            public int getInt(String key,int fallback){return disk.getOrDefault(key,fallback);}
            public void putInt(String key,int value){disk.put(key,value);}
        };
        ThemePreferences first=new ThemePreferences(store);
        assertEquals(ThemeTokens.DEFAULT_ACCENT,first.accent());
        first.setAccent(0x00112233);
        assertEquals(0xff112233,new ThemePreferences(store).accent());
        assertEquals(0xffffffff,ThemeTokens.contrast(0xff112233));
        int[] choices=ThemeTokens.predefinedAccents();choices[0]=0;
        assertEquals(ThemeTokens.DEFAULT_ACCENT,ThemeTokens.predefinedAccents()[0]);
    }
}
