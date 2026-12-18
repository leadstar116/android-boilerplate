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
    private final CategorySynchronizer categories;
    public CatalogRepository(ApiClient api,CategoryStore store){
        this.api=api;this.store=store;this.categories=new CategorySynchronizer(api::get,store);
    }
    public List<Category> cachedCategories(){return store.list();}
    public List<Category> refreshCategories() throws Exception{return categories.refresh();}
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
