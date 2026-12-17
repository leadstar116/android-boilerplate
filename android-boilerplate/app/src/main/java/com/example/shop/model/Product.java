package com.example.shop.model;

import org.json.JSONException;
import org.json.JSONObject;
import java.text.NumberFormat;
import java.util.Locale;

public final class Product {
    public final long id,categoryId,priceCents;
    public final String title,category,description,imagePath;
    private Product(JSONObject j) throws JSONException {
        id=j.getLong("id");categoryId=j.getLong("categoryId");priceCents=j.getLong("priceCents");
        title=j.getString("title");category=j.getString("category");
        description=j.optString("description");imagePath=j.optString("imagePath");
        if(id<=0||categoryId<=0||priceCents<0) throw new JSONException("Invalid product");
    }
    public static Product fromJson(JSONObject j) throws JSONException {return new Product(j);}
    public String displayPrice(){return NumberFormat.getCurrencyInstance(Locale.US).format(priceCents/100.0);}
}
