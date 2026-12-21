package com.example.shop.data;

import com.example.shop.model.Category;
import com.example.shop.model.CategoryHashV1;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CategoryRowInspectorTest {
    private static Category checked(long id,String title,long order){
        return CategoryRowInspector.verified(id,title,order,CategoryHashV1.recordHash(id,title,(int)order));
    }
    @Test public void rejectsOversizedAndWrongTypedOrderBeforeNarrowing(){
        String zero=CategoryHashV1.recordHash(1,"Valid",0);
        assertEquals(0,(int)4294967296L); // The old getInt path could alias this value.
        assertNull(CategoryRowInspector.verified(1,"Valid",4294967296L,zero));
        assertNull(CategoryRowInspector.verified(1,"Valid",-4294967296L,zero));
        assertNull(CategoryRowInspector.verified(1,"Valid",0.5d,zero));
        assertNull(CategoryRowInspector.verified(1,"Valid","0",zero));
        assertNull(CategoryRowInspector.verified(1,"Valid",null,zero));
    }
    @Test public void rejectsInvalidIdTitleAndHashStorage(){
        String digest=CategoryHashV1.recordHash(1,"Valid",0);
        assertNull(CategoryRowInspector.verified(0,"Valid",0L,digest));
        assertNull(CategoryRowInspector.verified(-1,"Valid",0L,digest));
        assertNull(CategoryRowInspector.verified(CategoryHashV1.MAX_SAFE_ID+1,"Valid",0L,digest));
        assertNull(CategoryRowInspector.verified(1,new byte[]{1},0L,digest));
        assertNull(CategoryRowInspector.verified(1,"\ud800",0L,digest));
        assertNull(CategoryRowInspector.verified(1,"",0L,digest));
        assertNull(CategoryRowInspector.verified(1,"Valid",0L,new byte[]{1}));
        assertNull(CategoryRowInspector.verified(1,"Valid",0L,"not-a-hash"));
        assertNull(CategoryRowInspector.verified(1,"Changed",0L,digest));
    }
    @Test public void acceptsExactBoundaryValues(){
        assertNotNull(checked(1,"Minimum",Integer.MIN_VALUE));
        Category max=checked(CategoryHashV1.MAX_SAFE_ID,"Maximum",Integer.MAX_VALUE);
        assertNotNull(max);assertEquals(Integer.MAX_VALUE,max.sortOrder);
    }
}
