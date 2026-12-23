package com.example.shop.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public final class CatalogAnchorCoordinatorTest {
    @Test public void slowPagesAndTransientSkeletonNeverReplaceDesiredRow(){
        CatalogAnchorCoordinator state=new CatalogAnchorCoordinator();
        NavigationState.ShopAnchor wanted=new NavigationState.ShopAnchor("mug",2,73,-11);
        state.restore(wanted);
        assertEquals(CatalogAnchorCoordinator.Step.WAIT,state.step("mug",2,0,true,false));
        assertSame(wanted,state.capture("mug",2,0,0));
        assertEquals(CatalogAnchorCoordinator.Step.MORE,state.step("mug",2,20,true,true));
        assertEquals(CatalogAnchorCoordinator.Step.MORE,state.step("mug",2,60,true,true));
        assertEquals(CatalogAnchorCoordinator.Step.POSITION,state.step("mug",2,80,true,true));
        assertEquals(73,state.position(80));assertEquals(-11,state.offset(80));
        assertSame(wanted,state.capture("mug",2,0,0));
        state.positioned();assertEquals(5,state.capture("mug",2,5,-3).firstVisible);
    }
    @Test public void terminalShortAndEmptyListsClampWithoutAnotherCursor(){
        CatalogAnchorCoordinator state=new CatalogAnchorCoordinator();
        state.restore(new NavigationState.ShopAnchor("",0,73,-11));
        assertEquals(CatalogAnchorCoordinator.Step.POSITION,state.step("",0,4,false,true));
        assertEquals(3,state.position(4));assertEquals(0,state.offset(4));
        state.restore(new NavigationState.ShopAnchor("",0,73,-11));
        assertEquals(CatalogAnchorCoordinator.Step.EMPTY,state.step("",0,0,false,true));
    }
    @Test public void changedFilterInvalidatesOldTargetButSameFilterKeepsIt(){
        CatalogAnchorCoordinator state=new CatalogAnchorCoordinator();
        state.restore(new NavigationState.ShopAnchor("old",2,23,-7));
        assertEquals(CatalogAnchorCoordinator.Step.NONE,state.step("new",2,0,true,false));
        assertNull(state.desired());
    }
    @Test public void failedAppendCannotClampAndStalePostedGeometryCannotComplete(){
        CatalogAnchorCoordinator state=new CatalogAnchorCoordinator();
        NavigationState.ShopAnchor wanted=new NavigationState.ShopAnchor("mug",2,60,-8);
        state.restore(wanted);
        assertNull(state.ticket("mug",2,30,false,false,2,30));
        assertEquals(CatalogAnchorCoordinator.Step.MORE,state.step("mug",2,30,true,true));
        assertSame(wanted,state.capture("mug",2,0,0));
        CatalogAnchorCoordinator.Ticket first=state.ticket("mug",2,61,true,true,3,61);
        assertNotNull(first);
        assertFalse(state.complete(first,"mug",2,4,60,61,-8,true,false));
        assertFalse(state.complete(first,"mug",2,3,60,999,-8,true,false));
        assertFalse(state.complete(first,"mug",2,3,60,61,0,false,false));
        assertSame(wanted,state.desired());
        state.restore(wanted); // re-entry makes any prior post stale even with the same filter.
        assertFalse(state.complete(first,"mug",2,3,60,61,-8,true,false));
        CatalogAnchorCoordinator.Ticket second=state.ticket("mug",2,61,true,true,4,61);
        assertTrue(state.complete(second,"mug",2,4,60,61,-8,true,false));
        assertNull(state.desired());
    }
    @Test public void successfulTerminalClampRequiresRealEndGeometry(){
        CatalogAnchorCoordinator state=new CatalogAnchorCoordinator();
        state.restore(new NavigationState.ShopAnchor("",0,60,-8));
        CatalogAnchorCoordinator.Ticket ticket=state.ticket("",0,30,false,true,7,30);
        assertNotNull(ticket);assertEquals(29,ticket.row);assertEquals(0,ticket.offset);
        assertFalse(state.complete(ticket,"",0,7,29,30,-20,true,false));
        assertTrue(state.complete(ticket,"",0,7,29,30,-20,true,true));
        assertNull(state.desired());
    }
}
