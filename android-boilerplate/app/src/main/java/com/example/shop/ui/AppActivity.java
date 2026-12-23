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
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.*;
import com.example.shop.ShopApplication;
import com.example.shop.AppServices;
import com.example.shop.data.ThemeTokens;
import com.example.shop.R;

public abstract class AppActivity extends Activity {
    static final String EXTRA_NAVIGATION="navigation_route";
    static final String EXTRA_NAVIGATION_COMMAND="navigation_command";
    static final String EXTRA_ROUTE_GENERATION="route_generation";
    protected static final int BG=ThemeTokens.BACKGROUND, INK=ThemeTokens.INK, MUTED=ThemeTokens.MUTED, SURFACE=ThemeTokens.SURFACE, LINE=ThemeTokens.LINE;
    protected AppServices services;
    protected AppNavigator navigator;
    protected TaskScope tasks;
    protected LinearLayout root;
    protected int accent;
    private ShopBottomNav bottomNav;
    private ShopAppBar appBar;
    private boolean keyboardVisible,topLevelNavVisible=true;
    private long boundRouteGeneration;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        services=((ShopApplication)getApplication()).services();tasks=new TaskScope(services.io(),services.deadlines(),services.cleanup());navigator=new AppNavigator(this);accent=services.theme().accent();
        if(state!=null)try{services.navigation().restoreIfFresh((NavigationState.Snapshot)state.getSerializable("navigation_snapshot"));}catch(RuntimeException ignored){}
        if(state==null&&this instanceof CatalogActivity&&Intent.ACTION_MAIN.equals(getIntent().getAction())&&
            getIntent().hasCategory(Intent.CATEGORY_LAUNCHER))services.navigation().freshLauncherRoot();
        boundRouteGeneration=services.navigation().routeGeneration();
        getWindow().setStatusBarColor(Color.TRANSPARENT);getWindow().setNavigationBarColor(ThemeTokens.NAVIGATION_BAR);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        if(android.os.Build.VERSION.SDK_INT>=29)getWindow().setNavigationBarContrastEnforced(false);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }
    @Override protected void onResume(){super.onResume();if(accent!=services.theme().accent())recreate();}
    @Override protected void onDestroy(){tasks.close();super.onDestroy();}
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        if(intent.hasExtra(EXTRA_ROUTE_GENERATION)&&intent.getLongExtra(EXTRA_ROUTE_GENERATION,-1)!=services.navigation().routeGeneration())return;
        Intent prior=getIntent();
        NavigationState.Command command=navigationCommand(intent);
        boolean changed=this instanceof RemoteActivity&&!java.util.Objects.equals(prior.getStringExtra(RemoteActivity.EXTRA_SCREEN),intent.getStringExtra(RemoteActivity.EXTRA_SCREEN))||
            this instanceof ProductDetailActivity&&prior.getLongExtra(ProductDetailActivity.EXTRA_PRODUCT,0)!=intent.getLongExtra(ProductDetailActivity.EXTRA_PRODUCT,0);
        setIntent(intent);
        boundRouteGeneration=services.navigation().routeGeneration();
        if(this instanceof CatalogActivity)((CatalogActivity)this).onNavigationIntent(intent,command);
        else if(changed)onResourceIntentChanged();
        intent.removeExtra(EXTRA_NAVIGATION);intent.removeExtra(EXTRA_NAVIGATION_COMMAND);intent.removeExtra(EXTRA_ROUTE_GENERATION);
    }
    static NavigationState.Command navigationCommand(Intent intent){
        String value=intent.getStringExtra(EXTRA_NAVIGATION_COMMAND);
        return NavigationState.Command.APPLY_CATEGORY.name().equals(value)?NavigationState.Command.APPLY_CATEGORY:NavigationState.Command.RESTORE;
    }
    protected void onResourceIntentChanged(){recreate();}
    @Override protected void onSaveInstanceState(Bundle out){
        if(ownsRoute(services.navigation().current()))captureNavigationAnchor();
        out.putSerializable("navigation_snapshot",services.navigation().snapshot());super.onSaveInstanceState(out);
    }
    @Override public void onBackPressed(){if(!navigator.back())super.onBackPressed();}
    protected void captureNavigationAnchor(){}
    protected boolean ownsRoute(NavigationState.Route route){
        if(boundRouteGeneration!=services.navigation().routeGeneration()||route==null)return false;
        if(this instanceof CatalogActivity)return route.kind==NavigationState.Kind.TAB&&route.tab==NavigationState.Tab.SHOP;
        if(this instanceof RemoteActivity)return route.kind==NavigationState.Kind.REMOTE&&
            java.util.Objects.equals(route.pageId,getIntent().getStringExtra(RemoteActivity.EXTRA_SCREEN))||
            route.kind==NavigationState.Kind.TAB&&route.tab==NavigationState.Tab.EXPLORE&&getIntent().getStringExtra(RemoteActivity.EXTRA_SCREEN)==null;
        if(this instanceof ProductDetailActivity)return route.kind==NavigationState.Kind.PRODUCT&&route.productId==getIntent().getLongExtra(ProductDetailActivity.EXTRA_PRODUCT,0);
        if(this instanceof AuthActivity)return route.kind==NavigationState.Kind.TAB&&route.tab==NavigationState.Tab.ACCOUNT;
        if(this instanceof SettingsActivity)return route.kind==NavigationState.Kind.TAB&&route.tab==NavigationState.Tab.SETTINGS;
        return false;
    }
    void navigateTab(NavigationState.Tab tab){
        switch(tab){
            case SHOP:open(CatalogActivity.class);break;
            case EXPLORE:open(RemoteActivity.class);break;
            case ACCOUNT:open(AuthActivity.class);break;
            case SETTINGS:open(SettingsActivity.class);break;
        }
    }
    protected int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    protected boolean isKeyboardVisible(){return keyboardVisible;}
    protected int horizontalInsetDp(){return ThemeTokens.SCREEN_INSET_DP;}
    protected LinearLayout vertical(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    protected LinearLayout horizontal(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    protected void root(){
        root=vertical();root.setBackgroundColor(BG);root.setPadding(dp(horizontalInsetDp()),dp(10),dp(horizontalInsetDp()),dp(12));
        final int horizontal=dp(horizontalInsetDp()),top=dp(10),bottom=dp(12);
        root.setOnApplyWindowInsetsListener((view,insets)->{
            int left,up,right,down,ime;
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                left=bars.left;up=bars.top;right=bars.right;down=bars.bottom;
                ime=insets.getInsets(WindowInsets.Type.ime()).bottom;
            }else{
                left=insets.getSystemWindowInsetLeft();up=insets.getSystemWindowInsetTop();
                right=insets.getSystemWindowInsetRight();down=insets.getSystemWindowInsetBottom();
                ime=down>dp(120)?down:0;
            }
            view.setPadding(horizontal+left,top+up,horizontal+right,bottom+Math.max(down,ime));
            keyboardVisible=android.os.Build.VERSION.SDK_INT>=30?ime>down+dp(80):down>dp(120);
            if(bottomNav!=null)bottomNav.setVisibility(keyboardVisible||!topLevelNavVisible?View.GONE:View.VISIBLE);
            return insets;
        });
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
        Button b=new Button(this);b.setText(label);b.setTextSize(ThemeTokens.BODY_SP);
        b.setPadding(dp(12),dp(8),dp(12),dp(8));ShopControls.button(this,b,primary);
        b.setOnClickListener(v->click.run());return b;
    }
    protected void fill(LinearLayout parent,View child){parent.addView(child,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));}
    protected void titleBar(String label){
        boolean child=this instanceof ProductDetailActivity||this instanceof RemoteActivity&&getIntent().getStringExtra(RemoteActivity.EXTRA_SCREEN)!=null;
        appBar=new ShopAppBar(this,label,child,this::onBackPressed);fill(root,appBar);space(root,12);
    }
    protected void updateAppBarChild(boolean child){if(appBar!=null)appBar.setChild(child);}
    protected void bottomNav(NavigationState.Tab selected){if(bottomNav==null){bottomNav=new ShopBottomNav(this,selected);fill(root,bottomNav);}setBottomNavVisible(true);}
    protected void setBottomNavVisible(boolean visible){
        topLevelNavVisible=visible;
        if(bottomNav!=null)bottomNav.setVisibility(visible&&!keyboardVisible?View.VISIBLE:View.GONE);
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
    protected void tint(EditText view){view.setBackgroundTintList(ColorStateList.valueOf(ThemeTokens.FOCUS));view.setMinHeight(dp(ThemeTokens.FIELD_MIN_DP));}
}
