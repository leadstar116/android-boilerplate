package com.example.shop.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.graphics.Rect;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.shop.R;
import com.example.shop.data.ThemePreferences;
import com.example.shop.data.ThemeTokens;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Prepared for API24/current device execution; never substitutes for rendered device review. */
@RunWith(AndroidJUnit4.class)
public final class UiFoundationDeviceTest {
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
