package com.example.shop.ui;

import com.example.shop.model.Category;
import java.util.List;

/** Resolves a saved or commanded ID without treating cache absence as proof of removal. */
final class CatalogCategoryPolicy {
    enum Resolution {PRESENT, PROVISIONAL, REMOVED}
    private CatalogCategoryPolicy(){}
    static Resolution resolve(long id,List<Category> values,boolean authoritative){
        if(id==0)return Resolution.PRESENT;
        for(Category category:values)if(category.id==id)return Resolution.PRESENT;
        return authoritative?Resolution.REMOVED:Resolution.PROVISIONAL;
    }
}
