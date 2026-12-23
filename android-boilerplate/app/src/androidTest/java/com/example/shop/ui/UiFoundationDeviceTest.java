package com.example.shop.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.graphics.Rect;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.HorizontalScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry;
import androidx.test.runner.lifecycle.Stage;
import com.example.shop.R;
import com.example.shop.data.ThemePreferences;
import com.example.shop.data.ThemeTokens;
import org.junit.Test;
import org.junit.Before;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Prepared for API24/current device execution; never substitutes for rendered device review. */
@RunWith(AndroidJUnit4.class)
public final class UiFoundationDeviceTest {
    @Before public void resetNavigationOnly(){
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        ((com.example.shop.ShopApplication)context.getApplicationContext()).services().navigation().resetForTests();
    }
    @Test public void topLevelBarAndTabsHaveRealTargetsAndSelectedSemantics(){
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
        Activity activity=instrument.startActivitySync(new Intent(instrument.getTargetContext(),CatalogActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            instrument.waitForIdleSync();
            ShopBottomNav nav=find(activity.getWindow().getDecorView(),ShopBottomNav.class);
            ShopAppBar bar=find(activity.getWindow().getDecorView(),ShopAppBar.class);
            assertNotNull(nav);assertNotNull(bar);
            android.content.res.Configuration configuration=activity.getResources().getConfiguration();
            assertEquals(configuration.screenWidthDp<360||configuration.fontScale>=1.8f?2:1,nav.getChildCount());
            int minimum=Math.round(48*activity.getResources().getDisplayMetrics().density);
            assertTrue(bar.getHeight()>=Math.round(56*activity.getResources().getDisplayMetrics().density));
            int found=0,selected=0;
            for(int row=0;row<nav.getChildCount();row++){
                ViewGroup group=(ViewGroup)nav.getChildAt(row);
                for(int index=0;index<group.getChildCount();index++){
                    View item=group.getChildAt(index);found++;
                    assertTrue(item.getHeight()>=minimum);
                    assertTrue(item.getWidth()>=minimum);
                    assertTrue(item.isClickable());assertTrue(item.isFocusable());
                    assertNotNull(item.getContentDescription());
                    if(item.isSelected())selected++;
                }
            }
            assertEquals(4,found);assertEquals(1,selected);
        }finally{instrument.runOnMainSync(activity::finish);}
    }
    @Test public void repeatedSelectedTabTapDoesNotLaunchOrGrowHistory(){
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
        ((com.example.shop.ShopApplication)instrument.getTargetContext().getApplicationContext())
            .services().navigation().select(NavigationState.Tab.SHOP);
        Activity activity=instrument.startActivitySync(new Intent(instrument.getTargetContext(),CatalogActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Instrumentation.ActivityMonitor monitor=instrument.addMonitor(CatalogActivity.class.getName(),null,false);
        try{
            instrument.waitForIdleSync();
            ShopBottomNav nav=find(activity.getWindow().getDecorView(),ShopBottomNav.class);
            int before=((com.example.shop.ShopApplication)activity.getApplication()).services().navigation().historySize();
            instrument.runOnMainSync(()->{View shop=((ViewGroup)nav.getChildAt(0)).getChildAt(0);shop.performClick();shop.performClick();});
            instrument.waitForIdleSync();
            assertEquals(before,((com.example.shop.ShopApplication)activity.getApplication()).services().navigation().historySize());
            assertEquals(0,monitor.getHits());
        }finally{instrument.removeMonitor(monitor);instrument.runOnMainSync(activity::finish);}
    }
    @Test public void actualAppearancePreferencePersistsExactBrightAccent(){
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        ThemePreferences prefs=new ThemePreferences(context);
        int previous=prefs.accent();
        try{
            int bright=prefs.previewAccent("#F9D65C");
            assertEquals(previous,new ThemePreferences(context).accent());
            prefs.setAccent(bright);
            assertEquals(0xfff9d65c,new ThemePreferences(context).accent());
            assertTrue(ThemeTokens.contrastRatio(ThemeTokens.contrast(bright),bright)>=4.5);
            assertTrue(ThemeTokens.contrastRatio(ThemeTokens.essentialOutline(bright,ThemeTokens.CANVAS),ThemeTokens.CANVAS)>=3);
        }finally{prefs.setAccent(previous);}
    }
    @Test public void applyingInsetsTwiceDoesNotAccumulateRootPadding(){
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
        CatalogActivity activity=(CatalogActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),CatalogActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            instrument.waitForIdleSync();
            int[] padding=new int[2];
            instrument.runOnMainSync(()->{
                WindowInsets actual=activity.root.getRootWindowInsets();
                assertNotNull(actual);
                WindowInsets sample=actual.replaceSystemWindowInsets(new Rect(0,24,0,48));
                activity.root.dispatchApplyWindowInsets(sample);
                padding[0]=activity.root.getPaddingTop();
                activity.root.dispatchApplyWindowInsets(sample);
                padding[1]=activity.root.getPaddingTop();
            });
            assertEquals(padding[0],padding[1]);
        }finally{instrument.runOnMainSync(activity::finish);}
    }
    @Test public void childAppBarBackTargetIsAtLeastFortyEightDp(){
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
        ProductDetailActivity activity=(ProductDetailActivity)instrument.startActivitySync(
            new Intent(instrument.getTargetContext(),ProductDetailActivity.class)
                .putExtra(ProductDetailActivity.EXTRA_PRODUCT,1L).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            instrument.waitForIdleSync();
            ShopAppBar bar=find(activity.getWindow().getDecorView(),ShopAppBar.class);
            assertNotNull(bar);
            View back=bar.getChildAt(0);
            int minimum=Math.round(48*activity.getResources().getDisplayMetrics().density);
            assertEquals(View.VISIBLE,back.getVisibility());
            assertTrue(back.getWidth()>=minimum&&back.getHeight()>=minimum);
            assertEquals(activity.getString(R.string.back),back.getContentDescription().toString());
        }finally{instrument.runOnMainSync(activity::finish);}
    }
    @Test public void productChildBackKeepsTheCatalogActivityAlive(){
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
        ((com.example.shop.ShopApplication)instrument.getTargetContext().getApplicationContext())
            .services().navigation().select(NavigationState.Tab.SHOP);
        CatalogActivity catalog=(CatalogActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),CatalogActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Instrumentation.ActivityMonitor monitor=instrument.addMonitor(ProductDetailActivity.class.getName(),null,false);
        ProductDetailActivity detail=null;
        try{
            instrument.runOnMainSync(()->catalog.navigator.product(1L));
            detail=(ProductDetailActivity)instrument.waitForMonitorWithTimeout(monitor,5000);
            assertNotNull(detail);
            ProductDetailActivity child=detail;
            instrument.runOnMainSync(child::onBackPressed);
            instrument.waitForIdleSync();
            assertEquals(NavigationState.Tab.SHOP,((com.example.shop.ShopApplication)catalog.getApplication())
                .services().navigation().current().tab);
            assertFalse(catalog.isDestroyed());
        }finally{
            instrument.removeMonitor(monitor);
            ProductDetailActivity child=detail;
            if(child!=null)instrument.runOnMainSync(child::finish);
            instrument.runOnMainSync(catalog::finish);
        }
    }
    @Test public void namedSwatchesRenderTheirOwnColorsAndSharedActionsShowDisabledState(){
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
        NavigationState nav=((com.example.shop.ShopApplication)instrument.getTargetContext().getApplicationContext()).services().navigation();
        nav.select(NavigationState.Tab.SETTINGS);
        SettingsActivity activity=(SettingsActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),SettingsActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            instrument.waitForIdleSync();
            int[] colors=ThemeTokens.predefinedAccents();
            int[] names={R.string.forest,R.string.ocean,R.string.violet,R.string.amber,R.string.rose,R.string.slate};
            for(int i=0;i<colors.length;i++){
                Button swatch=findButton(activity.getWindow().getDecorView(),activity.getString(names[i]));
                assertNotNull(swatch);
                assertEquals(colors[i],sampleFill(swatch));
                assertEquals(colors[i]==new ThemePreferences(activity).accent(),swatch.isSelected());
                assertTrue(swatch.getHeight()>=Math.round(48*activity.getResources().getDisplayMetrics().density));
                assertTrue(swatch.getContentDescription().length()>0);
            }
            Button disabled=activity.button("Action",true,()->{});
            instrument.runOnMainSync(()->disabled.setEnabled(false));
            assertEquals(ThemeTokens.DISABLED_SURFACE,sampleFill(disabled));
            assertEquals(ThemeTokens.DISABLED_TEXT,disabled.getCurrentTextColor());
            Button focused=activity.button("Focus",false,()->{});
            instrument.runOnMainSync(()->{activity.root.addView(focused);focused.setFocusableInTouchMode(true);focused.requestFocus();});
            instrument.waitForIdleSync();
            assertTrue(focused.isFocused());
            assertTrue(ThemeTokens.contrastRatio(sampleEdge(focused),ThemeTokens.SURFACE)>=3);
        }finally{instrument.runOnMainSync(activity::finishAffinity);}
    }
    @Test public void nestedCatalogCommandsRestoreVisibleQueryCategoryAndOffset() throws Exception{
        // Run with the seeded Node 20 fixture reachable at the debug SHOP_API_URL.
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
        CatalogActivity catalog=(CatalogActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),CatalogActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            RecyclerView list=find(catalog.getWindow().getDecorView(),RecyclerView.class);
            EditText search=findByDescription(catalog.getWindow().getDecorView(),catalog.getString(R.string.search_products),EditText.class);
            HorizontalScrollView category=findByDescription(catalog.getWindow().getDecorView(),catalog.getString(R.string.filter_category),HorizontalScrollView.class);
            assertNotNull(list);assertNotNull(search);assertNotNull(category);
            instrument.runOnMainSync(()->search.setText("Edition"));
            waitUntil(()->((ProductAdapter)list.getAdapter()).size()>12);
            LinearLayoutManager manager=(LinearLayoutManager)list.getLayoutManager();
            instrument.runOnMainSync(()->manager.scrollToPositionWithOffset(10,-7));instrument.waitForIdleSync();
            int before=catalog.pageCallCount();
            instrument.runOnMainSync(()->catalog.navigator.catalog(4));
            waitUntil(()->selectedButton(category,"Outdoor")&&((ProductAdapter)list.getAdapter()).size()>8);
            instrument.runOnMainSync(()->manager.scrollToPositionWithOffset(4,-3));instrument.waitForIdleSync();
            instrument.runOnMainSync(()->catalog.navigator.catalog(2));
            waitUntil(()->selectedButton(category,"Home & Living")&&((ProductAdapter)list.getAdapter()).size()>8);
            instrument.runOnMainSync(()->manager.scrollToPositionWithOffset(7,-5));instrument.waitForIdleSync();
            instrument.runOnMainSync(catalog::onBackPressed);
            waitUntil(()->selectedButton(category,"Outdoor")&&((ProductAdapter)list.getAdapter()).size()>8);
            instrument.waitForIdleSync();
            assertEquals("",search.getText().toString());
            assertEquals(4,manager.findFirstVisibleItemPosition());
            instrument.runOnMainSync(catalog::onBackPressed);
            waitUntil(()->"Edition".equals(search.getText().toString())&&((ProductAdapter)list.getAdapter()).size()>12);
            instrument.waitForIdleSync();
            assertTrue(findButton(category,catalog.getString(R.string.all_categories)).isSelected());
            assertEquals(10,manager.findFirstVisibleItemPosition());
            assertEquals(-7,manager.findViewByPosition(10).getTop()-list.getPaddingTop());
            assertTrue(catalog.pageCallCount()>=before+2);
            int stable=catalog.pageCallCount();
            instrument.runOnMainSync(()->catalog.navigateTab(NavigationState.Tab.SHOP));instrument.waitForIdleSync();
            assertEquals(stable,catalog.pageCallCount());
            Instrumentation.ActivityMonitor product=instrument.addMonitor(ProductDetailActivity.class.getName(),null,false);
            try{
                instrument.runOnMainSync(()->catalog.navigator.product(1));
                ProductDetailActivity detail=(ProductDetailActivity)instrument.waitForMonitorWithTimeout(product,5000);
                assertNotNull(detail);
                instrument.runOnMainSync(detail::onBackPressed);instrument.waitForIdleSync();
                assertEquals(stable,catalog.pageCallCount());
                assertEquals("Edition",search.getText().toString());
                assertEquals(10,manager.findFirstVisibleItemPosition());
                assertEquals(-7,manager.findViewByPosition(10).getTop()-list.getPaddingTop());
            }finally{instrument.removeMonitor(product);}
        }finally{instrument.runOnMainSync(catalog::finishAffinity);}
    }
    @Test public void remotePageBackAndTabReturnsKeepControllerAndRejectStaleHostTap() throws Exception{
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
        NavigationState nav=((com.example.shop.ShopApplication)instrument.getTargetContext().getApplicationContext()).services().navigation();
        nav.select(NavigationState.Tab.EXPLORE);
        RemoteActivity remote=(RemoteActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),RemoteActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            int refreshes=remote.refreshCallCount();
            instrument.runOnMainSync(()->remote.navigator.screen("discover"));instrument.waitForIdleSync();
            assertEquals("discover",nav.current().pageId);
            assertEquals(refreshes,remote.refreshCallCount());
            Instrumentation.ActivityMonitor settings=instrument.addMonitor(SettingsActivity.class.getName(),null,false);
            try{
                instrument.runOnMainSync(()->remote.navigator.open(SettingsActivity.class));
                SettingsActivity screen=(SettingsActivity)instrument.waitForMonitorWithTimeout(settings,5000);
                assertNotNull(screen);
                instrument.runOnMainSync(()->remote.navigator.product(1));
                assertEquals(NavigationState.Tab.SETTINGS,nav.current().tab);
                instrument.runOnMainSync(screen::onBackPressed);instrument.waitForIdleSync();
                assertEquals("discover",nav.current().pageId);
                assertEquals(refreshes,remote.refreshCallCount());
                Instrumentation.ActivityMonitor accountMonitor=instrument.addMonitor(AuthActivity.class.getName(),null,false);
                try{
                    instrument.runOnMainSync(()->remote.navigator.open(AuthActivity.class));
                    AuthActivity account=(AuthActivity)instrument.waitForMonitorWithTimeout(accountMonitor,5000);
                    assertNotNull(account);
                    instrument.runOnMainSync(account::onBackPressed);instrument.waitForIdleSync();
                    assertEquals("discover",nav.current().pageId);
                }finally{instrument.removeMonitor(accountMonitor);}
                Instrumentation.ActivityMonitor productMonitor=instrument.addMonitor(ProductDetailActivity.class.getName(),null,false);
                try{
                    instrument.runOnMainSync(()->remote.navigator.product(1));
                    ProductDetailActivity product=(ProductDetailActivity)instrument.waitForMonitorWithTimeout(productMonitor,5000);
                    assertNotNull(product);
                    instrument.runOnMainSync(product::onBackPressed);instrument.waitForIdleSync();
                    assertEquals("discover",nav.current().pageId);
                    assertEquals(refreshes,remote.refreshCallCount());
                }finally{instrument.removeMonitor(productMonitor);}
                assertTrue(countActivities(RemoteActivity.class)<=1);
                assertTrue(countActivities(SettingsActivity.class)<=1);
                assertTrue(countActivities(AuthActivity.class)<=1);
                assertTrue(countActivities(ProductDetailActivity.class)<=1);
            }finally{instrument.removeMonitor(settings);}
        }finally{instrument.runOnMainSync(remote::finishAffinity);}
    }
    @Test public void signedOutRegisterChoiceSurvivesOrdinaryRecreation() throws Exception{
        // Use a fresh isolated test profile without an existing authenticated session.
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
        NavigationState nav=((com.example.shop.ShopApplication)instrument.getTargetContext().getApplicationContext()).services().navigation();
        nav.select(NavigationState.Tab.ACCOUNT);
        AuthActivity account=(AuthActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),AuthActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            waitUntil(()->findButton(account.getWindow().getDecorView(),account.getString(R.string.create_account))!=null);
            Button toggle=findButton(account.getWindow().getDecorView(),account.getString(R.string.create_account));
            instrument.runOnMainSync(()->toggle.performClick());instrument.waitForIdleSync();
            assertTrue(nav.registerMode());
            assertNotNull(findText(account.getWindow().getDecorView(),account.getString(R.string.create_account_title)));
            instrument.runOnMainSync(account::recreate);instrument.waitForIdleSync();
            assertTrue(nav.registerMode());
            waitUntil(()->{
                AuthActivity restored=resumed(AuthActivity.class);
                return restored!=null&&findText(restored.getWindow().getDecorView(),restored.getString(R.string.create_account_title))!=null;
            });
        }finally{instrument.runOnMainSync(()->{
            AuthActivity live=resumed(AuthActivity.class);
            if(live!=null)live.finishAffinity();else account.finishAffinity();
        });}
    }
    @Test public void remoteDirectoryAndPageOffsetsSurviveRecreationAndNestedBack() throws Exception{
        // Fixture: publish >=20 directory pages including a long "long-guide" page and "about".
        Instrumentation instrument=InstrumentationRegistry.getInstrumentation();
        NavigationState nav=((com.example.shop.ShopApplication)instrument.getTargetContext().getApplicationContext()).services().navigation();
        nav.select(NavigationState.Tab.EXPLORE);
        RemoteActivity initial=(RemoteActivity)instrument.startActivitySync(new Intent(instrument.getTargetContext(),RemoteActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            RecyclerView directory=find(initial.getWindow().getDecorView(),RecyclerView.class);
            assertNotNull(directory);
            waitUntil(()->directory.getAdapter().getItemCount()>=20);
            LinearLayoutManager manager=(LinearLayoutManager)directory.getLayoutManager();
            instrument.runOnMainSync(()->manager.scrollToPositionWithOffset(12,-9));instrument.waitForIdleSync();
            instrument.runOnMainSync(initial::recreate);instrument.waitForIdleSync();
            waitUntil(()->resumed(RemoteActivity.class)!=null&&resumed(RemoteActivity.class)!=initial);
            RemoteActivity restored=resumedOnMain(RemoteActivity.class);
            RecyclerView list=find(restored.getWindow().getDecorView(),RecyclerView.class);
            waitUntil(()->list.getAdapter().getItemCount()>=20);
            instrument.waitForIdleSync();
            assertEquals(12,((LinearLayoutManager)list.getLayoutManager()).findFirstVisibleItemPosition());
            assertEquals(-9,((LinearLayoutManager)list.getLayoutManager()).findViewByPosition(12).getTop()-list.getPaddingTop());
            int refreshes=restored.refreshCallCount();
            instrument.runOnMainSync(()->restored.navigator.screen("long-guide"));instrument.waitForIdleSync();
            ScrollView page=find(restored.getWindow().getDecorView(),ScrollView.class);
            waitUntil(()->page.getChildAt(0).getHeight()>page.getHeight()+120);
            instrument.runOnMainSync(()->page.scrollTo(0,120));instrument.waitForIdleSync();
            instrument.runOnMainSync(()->restored.navigator.screen("about"));instrument.waitForIdleSync();
            instrument.runOnMainSync(restored::onBackPressed);instrument.waitForIdleSync();
            waitUntil(()->page.getScrollY()==120);
            instrument.runOnMainSync(restored::onBackPressed);instrument.waitForIdleSync();
            assertEquals(12,((LinearLayoutManager)list.getLayoutManager()).findFirstVisibleItemPosition());
            assertEquals(refreshes,restored.refreshCallCount());
        }finally{instrument.runOnMainSync(()->{
            RemoteActivity live=resumed(RemoteActivity.class);
            if(live!=null)live.finishAffinity();else initial.finishAffinity();
        });}
    }
    private static <T extends Activity> T resumedOnMain(Class<T> type){
        final Activity[] result={null};
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->result[0]=resumed(type));
        return type.cast(result[0]);
    }
    private static int sampleFill(Button button){
        final int[] sampled=new int[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->sampled[0]=sampleOnMain(button,8));
        return sampled[0];
    }
    private static int sampleEdge(Button button){
        final int[] sampled=new int[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(()->sampled[0]=sampleOnMain(button,-1));
        return sampled[0];
    }
    private static int sampleOnMain(Button button,int x){
        int width=button.getWidth()>0?button.getWidth():280,height=button.getHeight()>0?button.getHeight():56;
        button.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        button.layout(0,0,width,height);
        Bitmap bitmap=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        try{
            button.draw(new Canvas(bitmap));
            if(x>=0)return bitmap.getPixel(Math.min(x,width-1),height/2);
            int color=ThemeTokens.SURFACE;
            int limit=Math.min(width,Math.max(2,Math.round(4*button.getResources().getDisplayMetrics().density)));
            for(int at=0;at<limit;at++){
                int candidate=bitmap.getPixel(at,height/2);
                if(ThemeTokens.contrastRatio(candidate,ThemeTokens.SURFACE)>ThemeTokens.contrastRatio(color,ThemeTokens.SURFACE))color=candidate;
            }
            return color;
        }
        finally{bitmap.recycle();}
    }
    private static void waitUntil(java.util.concurrent.Callable<Boolean> condition) throws Exception{
        long until=android.os.SystemClock.uptimeMillis()+10000;
        while(android.os.SystemClock.uptimeMillis()<until){
            final boolean[] success={false};final Exception[] failure={null};
            InstrumentationRegistry.getInstrumentation().runOnMainSync(()->{
                try{success[0]=condition.call();}catch(Exception error){failure[0]=error;}
            });
            if(failure[0]!=null)throw failure[0];
            if(success[0])return;
            Thread.sleep(50);
        }
        fail("Timed out waiting for seeded fixture or UI state");
    }
    private static Button findButton(View root,String prefix){
        if(root instanceof Button&&((Button)root).getText().toString().startsWith(prefix))return (Button)root;
        if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){Button found=findButton(group.getChildAt(i),prefix);if(found!=null)return found;}
        }
        return null;
    }
    private static boolean selectedButton(View root,String prefix){Button button=findButton(root,prefix);return button!=null&&button.isSelected();}
    private static android.widget.TextView findText(View root,String exact){
        if(root instanceof android.widget.TextView&&exact.contentEquals(((android.widget.TextView)root).getText()))return (android.widget.TextView)root;
        if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){android.widget.TextView found=findText(group.getChildAt(i),exact);if(found!=null)return found;}
        }
        return null;
    }
    private static <T extends View> T findByDescription(View root,String description,Class<T> type){
        if(type.isInstance(root)&&description.equals(root.getContentDescription()))return type.cast(root);
        if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){T found=findByDescription(group.getChildAt(i),description,type);if(found!=null)return found;}
        }
        return null;
    }
    private static <T extends Activity> T resumed(Class<T> type){
        for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED))
            if(type.isInstance(activity))return type.cast(activity);
        return null;
    }
    private static int countActivities(Class<? extends Activity> type){
        int count=0;
        for(Stage stage:new Stage[]{Stage.CREATED,Stage.STARTED,Stage.RESUMED,Stage.PAUSED,Stage.STOPPED})
            for(Activity activity:ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(stage))
                if(type.isInstance(activity))count++;
        return count;
    }
    private static <T extends View> T find(View root,Class<T> type){
        if(type.isInstance(root))return type.cast(root);
        if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                T found=find(group.getChildAt(i),type);if(found!=null)return found;
            }
        }
        return null;
    }
}
