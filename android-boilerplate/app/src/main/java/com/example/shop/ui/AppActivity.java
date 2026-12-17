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

public abstract class AppActivity extends Activity {
    protected static final int BG=0xfff7f8fa, INK=0xff18232a, MUTED=0xff58666f, SURFACE=Color.WHITE, LINE=0xffe4e9eb;
    protected ShopApplication app;
    protected TaskScope tasks;
    protected LinearLayout root;
    protected int accent;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        app=(ShopApplication)getApplication();tasks=new TaskScope(app.io);accent=app.theme.accent();
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|(android.os.Build.VERSION.SDK_INT>=26?View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0));
    }
    @Override protected void onResume(){super.onResume();if(accent!=app.theme.accent())recreate();}
    @Override protected void onDestroy(){tasks.close();super.onDestroy();}
    protected int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    protected LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    protected LinearLayout horizontal(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    protected void root(){
        root=vertical();root.setBackgroundColor(BG);root.setPadding(dp(16),dp(10),dp(16),dp(12));
        setContentView(root);
    }
    protected GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    protected TextView text(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);return t;
    }
    protected void space(LinearLayout parent,int height){View v=new View(this);parent.addView(v,new LinearLayout.LayoutParams(1,dp(height)));}
    protected int contrast(int color){
        double r=linear(Color.red(color)/255.0),g=linear(Color.green(color)/255.0),b=linear(Color.blue(color)/255.0);
        return .2126*r+.7152*g+.0722*b>.179?Color.BLACK:Color.WHITE;
    }
    private double linear(double c){return c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4);}
    protected int accentText(){return contrast(accent)==Color.WHITE?accent:INK;}
    protected Button button(String label,boolean primary,Runnable click){
        Button b=new Button(this);b.setText(label);b.setTextSize(14);b.setAllCaps(false);b.setMinHeight(dp(48));
        b.setPadding(dp(12),dp(8),dp(12),dp(8));b.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x22000000),shape(primary?accent:SURFACE,12),shape(Color.WHITE,12)));
        b.setTextColor(primary?contrast(accent):INK);b.setOnClickListener(v->click.run());return b;
    }
    protected void fill(LinearLayout parent,View child){parent.addView(child,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));}
    protected void titleBar(String label){
        LinearLayout row=horizontal();
        Button back=button("Back",false,this::finish);row.addView(back,new LinearLayout.LayoutParams(dp(72),dp(48)));
        TextView title=text(label,20,INK,true);title.setPadding(dp(12),0,0,0);
        row.addView(title,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1));fill(root,row);space(root,12);
    }
    protected LinearLayout scrollContent(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        LinearLayout content=vertical();scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));return content;
    }
    protected void open(Class<?> activity){startActivity(new Intent(this,activity));}
    protected void showError(Exception error){Toast.makeText(this,error instanceof com.example.shop.network.ApiClient.ApiException?error.getMessage():"Unable to connect. Try again.",Toast.LENGTH_LONG).show();}
    protected void tint(EditText view){view.setBackgroundTintList(ColorStateList.valueOf(accent));}
}
