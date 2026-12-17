package com.example.shop.data;
import com.example.shop.model.Category;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class CategoryMergePlanTest {
    private Category category(long id,String hash){return new Category(id,"Category "+id,0,hash);}
    @Test public void changedAndNewOnlyWithDeletion(){
        Map<Long,String> local=new HashMap<>();local.put(1L,"same");local.put(2L,"old");local.put(3L,"deleted");
        CategoryMergePlan p=CategoryMergePlan.compare(local,Arrays.asList(category(1,"same"),category(2,"new"),category(4,"created")));
        assertEquals(2,p.upserts.size());assertEquals(2,p.upserts.get(0).id);assertEquals(4,p.upserts.get(1).id);assertEquals(Collections.singletonList(3L),p.deletes);
    }
    @Test public void unchangedSkipsAllWrites(){
        CategoryMergePlan p=CategoryMergePlan.compare(Collections.singletonMap(1L,"unchanged"),Collections.singletonList(category(1,"unchanged")));
        assertTrue(p.upserts.isEmpty());assertTrue(p.deletes.isEmpty());
    }
    @Test(expected=IllegalArgumentException.class) public void duplicateRejected(){
        CategoryMergePlan.compare(Collections.emptyMap(),Arrays.asList(category(1,"a"),category(1,"b")));
    }
}
