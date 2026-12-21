package com.example.shop.data;
import android.content.Context;
import android.content.SharedPreferences;
import com.example.shop.network.ApiClient;
import com.example.shop.network.RequestContext;
import com.example.shop.update.ScreenManifest;

public final class ScreenRepository {
    private final SharedPreferences prefs;
    private final ApiClient api;
    public ScreenRepository(Context context,ApiClient api){prefs=context.getSharedPreferences("screens",Context.MODE_PRIVATE);this.api=api;}
    public ScreenManifest cached(){
        try{String raw=prefs.getString("json",null);return raw==null?null:ScreenManifest.parse(raw);}
        catch(Exception ignored){return null;}
    }
    public synchronized ScreenManifest refresh() throws Exception{
        ScreenManifest previous=cached();
        String tag=previous==null?null:prefs.getString("etag",null);
        ApiClient.Response response=api.request("GET","/api/v1/screens",null,null,tag);
        if(response.status==304&&previous!=null)return previous;
        if(response.status==304)throw new IllegalStateException("No cached manifest");
        String raw=response.body.toString();
        ScreenManifest manifest=ScreenManifest.parse(raw);
        // Atomically publish only a complete, supported manifest; retain last known good on errors.
        RequestContext.checkCurrent();
        if(!prefs.edit().putString("json",raw).putString("etag",response.etag).commit())throw new IllegalStateException("Could not cache screens");
        return manifest;
    }
}
