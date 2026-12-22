package com.example.shop.ui;

import android.app.Activity;
import android.content.Intent;
import com.example.shop.ShopApplication;
import com.example.shop.update.ScreenManifest;

/** Existing Activity destinations driven by one bounded application-owned route model. */
final class AppNavigator {
    private final Activity host;
    private final NavigationState state;
    AppNavigator(Activity host){this.host=host;state=((ShopApplication)host.getApplication()).services().navigation();}
    void open(Class<? extends Activity> destination){
        NavigationState.Tab tab=tab(destination);
        if(tab!=null)capture();
        if(tab!=null&&state.select(tab))launch(state.current());
    }
    void product(long id){capture();if(state.product(id))launch(state.current());}
    void catalog(long categoryId){capture();if(state.catalog(categoryId))launch(state.current());}
    void screen(String id){
        if(id==null){open(RemoteActivity.class);return;}
        capture();if(state.remote(id))launch(state.current());
    }
    /** False means the Shop root may finish normally. */
    boolean back(){
        capture();
        NavigationState.Route route=state.back();
        if(route==null)return false;
        Class<? extends Activity> target=target(route);
        launch(route);
        if(target!=host.getClass())host.finish();
        return true;
    }
    private void capture(){if(host instanceof AppActivity)((AppActivity)host).captureNavigationAnchor();}
    private void launch(NavigationState.Route route){
        Class<? extends Activity> target=target(route);
        Intent intent=new Intent(host,target);
        intent.addFlags((route.kind==NavigationState.Kind.TAB?
            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT:Intent.FLAG_ACTIVITY_CLEAR_TOP)|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        intent.putExtra(AppActivity.EXTRA_NAVIGATION,true);
        if(route.kind==NavigationState.Kind.PRODUCT)intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT,route.productId);
        if(route.kind==NavigationState.Kind.REMOTE)intent.putExtra(RemoteActivity.EXTRA_SCREEN,route.pageId);
        if(route.categoryAction)intent.putExtra(CatalogActivity.EXTRA_CATEGORY,route.categoryId);
        host.startActivity(intent);
    }
    private Class<? extends Activity> target(NavigationState.Route route){
        Class<? extends Activity> target;
        if(route.kind==NavigationState.Kind.PRODUCT)target=ProductDetailActivity.class;
        else if(route.kind==NavigationState.Kind.REMOTE||route.tab==NavigationState.Tab.EXPLORE)target=RemoteActivity.class;
        else if(route.tab==NavigationState.Tab.ACCOUNT)target=AuthActivity.class;
        else if(route.tab==NavigationState.Tab.SETTINGS)target=SettingsActivity.class;
        else target=CatalogActivity.class;
        return target;
    }
    static NavigationState.Tab tab(Class<? extends Activity> destination){
        if(destination==CatalogActivity.class)return NavigationState.Tab.SHOP;
        if(destination==RemoteActivity.class)return NavigationState.Tab.EXPLORE;
        if(destination==AuthActivity.class)return NavigationState.Tab.ACCOUNT;
        if(destination==SettingsActivity.class)return NavigationState.Tab.SETTINGS;
        return null;
    }
    void action(ScreenManifest.Action action){
        if(action==null||action.type==null)return;
        switch(action.type){
            case "screen":screen(action.screenId);break;
            case "catalog":catalog(action.categoryId);break;
            case "product":product(action.productId);break;
            case "settings":open(SettingsActivity.class);break;
            case "account":open(AuthActivity.class);break;
            default:break;
        }
    }
}
