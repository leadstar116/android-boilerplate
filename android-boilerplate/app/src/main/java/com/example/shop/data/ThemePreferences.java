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
    public int accent(){return store.getInt("accent",DEFAULT);}
    public void setAccent(int color){store.putInt("accent",ThemeTokens.opaque(color));}
}
