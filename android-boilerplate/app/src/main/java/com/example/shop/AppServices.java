package com.example.shop;

import android.content.Context;
import com.example.shop.data.*;
import com.example.shop.network.ApiClient;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Small application-owned dependency container; repositories receive their dependencies explicitly. */
public final class AppServices {
    private final ApiClient api;
    private final CatalogRepository catalog;
    private final AuthRepository auth;
    private final ScreenRepository screens;
    private final ThemePreferences theme;
    private final ThreadPoolExecutor io=new ThreadPoolExecutor(3,4,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32));
    public AppServices(Context context,String baseUrl){
        api=new ApiClient(baseUrl);
        catalog=new CatalogRepository(api,new CategoryStore(context));
        auth=new AuthRepository(api,new SessionStore(context));
        screens=new ScreenRepository(context,api);
        theme=new ThemePreferences(context);
        io.allowCoreThreadTimeOut(true);
    }
    public ApiClient api(){return api;}
    public CatalogRepository catalog(){return catalog;}
    public AuthRepository auth(){return auth;}
    public ScreenRepository screens(){return screens;}
    public ThemePreferences theme(){return theme;}
    public ThreadPoolExecutor io(){return io;}
}
