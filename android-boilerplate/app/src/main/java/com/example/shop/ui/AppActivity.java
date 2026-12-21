package com.example.shop.ui;

import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.example.shop.ShopApplication;
import com.example.shop.AppServices;
import com.example.shop.data.ThemeTokens;
import com.example.shop.R;

public abstract class AppActivity extends Activity {
    protected static final int BG=ThemeTokens.BACKGROUND, INK=ThemeTokens.INK, MUTED=ThemeTokens.MUTED, SURFACE=ThemeTokens.SURFACE, LINE=ThemeTokens.LINE;
    protected AppServices services;
    protected AppNavigator navigator;
    protected TaskScope tasks;
    protected LinearLayout root;
    protected int accent;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        services=((ShopApplication)getApplication()).services();tasks=new TaskScope(services.io(),services.deadlines(),services.cleanup());navigator=new AppNavigator(this);accent=services.theme().accent();
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|(android.os.Build.VERSION.SDK_INT>=26?View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0));
    }
    @Override protected void onResume(){super.onResume();if(accent!=services.theme().accent())recreate();}
    @Override protected void onDestroy(){tasks.close();super.onDestroy();}
    protected int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    protected LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    protected LinearLayout horizontal(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    protected void root(){
        root=vertical();root.setBackgroundColor(BG);root.setPadding(dp(ThemeTokens.SCREEN_INSET_DP),dp(10),dp(ThemeTokens.SCREEN_INSET_DP),dp(12));
        setContentView(root);
    }
    protected GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    protected TextView text(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    protected void space(LinearLayout parent,int height){View v=new View(this);parent.addView(v,new LinearLayout.LayoutParams(1,dp(height)));}
    protected int contrast(int color){return ThemeTokens.contrast(color);}
    protected int accentText(){return ThemeTokens.accentText(accent);}
    protected Button button(String label,boolean primary,Runnable click){
        Button b=new Button(this);b.setText(label);b.setTextSize(14);b.setAllCaps(false);b.setMinHeight(dp(ThemeTokens.TOUCH_MIN_DP));
        b.setPadding(dp(12),dp(8),dp(12),dp(8));b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x22000000),shape(primary?accent:SURFACE,12),shape(Color.WHITE,12)));
        b.setTextColor(primary?contrast(accent):INK);b.setOnClickListener(v->click.run());return b;
    }
    protected void fill(LinearLayout parent,View child){parent.addView(child,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));}
    protected void titleBar(String label){
        LinearLayout row=horizontal();
        Button back=button(getString(R.string.back),false,this::finish);row.addView(back,new LinearLayout.LayoutParams(dp(72),dp(48)));
        TextView title=text(label,20,INK,true);title.setPadding(dp(12),0,0,0);
        row.addView(title,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));fill(root,row);space(root,12);
    }
    protected LinearLayout scrollContent(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        LinearLayout content=vertical();scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));return content;
    }
    protected void open(Class<? extends Activity> activity){navigator.open(activity);}
    protected void showError(Exception error){
        com.example.shop.network.NetworkFailure.Kind kind=com.example.shop.presentation.FailureKind.type(error);
        Toast.makeText(this,getString(StateView.failureText(kind)),Toast.LENGTH_LONG).show();
    }
    protected void tint(EditText view){view.setBackgroundTintList(ColorStateList.valueOf(accent));}
}
