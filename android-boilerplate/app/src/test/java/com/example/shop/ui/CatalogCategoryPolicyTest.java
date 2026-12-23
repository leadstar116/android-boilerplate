package com.example.shop.ui;

import com.example.shop.model.Category;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CatalogCategoryPolicyTest {
    @Test public void cacheAbsenceIsProvisionalAndAuthoritativeAbsenceRemoves(){
        assertEquals(CatalogCategoryPolicy.Resolution.PROVISIONAL,
            CatalogCategoryPolicy.resolve(9,Arrays.asList(new Category(1,"Electronics",0,"")),false));
        assertEquals(CatalogCategoryPolicy.Resolution.REMOVED,
            CatalogCategoryPolicy.resolve(9,Arrays.asList(new Category(1,"Electronics",0,"")),true));
        assertEquals(CatalogCategoryPolicy.Resolution.PRESENT,
            CatalogCategoryPolicy.resolve(1,Arrays.asList(new Category(1,"Electronics",0,"")),true));
        assertEquals(CatalogCategoryPolicy.Resolution.PRESENT,
            CatalogCategoryPolicy.resolve(0,java.util.Collections.emptyList(),true));
    }
}
