package com.example.shop.data;

/** Semantic Android Views tokens. The user's exact opaque RGB accent is never remapped. */
public final class ThemeTokens {
    public static final int CANVAS=0xfff7f6f2;
    public static final int BACKGROUND=CANVAS;
    public static final int INK=0xff18241f;
    public static final int SECONDARY=0xff4e5b53;
    public static final int MUTED=SECONDARY;
    public static final int SURFACE=0xffffffff;
    public static final int CONTROL_OUTLINE=0xff7d8980;
    public static final int DIVIDER=0xffd4dcd5;
    public static final int LINE=DIVIDER;
    public static final int FOCUS=0xff1d4ed8;
    public static final int ERROR=0xffa02936;
    public static final int SUCCESS=0xff225f46;
    public static final int SKELETON=0xffe0e7df;
    public static final int DISABLED_SURFACE=0xffe6e9e3;
    public static final int DISABLED_TEXT=SECONDARY;
    public static final int NAVIGATION_BAR=INK;
    public static final int DEFAULT_ACCENT=0xff245b51;
    public static final int SCREEN_INSET_DP=16;
    public static final int TOUCH_MIN_DP=48;
    public static final int FIELD_MIN_DP=50;
    public static final int APP_BAR_DP=56;
    public static final int BOTTOM_NAV_DP=64;
    public static final int PRODUCT_ROW_DP=106;
    public static final int PRODUCT_IMAGE_DP=88;
    public static final int APP_BAR_SP=20;
    public static final int PRODUCT_TITLE_SP=16;
    public static final int BODY_SP=15;
    public static final int LABEL_SP=13;
    private static final int[] PREDEFINED_ACCENTS={DEFAULT_ACCENT,0xff1d4ed8,0xff9333ea,0xffb45309,0xffbd294d,0xff263238};
    private ThemeTokens(){}
    public static int[] predefinedAccents(){return PREDEFINED_ACCENTS.clone();}
    public static int opaque(int color){return color|0xff000000;}
    public static double luminance(int color){
        double r=linear((color>>16&255)/255.0),g=linear((color>>8&255)/255.0),b=linear((color&255)/255.0);
        return .2126*r+.7152*g+.0722*b;
    }
    private static double linear(double c){return c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4);}
    public static double contrastRatio(int first,int second){
        double a=luminance(first),b=luminance(second);
        return (Math.max(a,b)+.05)/(Math.min(a,b)+.05);
    }
    /** A black/white foreground always exceeds 4.5:1 for any opaque RGB surface. */
    public static int contrast(int color){
        return contrastRatio(color,0xff000000)>=contrastRatio(color,0xffffffff)?0xff000000:0xffffffff;
    }
    public static int accentText(int accent){
        int choice=opaque(accent);
        return contrastRatio(choice,SURFACE)>=4.5&&contrastRatio(choice,CANVAS)>=4.5?choice:DEFAULT_ACCENT;
    }
    /** The fill remains exact; only a necessary boundary switches to a safe outline. */
    public static int essentialOutline(int accent,int adjacent){
        int selected=opaque(accent);
        if(contrastRatio(selected,adjacent)>=3.0)return selected;
        if(contrastRatio(CONTROL_OUTLINE,adjacent)>=3.0)return CONTROL_OUTLINE;
        return contrast(adjacent);
    }
}
