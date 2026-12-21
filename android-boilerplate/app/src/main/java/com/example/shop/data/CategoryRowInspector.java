package com.example.shop.data;

import com.example.shop.model.Category;
import com.example.shop.model.CategoryHashV1;
import com.example.shop.model.CategorySnapshotValidator;

/** Validates typed SQLite values before any numeric narrowing or hash comparison. */
final class CategoryRowInspector {
    private CategoryRowInspector(){}
    static Category verified(long id,Object title,Object sortOrder,Object hash){
        if(id<=0||id>CategoryHashV1.MAX_SAFE_ID||
            !(title instanceof String)||!(sortOrder instanceof Long)||!(hash instanceof String))return null;
        long order=(Long)sortOrder;
        if(order<Integer.MIN_VALUE||order>Integer.MAX_VALUE||
            !CategorySnapshotValidator.isHash((String)hash))return null;
        try{
            String text=(String)title;
            CategoryHashV1.validate(id,text);
            int safeOrder=(int)order;
            if(!CategoryHashV1.recordHash(id,text,safeOrder).equals(hash))return null;
            return new Category(id,text,safeOrder,(String)hash);
        }catch(IllegalArgumentException error){return null;}
    }
}
