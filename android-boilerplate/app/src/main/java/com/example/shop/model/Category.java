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
        return CategorySnapshotValidator.record(json);
    }
    @Override public String toString(){return title;}
}
