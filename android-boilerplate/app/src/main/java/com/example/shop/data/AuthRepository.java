package com.example.shop.data;
import com.example.shop.network.ApiClient;
import org.json.JSONObject;

public final class AuthRepository {
    private final ApiClient api;private final SessionStore store;
    public AuthRepository(ApiClient api,SessionStore store){this.api=api;this.store=store;}
    public synchronized JSONObject current(){return store.get();}
    public synchronized JSONObject signIn(String email,String password,boolean register) throws Exception{
        JSONObject input=new JSONObject().put("email",email).put("password",password);
        JSONObject session=api.request("POST","/api/v1/auth/"+(register?"register":"login"),input,null,null).body;
        store.save(session);return session;
    }
    public synchronized JSONObject verify() throws Exception{
        JSONObject session=store.get();if(session==null)return null;
        try{return api.request("GET","/api/v1/auth/me",null,session.getString("token"),null).body;}
        catch(ApiClient.ApiException e){if(e.status==401){store.clear();return null;}throw e;}
    }
    public synchronized void signOut() throws Exception{
        JSONObject session=store.get();store.clear();
        if(session!=null)api.request("POST","/api/v1/auth/logout",null,session.getString("token"),null);
    }
}
