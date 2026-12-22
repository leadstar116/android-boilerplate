package com.example.shop.data;
import android.content.Context;
import android.content.SharedPreferences;

public final class ThemePreferences {
    public static final int DEFAULT=ThemeTokens.DEFAULT_ACCENT;
    public interface Store {int getInt(String key,int fallback);void putInt(String key,int value);}
    private final Store store;
    public ThemePreferences(Context context){
        SharedPreferences prefs=context.getSharedPreferences("appearance",Context.MODE_PRIVATE);
        this.store=new Store(){
            @Override public int getInt(String key,int fallback){return prefs.getInt(key,fallback);}
            @Override public void putInt(String key,int value){prefs.edit().putInt(key,value).apply();}
        };
    }
    public ThemePreferences(Store store){this.store=store;}
    public int accent(){return ThemeTokens.opaque(store.getInt("accent",DEFAULT));}
    /** Parse a temporary preview without touching the established appearance/accent key. */
    public int previewAccent(String value){return parseHex(value);}
    public static int parseHex(String value){
        String hex=value==null?"":value.trim();
        if(!hex.matches("#[0-9a-fA-F]{6}"))throw new IllegalArgumentException("Invalid color");
        return 0xff000000|Integer.parseInt(hex.substring(1),16);
    }
    public void setAccent(int color){store.putInt("accent",ThemeTokens.opaque(color));}
}
