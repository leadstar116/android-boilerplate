package com.example.shop.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import com.example.shop.R;
import com.example.shop.ShopApplication;
import com.example.shop.presentation.ScreenState;
import com.example.shop.network.NetworkFailure;
import com.example.shop.model.Product;
import com.example.shop.model.Category;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Requires an isolated test profile and seeded Node 20 backend at the debug API URL. */
@RunWith(AndroidJUnit4.class)
public final class CatalogDetailDeviceTest {
    private Instrumentation instrument;
    private NavigationState navigation;
    @Before public void prepare(){
        instrument=InstrumentationRegistry.getInstrumentation();
        navigation=((ShopApplication)instrument.getTargetContext().getApplicationContext()).services().navigation();
        navigation.resetForTests();
    }
    @Test public void seededRowsSearchChipsAndClearActionsAreTruthful() throws Exception {
        CatalogActivity catalog=(CatalogActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),CatalogActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            RecyclerView list=find(catalog.getWindow().getDecorView(),RecyclerView.class);
            EditText search=findDescription(catalog.getWindow().getDecorView(),catalog.getString(R.string.search_products),EditText.class);
            HorizontalScrollView chips=findDescription(catalog.getWindow().getDecorView(),catalog.getString(R.string.filter_category),HorizontalScrollView.class);
            assertNotNull(list);assertNotNull(search);assertNotNull(chips);
            waitFor(()->list.getAdapter().getItemCount()>=3&&list.getAdapter().getItemId(0)==1);
            assertEquals(1,list.getAdapter().getItemId(0));assertEquals(2,list.getAdapter().getItemId(1));
            assertEquals(3,list.getAdapter().getItemId(2));
            for(String label:new String[]{"Electronics","Home & Living","Accessories","Outdoor"})assertNotNull(button(chips,label));
            instrument.runOnMainSync(()->{search.setText("mug");button(chips,"Home & Living").performClick();});
            waitFor(()->((ProductAdapter)list.getAdapter()).size()==4&&list.getAdapter().getItemId(0)==6);
            long[] expected={6,38,70,102};
            for(int i=0;i<expected.length;i++)assertEquals(expected[i],list.getAdapter().getItemId(i));
            assertTrue(button(chips,"Home & Living").isSelected());
            instrument.runOnMainSync(()->{
                View clear=findDescription(catalog.getWindow().getDecorView(),catalog.getString(R.string.clear_search),View.class);
                assertNotNull(clear);clear.performClick();
            });
            waitFor(()->search.getText().length()==0&&button(chips,"Home & Living").isSelected());
            instrument.runOnMainSync(()->button(catalog.getWindow().getDecorView(),catalog.getString(R.string.clear_all_filters)).performClick());
            assertEquals("",search.getText().toString());
            assertTrue(button(chips,catalog.getString(R.string.all_categories)).isSelected());
        }finally{instrument.runOnMainSync(catalog::finishAffinity);}
    }
    @Test public void detailHeroHasSameAspectAcrossLoadingAndLoadedAnd404ClearsPriorProduct() throws Exception {
        CatalogActivity catalog=(CatalogActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),CatalogActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Instrumentation.ActivityMonitor monitor=instrument.addMonitor(ProductDetailActivity.class.getName(),null,false);
        try{
            instrument.runOnMainSync(()->catalog.navigator.product(1));
            ProductDetailActivity detail=(ProductDetailActivity)instrument.waitForMonitorWithTimeout(monitor,5000);
            assertNotNull(detail);
            waitFor(()->find(detail.getWindow().getDecorView(),ProductImageView.class)!=null&&
                textVisible(detail.getWindow().getDecorView(),"Wireless Headphones"));
            ProductImageView loaded=find(detail.getWindow().getDecorView(),ProductImageView.class);
            instrument.waitForIdleSync();
            assertTrue(Math.abs(loaded.getHeight()-loaded.getWidth()/1.28f)<=2);
            final int[] emptyHeight={0};
            instrument.runOnMainSync(()->{
                ProductImageView skeleton=new ProductImageView(detail);skeleton.heroRatio();
                skeleton.measure(View.MeasureSpec.makeMeasureSpec(loaded.getWidth(),View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
                emptyHeight[0]=skeleton.getMeasuredHeight();
            });
            assertEquals(loaded.getHeight(),emptyHeight[0]);
            instrument.runOnMainSync(()->detail.navigator.product(9999));
            waitFor(()->{
                ProductDetailActivity active=resumedDetail();
                return active!=null&&textVisible(active.getWindow().getDecorView(),active.getString(R.string.product_unavailable));
            });
            assertEquals(9999,navigation.current().productId);
        }finally{instrument.removeMonitor(monitor);instrument.runOnMainSync(catalog::finishAffinity);}
    }
    @Test public void newLauncherTaskReconcilesSurvivingRouteWithoutClearingUserData(){
        navigation.select(NavigationState.Tab.EXPLORE);navigation.remote("discover");
        Intent launch=new Intent(instrument.getTargetContext(),CatalogActivity.class);
        launch.setAction(Intent.ACTION_MAIN);launch.addCategory(Intent.CATEGORY_LAUNCHER);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_MULTIPLE_TASK);
        CatalogActivity catalog=(CatalogActivity)instrument.startActivitySync(launch);
        try{
            assertEquals(NavigationState.Tab.SHOP,navigation.current().tab);
            assertEquals(0,navigation.historySize());
            assertTrue(catalog.ownsRoute(navigation.current()));
            instrument.runOnMainSync(catalog::onBackPressed);instrument.waitForIdleSync();
            assertTrue(catalog.isFinishing()||catalog.isDestroyed());
        }finally{instrument.runOnMainSync(catalog::finishAffinity);}
    }
    @Test public void deepSavedAnchorSurvivesRecreationBeforePagedLayout() throws Exception {
        navigation.shop(new NavigationState.ShopAnchor("",0,60,-8));
        Intent intent=new Intent(instrument.getTargetContext(),CatalogActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(AppActivity.EXTRA_NAVIGATION,true)
            .putExtra(AppActivity.EXTRA_NAVIGATION_COMMAND,NavigationState.Command.RESTORE.name());
        CatalogActivity initial=(CatalogActivity)instrument.startActivitySync(intent);
        try{
            instrument.runOnMainSync(initial::recreate);
            waitFor(()->resumedCatalog()!=null&&resumedCatalog()!=initial);
            CatalogActivity current=resumedCatalog();
            RecyclerView list=find(current.getWindow().getDecorView(),RecyclerView.class);
            waitFor(()->((ProductAdapter)list.getAdapter()).size()>60&&
                ((LinearLayoutManager)list.getLayoutManager()).findFirstVisibleItemPosition()==60);
            LinearLayoutManager manager=(LinearLayoutManager)list.getLayoutManager();
            assertEquals(-8,manager.findViewByPosition(60).getTop()-list.getPaddingTop());
            assertEquals(60,navigation.shop().firstVisible);
        }finally{instrument.runOnMainSync(()->{
            CatalogActivity current=resumedCatalog();if(current!=null)current.finishAffinity();else initial.finishAffinity();
        });}
    }
    @Test public void detailOfflineRenderKeepsBackAndShowsTypedRetry() throws Exception {
        CatalogActivity catalog=(CatalogActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),CatalogActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Instrumentation.ActivityMonitor monitor=instrument.addMonitor(ProductDetailActivity.class.getName(),null,false);
        try{
            instrument.runOnMainSync(()->catalog.navigator.product(1));
            ProductDetailActivity detail=(ProductDetailActivity)instrument.waitForMonitorWithTimeout(monitor,5000);
            assertNotNull(detail);
            waitFor(()->textVisible(detail.getWindow().getDecorView(),"Wireless Headphones"));
            instrument.runOnMainSync(()->detail.renderState(ScreenState.offline(null,null,NetworkFailure.Kind.OFFLINE)));
            assertTrue(textVisible(detail.getWindow().getDecorView(),detail.getString(R.string.offline_retry)));
            assertNotNull(button(detail.getWindow().getDecorView(),detail.getString(R.string.retry)));
            assertNotNull(find(detail.getWindow().getDecorView(),ShopAppBar.class));
        }finally{instrument.removeMonitor(monitor);instrument.runOnMainSync(catalog::finishAffinity);}
    }
    @Test public void hiddenCatalogLateEmptyAndCategoryCallbacksCannotReplaceSharedAnchor() throws Exception {
        navigation.shop(new NavigationState.ShopAnchor("mug",2,60,-8));
        Intent intent=new Intent(instrument.getTargetContext(),CatalogActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(AppActivity.EXTRA_NAVIGATION,true)
            .putExtra(AppActivity.EXTRA_NAVIGATION_COMMAND,NavigationState.Command.RESTORE.name());
        CatalogActivity catalog=(CatalogActivity)instrument.startActivitySync(intent);
        Instrumentation.ActivityMonitor monitor=instrument.addMonitor(RemoteActivity.class.getName(),null,false);
        try{
            instrument.runOnMainSync(()->{
                catalog.navigator.open(RemoteActivity.class);
                catalog.renderProducts(ScreenState.<List<Product>>empty(Collections.emptyList()),false,false);
                catalog.renderCategories(Collections.<Category>emptyList(),true,ScreenState.Kind.CONTENT);
            });
            RemoteActivity remote=(RemoteActivity)instrument.waitForMonitorWithTimeout(monitor,5000);
            assertNotNull(remote);
            assertEquals(NavigationState.Tab.EXPLORE,navigation.current().tab);
            assertEquals("mug",navigation.shop().query);
            assertEquals(2,navigation.shop().categoryId);
            assertEquals(60,navigation.shop().firstVisible);
            assertEquals(-8,navigation.shop().offsetPx);
        }finally{instrument.removeMonitor(monitor);instrument.runOnMainSync(catalog::finishAffinity);}
    }
    @Test public void compactCatalogKeepsProductViewportAndMakesFiltersReachable() throws Exception {
        CatalogActivity catalog=(CatalogActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),CatalogActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            RecyclerView list=find(catalog.getWindow().getDecorView(),RecyclerView.class);
            ScrollView panel=find(catalog.getWindow().getDecorView(),ScrollView.class);
            ShopBottomNav nav=find(catalog.getWindow().getDecorView(),ShopBottomNav.class);
            assertNotNull(list);assertNotNull(panel);assertNotNull(nav);
            waitFor(()->list.getHeight()>0&&catalog.root.getHeight()>0);
            int usable=catalog.root.getHeight()-catalog.root.getPaddingTop()-catalog.root.getPaddingBottom();
            boolean compact=usable<catalog.dp(510);
            if(compact){
                Button toggle=button(catalog.getWindow().getDecorView(),catalog.getString(R.string.show_filters));
                assertNotNull(toggle);assertTrue(toggle.getHeight()>=catalog.dp(48));
                assertTrue(list.getHeight()>=catalog.dp(48));
                instrument.runOnMainSync(toggle::performClick);instrument.waitForIdleSync();
                assertEquals(View.VISIBLE,panel.getVisibility());
                assertTrue(panel.getHeight()>0&&list.getHeight()>=catalog.dp(48));
                assertEquals(View.GONE,nav.getVisibility());
                int[] panelLocation=new int[2],listLocation=new int[2];
                panel.getLocationOnScreen(panelLocation);list.getLocationOnScreen(listLocation);
                assertTrue(panelLocation[1]+panel.getHeight()<=listLocation[1]);
                assertNotNull(findDescription(panel,catalog.getString(R.string.search_products),EditText.class));
                assertNotNull(findDescription(panel,catalog.getString(R.string.filter_category),HorizontalScrollView.class));
                assertTrue(panel.canScrollVertically(1)||panel.getChildAt(0).getHeight()<=panel.getHeight());
            }else{
                assertEquals(View.VISIBLE,panel.getVisibility());
                assertTrue(list.getHeight()>=catalog.dp(48));
            }
            assertTrue(list.getAdapter().getItemCount()>0); // status is a recyclable footer, not a fixed sibling.
        }finally{instrument.runOnMainSync(catalog::finishAffinity);}
    }
    private void waitFor(java.util.concurrent.Callable<Boolean> ready) throws Exception {
        long end=android.os.SystemClock.uptimeMillis()+10000;
        while(android.os.SystemClock.uptimeMillis()<end){
            final boolean[] done={false};
            instrument.runOnMainSync(()->{try{done[0]=ready.call();}catch(Exception error){throw new RuntimeException(error);}});
            if(done[0])return;
            Thread.sleep(50);
        }
        fail("Timed out waiting for seeded native state");
    }
    private static boolean textVisible(View root,String value){
        if(root instanceof android.widget.TextView&&value.contentEquals(((android.widget.TextView)root).getText()))return true;
        if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++)if(textVisible(group.getChildAt(i),value))return true;}
        return false;
    }
    private static Button button(View root,String prefix){
        if(root instanceof Button&&((Button)root).getText().toString().startsWith(prefix))return (Button)root;
        if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){
            Button found=button(group.getChildAt(i),prefix);if(found!=null)return found;
        }}
        return null;
    }
    private static <T extends View> T findDescription(View root,String value,Class<T> type){
        if(type.isInstance(root)&&value.equals(root.getContentDescription()))return type.cast(root);
        if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){
            T found=findDescription(group.getChildAt(i),value,type);if(found!=null)return found;
        }}
        return null;
    }
    private static <T extends View> T find(View root,Class<T> type){
        if(type.isInstance(root))return type.cast(root);
        if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){
            T found=find(group.getChildAt(i),type);if(found!=null)return found;
        }}
        return null;
    }
    private static ProductDetailActivity resumedDetail(){
        for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
            if(activity instanceof ProductDetailActivity)return (ProductDetailActivity)activity;
        return null;
    }
    private static CatalogActivity resumedCatalog(){
        for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
            if(activity instanceof CatalogActivity)return (CatalogActivity)activity;
        return null;
    }
}
