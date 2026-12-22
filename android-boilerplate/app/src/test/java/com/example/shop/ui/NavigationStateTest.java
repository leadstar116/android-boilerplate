package com.example.shop.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class NavigationStateTest {
    @Test public void repeatedTabsAndChildBackAreDeterministic(){
        NavigationState nav=new NavigationState();
        assertFalse(nav.select(NavigationState.Tab.SHOP));
        assertTrue(nav.select(NavigationState.Tab.EXPLORE));
        assertFalse(nav.select(NavigationState.Tab.EXPLORE));
        assertEquals(1,nav.historySize());
        assertTrue(nav.remote("about-us"));
        assertFalse(nav.remote("about-us"));
        assertTrue(nav.product(42));
        assertFalse(nav.product(42));
        assertEquals(NavigationState.Kind.REMOTE,nav.back().kind);
        assertEquals(NavigationState.Tab.EXPLORE,nav.back().tab);
        assertEquals(NavigationState.Tab.SHOP,nav.back().tab);
        assertNull(nav.back());
        assertFalse(nav.remote("../unsafe"));
        assertFalse(nav.product(0));
    }
    @Test public void catalogActionClearsRouteButBackRestoresPriorShopAnchor(){
        NavigationState nav=new NavigationState();
        NavigationState.ShopAnchor original=new NavigationState.ShopAnchor("coffee",9,23,-12);
        nav.shop(original);
        assertTrue(nav.catalog(4));
        assertEquals(4,nav.current().categoryId);
        assertFalse(nav.select(NavigationState.Tab.SHOP));
        nav.shop(new NavigationState.ShopAnchor("",4,0,0));
        assertEquals(NavigationState.Tab.SHOP,nav.back().tab);
        assertSame(original,nav.shop());
    }
    @Test public void capEvictsOldestAndFallsBackToShop(){
        NavigationState nav=new NavigationState();
        for(int i=1;i<=30;i++)assertTrue(nav.product(i));
        assertEquals(NavigationState.MAX_HISTORY,nav.historySize());
        for(int i=0;i<NavigationState.MAX_HISTORY;i++)assertNotNull(nav.back());
        assertEquals(NavigationState.Tab.SHOP,nav.back().tab);
        assertNull(nav.back());
    }
    @Test public void snapshotRestoresOnlyFreshStateAndMinimalKeys(){
        NavigationState nav=new NavigationState();
        nav.shop(new NavigationState.ShopAnchor("tea",7,12,3));
        nav.directoryPosition(8);nav.registerMode(true);
        nav.select(NavigationState.Tab.ACCOUNT);nav.remote("terms");
        NavigationState.Snapshot saved=nav.snapshot();
        NavigationState restored=new NavigationState();restored.restoreIfFresh(saved);
        assertEquals("terms",restored.current().pageId);
        assertEquals("tea",restored.shop().query);
        assertEquals(8,restored.directoryPosition());
        assertTrue(restored.registerMode());
        restored.select(NavigationState.Tab.SETTINGS);
        restored.restoreIfFresh(saved);
        assertEquals(NavigationState.Tab.SETTINGS,restored.current().tab);
    }
    @Test public void serializedSnapshotRestoresRemoteParentWithoutLoadedData() throws Exception{
        NavigationState nav=new NavigationState();
        nav.select(NavigationState.Tab.EXPLORE);nav.remote("returns");nav.remote("shipping");
        java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
        try(java.io.ObjectOutputStream out=new java.io.ObjectOutputStream(bytes)){out.writeObject(nav.snapshot());}
        NavigationState.Snapshot saved;
        try(java.io.ObjectInputStream in=new java.io.ObjectInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))){
            saved=(NavigationState.Snapshot)in.readObject();
        }
        NavigationState restored=new NavigationState();restored.restoreIfFresh(saved);
        assertEquals("shipping",restored.current().pageId);
        assertEquals("returns",restored.back().pageId);
        assertEquals(NavigationState.Tab.EXPLORE,restored.back().tab);
        assertEquals(NavigationState.Tab.SHOP,restored.back().tab);
    }
    @Test public void invalidResourcesDoNotChangeCurrentRoute(){
        NavigationState nav=new NavigationState();
        assertFalse(nav.remote(null));assertFalse(nav.remote(""));assertFalse(nav.remote("../shop"));
        assertFalse(nav.remote("A"));assertFalse(nav.product(-1));assertFalse(nav.catalog(-1));
        assertEquals(NavigationState.Tab.SHOP,nav.current().tab);
        assertEquals(0,nav.historySize());
    }
    @Test public void laterActivitySnapshotWinsDuringTaskProcessRestore(){
        NavigationState original=new NavigationState();
        NavigationState.Snapshot underlying=original.snapshot();
        original.product(9);
        NavigationState.Snapshot foreground=original.snapshot();
        NavigationState fresh=new NavigationState();
        fresh.restoreIfFresh(underlying);
        fresh.restoreIfFresh(foreground);
        assertEquals(9,fresh.current().productId);
        fresh.select(NavigationState.Tab.SETTINGS);
        fresh.restoreIfFresh(foreground);
        assertEquals(NavigationState.Tab.SETTINGS,fresh.current().tab);
    }
    @Test public void tabReturnToImmediatePredecessorCoalescesHistory(){
        NavigationState nav=new NavigationState();
        nav.select(NavigationState.Tab.EXPLORE);
        assertEquals(1,nav.historySize());
        nav.select(NavigationState.Tab.SHOP);
        assertEquals(0,nav.historySize());
        assertEquals(NavigationState.Tab.SHOP,nav.current().tab);
        assertNull(nav.back());
    }
}
