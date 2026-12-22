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
    @Test public void previewNeverWritesAndInvalidInputKeepsStoredAccent(){
        Map<String,Integer> disk=new HashMap<>();
        ThemePreferences prefs=new ThemePreferences(new ThemePreferences.Store(){
            public int getInt(String key,int fallback){return disk.getOrDefault(key,fallback);}
            public void putInt(String key,int value){disk.put(key,value);}
        });
        assertEquals(0xfff9d65c,prefs.previewAccent(" #F9D65C "));
        assertTrue(disk.isEmpty());
        prefs.setAccent(0xff173f35);
        for(String bad:new String[]{"#ABC","#GGGGGG","#1234567","",null}){
            try{prefs.previewAccent(bad);fail("Accepted invalid hex");}catch(IllegalArgumentException expected){}
            assertEquals(0xff173f35,prefs.accent());
        }
        prefs.setAccent(prefs.previewAccent("#FF0066"));
        assertEquals(0xffff0066,prefs.accent());
        prefs.setAccent(ThemePreferences.DEFAULT);
        assertEquals(ThemeTokens.DEFAULT_ACCENT,prefs.accent());
    }
    @Test public void everyAccentHasReadableInkAndVisibleEssentialOutline(){
        int[] edges={0xff000000,0xffffffff,0xfff9d65c,0xff173f35,0xffff0066,0xff777777,0xff767676};
        for(int accent:ThemeTokens.predefinedAccents())check(accent);
        for(int accent:edges)check(accent);
        java.util.Random random=new java.util.Random(3202);
        for(int i=0;i<4096;i++)check(0xff000000|random.nextInt(0x1000000));
        assertEquals(0xfff9d65c,ThemeTokens.opaque(0xfff9d65c));
        assertTrue(ThemeTokens.contrastRatio(ThemeTokens.essentialOutline(0xfff9d65c,ThemeTokens.CANVAS),ThemeTokens.CANVAS)>=3);
        assertTrue(ThemeTokens.contrastRatio(ThemeTokens.FOCUS,ThemeTokens.SURFACE)>=3);
        assertTrue(ThemeTokens.contrastRatio(ThemeTokens.ERROR,ThemeTokens.SURFACE)>=4.5);
        assertTrue(ThemeTokens.contrastRatio(ThemeTokens.SUCCESS,ThemeTokens.SURFACE)>=4.5);
        assertTrue(ThemeTokens.contrastRatio(ThemeTokens.INK,ThemeTokens.CANVAS)>=4.5);
        assertTrue(ThemeTokens.contrastRatio(ThemeTokens.SECONDARY,ThemeTokens.CANVAS)>=4.5);
        assertTrue(ThemeTokens.contrastRatio(ThemeTokens.NAVIGATION_BAR,ThemeTokens.SURFACE)>=4.5);
    }
    private static void check(int accent){
        assertTrue(ThemeTokens.contrastRatio(accent,ThemeTokens.contrast(accent))>=4.5);
        int other=ThemeTokens.contrast(accent)==0xff000000?0xffffffff:0xff000000;
        assertTrue(ThemeTokens.contrastRatio(accent,ThemeTokens.contrast(accent))>=ThemeTokens.contrastRatio(accent,other));
        assertTrue(ThemeTokens.contrastRatio(ThemeTokens.accentText(accent),ThemeTokens.SURFACE)>=4.5);
        assertTrue(ThemeTokens.contrastRatio(ThemeTokens.accentText(accent),ThemeTokens.CANVAS)>=4.5);
        assertTrue(ThemeTokens.contrastRatio(ThemeTokens.essentialOutline(accent,ThemeTokens.CANVAS),ThemeTokens.CANVAS)>=3);
        assertTrue(ThemeTokens.contrastRatio(ThemeTokens.essentialOutline(accent,ThemeTokens.SURFACE),ThemeTokens.SURFACE)>=3);
    }
}
