package com.example.shop.data;
import android.content.Context;
import android.content.SharedPreferences;

public final class ThemePreferences {
    public static final int DEFAULT=0xff245b51;
    private final SharedPreferences prefs;
    public ThemePreferences(Context context){prefs=context.getSharedPreferences("appearance",Context.MODE_PRIVATE);}
    public int accent(){return prefs.getInt("accent",DEFAULT);}
    public void setAccent(int color){prefs.edit().putInt("accent",color|0xff000000).apply();}
}
