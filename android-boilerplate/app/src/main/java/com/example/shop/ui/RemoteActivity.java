package com.example.shop.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.shop.R;
import com.example.shop.presentation.Cancellable;
import com.example.shop.presentation.RemoteController;
import com.example.shop.presentation.ScreenLoader;
import com.example.shop.presentation.ScreenState;
import com.example.shop.update.ScreenManifest;

public final class RemoteActivity extends AppActivity {
    static final String EXTRA_SCREEN="screen_id";
    private LinearLayout content;
    private RecyclerView directory;
    private ScrollView pageScroll;
    private RemotePageAdapter pageAdapter;
    private RemoteBlockRenderer blockRenderer;
    private StateView stateView;
    private String pageId;
    private RemoteController controller;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();titleBar(getString(R.string.explore));pageId=getIntent().getStringExtra(EXTRA_SCREEN);
        stateView=new StateView(this,()->controller.refresh());fill(root,stateView);
        FrameLayout host=new FrameLayout(this);root.addView(host,new LinearLayout.LayoutParams(-1,0,1));
        directory=new RecyclerView(this);directory.setLayoutManager(new LinearLayoutManager(this));
        pageAdapter=new RemotePageAdapter(this,navigator);directory.setAdapter(pageAdapter);
        host.addView(directory,new FrameLayout.LayoutParams(-1,-1));
        pageScroll=new ScrollView(this);pageScroll.setFillViewport(true);content=vertical();
        pageScroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        host.addView(pageScroll,new FrameLayout.LayoutParams(-1,-1));
        blockRenderer=new RemoteBlockRenderer(this,navigator);
        controller=new RemoteController(new RemoteController.Port(){
            @Override public Cancellable cached(ScreenLoader.Callback<ScreenManifest> done){
                return tasks.call(services.screens()::cached,done);
            }
            @Override public Cancellable refresh(ScreenLoader.Callback<ScreenManifest> done){
                return tasks.call(services.screens()::refresh,done);
            }
        },this::renderState);
        controller.start();
    }
    private void renderState(ScreenState<ScreenManifest> state){
        if(state.data!=null)render(state.data);
        else {content.removeAllViews();pageAdapter.submit(java.util.Collections.emptyList());}
        String message=null;
        if(state.kind==ScreenState.Kind.LOADING)message=getString(R.string.checking_updates);
        else if(state.kind==ScreenState.Kind.CONTENT)message=getString(R.string.content_updated);
        else if(state.kind==ScreenState.Kind.OFFLINE||state.kind==ScreenState.Kind.ERROR)
            message=getString("unsupported".equals(state.message)?
                (state.data==null?R.string.pages_unsupported_empty:R.string.pages_unsupported):
                "validation".equals(state.message)?
                (state.data==null?R.string.pages_invalid_empty:R.string.pages_invalid):
                state.data==null?R.string.pages_load_error:R.string.using_saved_pages);
        stateView.show(state.kind,message,state.failure);
    }
    private void render(ScreenManifest manifest){
        content.removeAllViews();
        if(pageId==null){
            pageScroll.setVisibility(View.GONE);directory.setVisibility(View.VISIBLE);
            pageAdapter.submit(manifest.pages.values());
            if(manifest.pages.isEmpty()){
                directory.setVisibility(View.GONE);pageScroll.setVisibility(View.VISIBLE);
                fill(content,text(getString(R.string.no_pages),16,MUTED,false));
            }
            return;
        }
        directory.setVisibility(View.GONE);pageScroll.setVisibility(View.VISIBLE);
        ScreenManifest.Page page=manifest.pages.get(pageId);
        if(page==null){
            fill(content,text(getString(R.string.page_missing),16,MUTED,false));
            fill(content,button(getString(R.string.explore),true,()->navigator.screen(null)));return;
        }
        fill(content,text(page.title,24,INK,true));space(content,14);
        for(ScreenManifest.Block block:page.blocks){
            blockRenderer.draw(block,content);
            space(content,14);
        }
    }
    @Override protected void onDestroy(){controller.close();super.onDestroy();}
}
