package com.example.shop.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class NavigationStateTest {
    @Test public void accountModeGenerationRejectsOldCompletionEvenAfterModeReturnsToSameValue(){
        NavigationState nav=new NavigationState();
        nav.select(NavigationState.Tab.ACCOUNT);nav.registerMode(true);
        long owner=nav.registerModeGeneration();
        nav.select(NavigationState.Tab.SHOP);nav.select(NavigationState.Tab.ACCOUNT);
        assertEquals(owner,nav.registerModeGeneration());
        nav.registerMode(false);nav.registerMode(true);
        assertTrue(nav.registerMode());assertTrue(nav.registerModeGeneration()>owner);
        NavigationState restored=new NavigationState();restored.restoreIfFresh(nav.snapshot());
        assertEquals(nav.registerModeGeneration(),restored.registerModeGeneration());
        assertTrue(restored.registerMode());
    }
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
    @Test public void nestedCategoryHistoryOwnsEachShopAnchor(){
        NavigationState nav=new NavigationState();
        nav.shop(new NavigationState.ShopAnchor("coffee",9,23,-12));
        assertTrue(nav.catalog(4));
        nav.shop(new NavigationState.ShopAnchor("",4,4,-3));
        assertTrue(nav.catalog(2));
        nav.shop(new NavigationState.ShopAnchor("",2,7,-5));
        nav.back();
        assertEquals(4,nav.shop().categoryId);assertEquals(4,nav.shop().firstVisible);assertEquals(-3,nav.shop().offsetPx);
        nav.back();
        assertEquals("coffee",nav.shop().query);assertEquals(9,nav.shop().categoryId);
        assertEquals(23,nav.shop().firstVisible);assertEquals(-12,nav.shop().offsetPx);
    }
    @Test public void evictedCategoryEntryDoesNotResurrectAnOlderShopAnchor(){
        NavigationState nav=new NavigationState();
        nav.shop(new NavigationState.ShopAnchor("old",9,23,-12));
        nav.catalog(4);
        nav.shop(new NavigationState.ShopAnchor("current",4,7,-5));
        for(int id=1;id<=NavigationState.MAX_HISTORY+1;id++)nav.product(id);
        assertEquals(NavigationState.MAX_HISTORY,nav.historySize());
        for(int i=0;i<NavigationState.MAX_HISTORY;i++)nav.back();
        assertEquals(NavigationState.Tab.SHOP,nav.back().tab);
        assertEquals("current",nav.shop().query);
        assertEquals(4,nav.shop().categoryId);
        assertNull(nav.back());
    }
    @Test public void freshLauncherRootClearsSurvivingTaskRouteButRetainsShopFilter(){
        NavigationState nav=new NavigationState();
        nav.shop(new NavigationState.ShopAnchor("mug",2,23,-7));
        nav.select(NavigationState.Tab.EXPLORE);nav.remote("discover");
        long old=nav.routeGeneration();
        nav.freshLauncherRoot();
        assertEquals(NavigationState.Tab.SHOP,nav.current().tab);
        assertEquals(0,nav.historySize());assertTrue(nav.routeGeneration()>old);
        assertEquals("mug",nav.shop().query);assertEquals(23,nav.shop().firstVisible);
        assertNull(nav.back());
    }
    @Test public void olderSameRouteSnapshotCannotOverwriteNewerAnchor(){
        NavigationState nav=new NavigationState();nav.select(NavigationState.Tab.EXPLORE);
        nav.directoryPosition(2);NavigationState.Snapshot older=nav.snapshot();
        nav.directoryPosition(17);NavigationState.Snapshot newer=nav.snapshot();
        NavigationState fresh=new NavigationState();fresh.restoreIfFresh(newer);fresh.restoreIfFresh(older);
        assertEquals(17,fresh.directoryPosition());
    }
    @Test public void categoryApplyAndBackRestoreAreDifferentCommands(){
        NavigationState nav=new NavigationState();
        nav.shop(new NavigationState.ShopAnchor("coffee",9,23,-12));
        NavigationState.Transition apply=nav.categoryTransition(4);
        assertEquals(NavigationState.Command.APPLY_CATEGORY,apply.command);
        assertEquals("",apply.shop.query);assertEquals(4,apply.shop.categoryId);
        nav.shop(new NavigationState.ShopAnchor("tea",4,5,-3));
        assertTrue(nav.product(11));
        NavigationState.Transition restore=nav.backTransition();
        assertEquals(NavigationState.Command.RESTORE,restore.command);
        assertEquals("tea",restore.shop.query);assertEquals(4,restore.shop.categoryId);
        assertEquals(5,restore.shop.firstVisible);assertEquals(-3,restore.shop.offsetPx);
        restore=nav.backTransition();
        assertEquals(NavigationState.Command.RESTORE,restore.command);
        assertEquals("coffee",restore.shop.query);assertEquals(9,restore.shop.categoryId);
    }
    @Test public void sameCategoryAfterQueryChangeIsNewActionThenRestoresQuery(){
        NavigationState nav=new NavigationState();
        assertNotNull(nav.categoryTransition(4));
        assertNull(nav.categoryTransition(4));
        nav.shop(new NavigationState.ShopAnchor("tea",4,3,-2));
        assertNotNull(nav.categoryTransition(4));
        assertEquals("",nav.shop().query);
        nav.back();assertEquals("tea",nav.shop().query);assertEquals(3,nav.shop().firstVisible);
    }
    @Test public void anchorsAndFormModeAdvanceSnapshotOrder(){
        NavigationState nav=new NavigationState();
        NavigationState.Snapshot old=nav.snapshot();
        nav.shop(new NavigationState.ShopAnchor("coffee",1,8,-7));
        NavigationState.Snapshot shop=nav.snapshot();
        nav.directory(new NavigationState.DirectoryAnchor(17,-4));
        NavigationState.Snapshot directory=nav.snapshot();
        nav.registerMode(true);
        NavigationState.Snapshot register=nav.snapshot();
        nav.remoteScroll("about",29);
        NavigationState.Snapshot remote=nav.snapshot();
        assertTrue(old.revision<shop.revision&&shop.revision<directory.revision&&directory.revision<register.revision&&register.revision<remote.revision);
        NavigationState fresh=new NavigationState();fresh.restoreIfFresh(remote);fresh.restoreIfFresh(old);
        assertEquals("coffee",fresh.shop().query);assertEquals(17,fresh.directory().firstVisible);
        assertEquals(-4,fresh.directory().offsetPx);assertTrue(fresh.registerMode());assertEquals(29,fresh.remoteScroll("about"));
    }
    @Test public void remotePageAndDirectoryOffsetsReturnAcrossProductAndSettings(){
        NavigationState nav=new NavigationState();nav.select(NavigationState.Tab.EXPLORE);
        nav.directory(new NavigationState.DirectoryAnchor(9,-6));nav.remote("about");
        nav.remoteScroll("about",340);nav.product(5);nav.back();
        assertEquals("about",nav.current().pageId);assertEquals(340,nav.remoteScroll("about"));
        nav.select(NavigationState.Tab.SETTINGS);nav.back();
        assertEquals("about",nav.current().pageId);assertEquals(340,nav.remoteScroll("about"));
        nav.back();assertEquals(NavigationState.Tab.EXPLORE,nav.current().tab);
        assertEquals(9,nav.directory().firstVisible);assertEquals(-6,nav.directory().offsetPx);
    }
    @Test public void corruptOrOversizedHistorySnapshotIsIgnored(){
        NavigationState nav=new NavigationState();nav.select(NavigationState.Tab.EXPLORE);
        NavigationState.Snapshot bad=nav.snapshot();bad.history.add(null);
        NavigationState fresh=new NavigationState();fresh.restoreIfFresh(bad);
        assertEquals(NavigationState.Tab.SHOP,fresh.current().tab);
        NavigationState.Snapshot tooMany=nav.snapshot();
        while(tooMany.history.size()<=NavigationState.MAX_HISTORY)tooMany.history.add(tooMany.history.get(0));
        fresh.restoreIfFresh(tooMany);
        assertEquals(0,fresh.historySize());
    }
    @Test public void routeGenerationInvalidatesOldHostButAnchorEditsDoNot(){
        NavigationState nav=new NavigationState();long initial=nav.routeGeneration();
        nav.shop(new NavigationState.ShopAnchor("tea",1,2,-3));
        assertEquals(initial,nav.routeGeneration());
        nav.catalog(4);long category=nav.routeGeneration();
        assertTrue(category>initial);assertFalse(nav.select(NavigationState.Tab.SHOP));
        assertEquals(category,nav.routeGeneration());
        nav.shop(new NavigationState.ShopAnchor("tea",4,2,-3));
        assertTrue(nav.categoryTransition(4)!=null);
        assertTrue(nav.routeGeneration()>category);
    }
}
