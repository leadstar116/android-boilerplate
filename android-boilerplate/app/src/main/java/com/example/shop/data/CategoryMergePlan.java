package com.example.shop.data;

import com.example.shop.model.Category;
import java.util.*;

final class CategoryMergePlan {
    final List<Category> upserts=new ArrayList<>();
    final List<Long> deletes=new ArrayList<>();
    static CategoryMergePlan compare(Map<Long,String> current,List<Category> remote){
        CategoryMergePlan plan=new CategoryMergePlan();
        Set<Long> seen=new HashSet<>();
        for(Category category:remote){
            if(!seen.add(category.id))throw new IllegalArgumentException("Duplicate category");
            if(!category.hash.equals(current.get(category.id)))plan.upserts.add(category);
        }
        for(Long id:current.keySet())if(!seen.contains(id))plan.deletes.add(id);
        return plan;
    }
}
