package com.example.shop.presentation;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

public class PaginationStateTest {
    @Test public void appendsUniqueItemsAndStopsAtEnd(){
        PaginationState<Integer> pages=new PaginationState<>(Integer::longValue);
        assertTrue(pages.begin());assertFalse(pages.begin());
        assertEquals(2,pages.append(Arrays.asList(1,2),"2"));
        assertTrue(pages.begin());assertEquals(1,pages.append(Arrays.asList(2,3),null));
        assertEquals(Arrays.asList(1,2,3),pages.items());assertTrue(pages.isFinished());assertFalse(pages.begin());
        pages.reset();assertTrue(pages.items().isEmpty());assertTrue(pages.begin());
    }
    @Test public void failureRequiresRetryAndRepeatedCursorStops(){
        PaginationState<Integer> pages=new PaginationState<>(Integer::longValue);
        assertTrue(pages.begin());pages.fail();assertFalse(pages.begin());
        pages.retry();assertTrue(pages.begin());pages.append(Collections.singletonList(1),"1");
        assertTrue(pages.begin());pages.append(Collections.singletonList(1),"1");
        assertTrue(pages.isFinished());
    }
    @Test public void nonconsecutiveCursorCycleAndDuplicateOnlyPageStop(){
        PaginationState<Integer> pages=new PaginationState<>(Integer::longValue);
        pages.begin();pages.append(Collections.singletonList(1),"1");
        pages.begin();pages.append(Collections.singletonList(2),"2");
        pages.begin();pages.append(Collections.singletonList(3),"1");
        assertTrue(pages.isFinished());
        pages.reset();pages.begin();pages.append(Collections.singletonList(1),"1");
        pages.begin();pages.append(Collections.singletonList(1),"2");
        assertTrue(pages.isFinished());
        pages.reset();pages.begin();pages.append(Collections.emptyList(),"still-more");
        assertTrue(pages.isFinished());
    }
    @Test public void itemViewDoesNotCopyEntireCatalogForEveryRead(){
        PaginationState<Integer> pages=new PaginationState<>(Integer::longValue);
        assertSame(pages.items(),pages.items());
    }
}
