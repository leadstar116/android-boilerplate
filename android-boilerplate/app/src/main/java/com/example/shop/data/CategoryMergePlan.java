package com.example.shop.data;

import com.example.shop.model.Category;
import java.util.*;

final class CategoryMergePlan {
    final List<Category> upserts=new ArrayList<>();
    final List<Long> deletes=new ArrayList<>();
    static CategoryMergePlan compare(Map<Long,Category> current,List<Category> remote){
        return compare(current,current.keySet(),remote);
    }
    static CategoryMergePlan compare(Map<Long,Category> valid,Set<Long> storedIds,List<Category> remote){
        CategoryMergePlan plan=new CategoryMergePlan();
        Set<Long> seen=new HashSet<>();
        for(Category category:remote){
            if(!seen.add(category.id))throw new IllegalArgumentException("Duplicate category");
            Category local=valid.get(category.id);
            if(local==null||!category.title.equals(local.title)||category.sortOrder!=local.sortOrder||!category.hash.equals(local.hash))plan.upserts.add(category);
        }
        for(Long id:storedIds)if(!seen.contains(id))plan.deletes.add(id);
        return plan;
    }
}
