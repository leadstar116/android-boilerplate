package com.example.shop.data;
import com.example.shop.model.Category;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class CategoryMergePlanTest {
    private Category category(long id,String title,int order,String hash){return new Category(id,title,order,hash);}
    @Test public void changedAndNewOnlyWithDeletion(){
        Map<Long,Category> local=new HashMap<>();local.put(1L,category(1,"Same",0,"same"));local.put(2L,category(2,"Old",0,"old"));local.put(3L,category(3,"Deleted",0,"deleted"));
        CategoryMergePlan p=CategoryMergePlan.compare(local,Arrays.asList(category(1,"Same",0,"same"),category(2,"New",0,"new"),category(4,"Created",0,"created")));
        assertEquals(2,p.upserts.size());assertEquals(2,p.upserts.get(0).id);assertEquals(4,p.upserts.get(1).id);assertEquals(Collections.singletonList(3L),p.deletes);
    }
    @Test public void unchangedSkipsAllWrites(){
        Category value=category(1,"Same",0,"unchanged");
        CategoryMergePlan p=CategoryMergePlan.compare(Collections.singletonMap(1L,value),Collections.singletonList(value));
        assertTrue(p.upserts.isEmpty());assertTrue(p.deletes.isEmpty());
    }
    @Test public void actualTitleAndOrderChangesCannotHideBehindSameHash(){
        Category local=category(1,"Old",0,"same");
        CategoryMergePlan p=CategoryMergePlan.compare(Collections.singletonMap(1L,local),Collections.singletonList(category(1,"New",2,"same")));
        assertEquals(1,p.upserts.size());
    }
    @Test(expected=IllegalArgumentException.class) public void duplicateRejected(){
        CategoryMergePlan.compare(Collections.emptyMap(),Arrays.asList(category(1,"A",0,"a"),category(1,"B",0,"b")));
    }
    @Test public void corruptMatchingIdIsUpdatedAndCorruptAbsentIdIsDeleted(){
        Category authoritative=category(1,"Restored",0,"valid");
        CategoryMergePlan plan=CategoryMergePlan.compare(Collections.emptyMap(),
            new HashSet<>(Arrays.asList(1L,2L)),Collections.singletonList(authoritative));
        assertEquals(Collections.singletonList(authoritative),plan.upserts);
        assertEquals(Collections.singletonList(2L),plan.deletes);
    }
}
