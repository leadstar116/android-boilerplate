package com.example.shop;
import android.app.Application;
import com.example.shop.data.*;
import com.example.shop.network.ApiClient;
import java.util.concurrent.*;

public final class ShopApplication extends Application {
    public ApiClient api;
    public CatalogRepository catalog;
    public AuthRepository auth;
    public ScreenRepository screens;
    public ThemePreferences theme;
    public final ThreadPoolExecutor io=new ThreadPoolExecutor(3,4,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32));
    @Override public void onCreate(){
        super.onCreate();
        api=new ApiClient(BuildConfig.API_BASE_URL);
        catalog=new CatalogRepository(api,new CategoryStore(this));
        auth=new AuthRepository(api,new SessionStore(this));
        screens=new ScreenRepository(this,api);
        theme=new ThemePreferences(this);
        io.allowCoreThreadTimeOut(true);
    }
}
