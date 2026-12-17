package com.example.shop.model;

import org.json.JSONException;
import org.json.JSONObject;

public final class Category {
    public final long id;
    public final String title, hash;
    public final int sortOrder;
    public Category(long id,String title,int sortOrder,String hash){
        this.id=id;this.title=title;this.sortOrder=sortOrder;this.hash=hash;
    }
    public static Category fromJson(JSONObject json) throws JSONException {
        long id=json.getLong("id");
        String title=json.getString("title"),hash=json.getString("hash");
        if(id<=0||title.isEmpty()||title.length()>200||!hash.matches("[0-9a-f]{64}")) throw new JSONException("Invalid category record");
        return new Category(id,title,json.getInt("sortOrder"),hash);
    }
    @Override public String toString(){return title;}
}
