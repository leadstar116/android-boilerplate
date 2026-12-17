package com.example.shop.data;

/** Shared visual tokens; custom accent is the only user-selectable token. */
public final class ThemeTokens {
    public static final int BACKGROUND=0xfff7f8fa;
    public static final int INK=0xff18232a;
    public static final int MUTED=0xff58666f;
    public static final int SURFACE=0xffffffff;
    public static final int LINE=0xffe4e9eb;
    public static final int DEFAULT_ACCENT=0xff245b51;
    public static final int SCREEN_INSET_DP=16;
    public static final int TOUCH_MIN_DP=48;
    private static final int[] PREDEFINED_ACCENTS={DEFAULT_ACCENT,0xff1d4ed8,0xff9333ea,0xffb45309,0xffbd294d,0xff263238};
    private ThemeTokens(){}
    public static int[] predefinedAccents(){return PREDEFINED_ACCENTS.clone();}
    public static int opaque(int color){return color|0xff000000;}
    public static int contrast(int color){
        double r=linear((color>>16&255)/255.0),g=linear((color>>8&255)/255.0),b=linear((color&255)/255.0);
        return .2126*r+.7152*g+.0722*b>.179?0xff000000:0xffffffff;
    }
    private static double linear(double c){return c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4);}
    public static int accentText(int accent){return contrast(accent)==0xffffffff?accent:INK;}
}
