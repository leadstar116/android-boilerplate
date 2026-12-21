package com.example.shop;
import android.app.Application;
public final class ShopApplication extends Application {
    private AppServices services;
    @Override public void onCreate(){
        super.onCreate();
        services=new AppServices(this,BuildConfig.API_BASE_URL);
    }
    public AppServices services(){return services;}
    @Override public void onTerminate(){if(services!=null)services.close();super.onTerminate();}
}
