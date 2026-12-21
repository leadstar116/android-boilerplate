package com.example.shop.ui;

import android.os.Bundle;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.shop.R;
import com.example.shop.presentation.Cancellable;
import com.example.shop.presentation.RemoteController;
import com.example.shop.presentation.ScreenLoader;
import com.example.shop.presentation.ScreenState;
import com.example.shop.update.ScreenManifest;

public final class RemoteActivity extends AppActivity {
    static final String EXTRA_SCREEN="screen_id";
    private LinearLayout content;
    private StateView stateView;
    private String pageId;
    private RemoteController controller;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();titleBar(getString(R.string.explore));pageId=getIntent().getStringExtra(EXTRA_SCREEN);
        stateView=new StateView(this,()->controller.refresh());fill(root,stateView);content=scrollContent();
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
        else content.removeAllViews();
        String message=null;
        if(state.kind==ScreenState.Kind.LOADING)message=getString(R.string.checking_updates);
        else if(state.kind==ScreenState.Kind.CONTENT)message=getString(R.string.content_updated);
        else if(state.kind==ScreenState.Kind.OFFLINE||state.kind==ScreenState.Kind.ERROR)
            message=getString(state.data==null?R.string.pages_load_error:R.string.using_saved_pages);
        stateView.show(state.kind,message,state.failure);
    }
    private void render(ScreenManifest manifest){
        content.removeAllViews();
        if(pageId==null){
            fill(content,text(getString(R.string.discover),24,INK,true));space(content,14);
            for(ScreenManifest.Page page:manifest.pages.values()){fill(content,button(page.title,true,()->navigator.screen(page.id)));space(content,10);}
            if(manifest.pages.isEmpty())fill(content,text(getString(R.string.no_pages),16,MUTED,false));
            return;
        }
        ScreenManifest.Page page=manifest.pages.get(pageId);
        if(page==null){fill(content,text(getString(R.string.page_missing),16,MUTED,false));return;}
        fill(content,text(page.title,24,INK,true));space(content,14);
        for(ScreenManifest.Block block:page.blocks){
            switch(block.type){
                case "heading":fill(content,text(block.text,20,INK,true));break;
                case "text":fill(content,text(block.text,16,MUTED,false));break;
                case "image":
                    ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setBackground(shape(LINE,16));image.setClipToOutline(true);
                    content.addView(image,new LinearLayout.LayoutParams(-1,dp(200)));
                    Glide.with(this).load(services.api().imageUrl(block.path)).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                        .placeholder(android.R.color.darker_gray).error(android.R.drawable.ic_menu_gallery).into(image);break;
                case "button":fill(content,button(block.text,true,()->navigator.action(block.action)));break;
                default:break;
            }
            space(content,14);
        }
    }
    @Override protected void onDestroy(){controller.close();super.onDestroy();}
}
