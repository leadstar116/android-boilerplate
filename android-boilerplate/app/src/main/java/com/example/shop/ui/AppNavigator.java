package com.example.shop.ui;

import android.app.Activity;
import android.content.Intent;
import com.example.shop.update.ScreenManifest;

/** Typed navigation for native and server-driven destinations. */
final class AppNavigator {
    private final Activity host;
    AppNavigator(Activity host){this.host=host;}
    void open(Class<? extends Activity> destination){host.startActivity(new Intent(host,destination));}
    void product(long id){host.startActivity(new Intent(host,ProductDetailActivity.class).putExtra(ProductDetailActivity.EXTRA_PRODUCT,id));}
    void catalog(long categoryId){host.startActivity(new Intent(host,CatalogActivity.class).putExtra(CatalogActivity.EXTRA_CATEGORY,categoryId));}
    void screen(String id){host.startActivity(new Intent(host,RemoteActivity.class).putExtra(RemoteActivity.EXTRA_SCREEN,id));}
    void action(ScreenManifest.Action action){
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
