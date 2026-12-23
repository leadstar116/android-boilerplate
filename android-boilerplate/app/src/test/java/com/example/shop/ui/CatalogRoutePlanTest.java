package com.example.shop.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogRoutePlanTest {
    @Test public void restoredLiveShopUsesAnchorWithoutAnotherFirstPageRequest(){
        NavigationState.ShopAnchor saved=new NavigationState.ShopAnchor("Electronics",0,10,-7);
        CatalogRoutePlan plan=CatalogRoutePlan.decide(NavigationState.Command.RESTORE,saved,"Electronics",0,20);
        assertFalse(plan.filterRequest);assertTrue(plan.scrollLoaded);
        assertSame(saved,plan.target);
    }
    @Test public void restoredChangedFilterLoadsOnceAndKeepsQueryAndOffset(){
        NavigationState.ShopAnchor saved=new NavigationState.ShopAnchor("coffee",4,3,-5);
        CatalogRoutePlan plan=CatalogRoutePlan.decide(NavigationState.Command.RESTORE,saved,"",2,20);
        assertTrue(plan.filterRequest);assertFalse(plan.scrollLoaded);
        assertEquals("coffee",plan.target.query);assertEquals(4,plan.target.categoryId);
        assertEquals(3,plan.target.firstVisible);assertEquals(-5,plan.target.offsetPx);
    }
    @Test public void explicitCategoryCommandStartsBlankAtTop(){
        NavigationState.ShopAnchor fresh=new NavigationState.ShopAnchor("",2,0,0);
        CatalogRoutePlan plan=CatalogRoutePlan.decide(NavigationState.Command.APPLY_CATEGORY,fresh,"coffee",2,20);
        assertTrue(plan.filterRequest);assertEquals("",plan.target.query);assertEquals(0,plan.target.firstVisible);
        try{
            CatalogRoutePlan.decide(NavigationState.Command.APPLY_CATEGORY,
                new NavigationState.ShopAnchor("coffee",2,3,-5),"coffee",2,20);
            fail("Replayed a saved filter as a new command");
        }catch(IllegalArgumentException expected){}
    }
}
