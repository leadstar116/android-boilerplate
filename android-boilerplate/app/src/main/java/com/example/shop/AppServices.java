package com.example.shop;

import android.content.Context;
import com.example.shop.data.*;
import com.example.shop.network.ApiClient;
import com.example.shop.ui.NavigationState;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicBoolean;

/** Small application-owned dependency container; repositories receive their dependencies explicitly. */
public final class AppServices {
    private final ApiClient api;
    private final CatalogRepository catalog;
    private final AuthRepository auth;
    private final ScreenRepository screens;
    private final ThemePreferences theme;
    private final NavigationState navigation=new NavigationState();
    private final ThreadPoolExecutor io=new ThreadPoolExecutor(3,4,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32));
    private final ScheduledThreadPoolExecutor deadlines=new ScheduledThreadPoolExecutor(1,r->{
        Thread thread=new Thread(r,"shop-network-deadline");thread.setDaemon(true);return thread;
    });
    private final ThreadPoolExecutor cleanup=new ThreadPoolExecutor(1,2,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32),r->{
        Thread thread=new Thread(r,"shop-network-cleanup");thread.setDaemon(true);return thread;
    });
    private final AtomicBoolean authDrainQueued=new AtomicBoolean();
    public AppServices(Context context,String baseUrl){
        deadlines.setRemoveOnCancelPolicy(true);
        api=new ApiClient(baseUrl,deadlines,cleanup);
        catalog=new CatalogRepository(api,new CategoryStore(context));
        auth=new AuthRepository(api,new SessionStore(context));
        auth.setDrainRequester(this::drainAuth);
        screens=new ScreenRepository(context,api);
        theme=new ThemePreferences(context);
        io.allowCoreThreadTimeOut(true);
        deadlines.scheduleWithFixedDelay(this::drainAuth,0,30,TimeUnit.SECONDS);
    }
    public void drainAuth(){
        if(!authDrainQueued.compareAndSet(false,true))return;
        try{io.execute(()->{try{auth.drainDue();}catch(Exception ignored){}finally{authDrainQueued.set(false);}});}
        catch(java.util.concurrent.RejectedExecutionException ignored){authDrainQueued.set(false);}
    }
    public ApiClient api(){return api;}
    public CatalogRepository catalog(){return catalog;}
    public AuthRepository auth(){return auth;}
    public ScreenRepository screens(){return screens;}
    public ThemePreferences theme(){return theme;}
    public NavigationState navigation(){return navigation;}
    public ThreadPoolExecutor io(){return io;}
    public ScheduledThreadPoolExecutor deadlines(){return deadlines;}
    public ThreadPoolExecutor cleanup(){return cleanup;}
    public void close(){io.shutdownNow();deadlines.shutdownNow();cleanup.shutdownNow();}
}
