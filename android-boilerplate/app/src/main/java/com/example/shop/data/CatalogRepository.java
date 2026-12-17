package com.example.shop.data;

import com.example.shop.model.*;
import com.example.shop.network.ApiClient;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

public final class CatalogRepository {
    private final ApiClient api;
    private final CategoryStore store;
    public CatalogRepository(ApiClient api,CategoryStore store){this.api=api;this.store=store;}
    public List<Category> cachedCategories(){return store.list();}
    public synchronized List<Category> refreshCategories() throws Exception{
        String oldHash=store.hash();
        JSONObject response=api.get("/api/v1/categories?hash="+ApiClient.encode(oldHash));
        String remoteHash=response.getString("hash");
        if(response.getBoolean("unchanged")){
            if(oldHash.isEmpty()||!remoteHash.equals(oldHash))throw new IllegalStateException("Invalid unchanged response");
        }else{
            List<Category> categories=new ArrayList<>();
            JSONArray array=response.getJSONArray("categories");
            if(array.length()>10000)throw new IllegalStateException("Too many categories");
            for(int i=0;i<array.length();i++)categories.add(Category.fromJson(array.getJSONObject(i)));
            store.merge(remoteHash,categories);
        }
        return store.list();
    }
    public ProductPage products(String query,long category,String cursor) throws Exception{
        String path="/api/v1/products?limit=20&q="+ApiClient.encode(query);
        if(category>0)path+="&categoryId="+category;
        if(cursor!=null)path+="&cursor="+ApiClient.encode(cursor);
        JSONObject response=api.get(path);
        JSONArray array=response.getJSONArray("items");List<Product> products=new ArrayList<>();
        for(int i=0;i<array.length();i++)products.add(Product.fromJson(array.getJSONObject(i)));
        return new ProductPage(products,response.isNull("nextCursor")?null:response.getString("nextCursor"));
    }
    public Product product(long id) throws Exception{return Product.fromJson(api.get("/api/v1/products/"+id));}
}
