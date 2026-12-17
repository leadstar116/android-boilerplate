package com.example.shop.ui;

import android.content.Intent;
import android.os.Bundle;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.shop.update.ScreenManifest;

public final class RemoteActivity extends AppActivity {
    private static final String EXTRA_SCREEN="screen_id";
    private LinearLayout content;
    private TextView status;
    private String pageId;
    private ScreenManifest active;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();titleBar("Explore");pageId=getIntent().getStringExtra(EXTRA_SCREEN);
        status=text("Checking for updates…",13,MUTED,false);fill(root,status);space(root,8);content=scrollContent();
        fill(content,text("Loading pages…",16,MUTED,false));
        tasks.run(app.screens::cached,cached->{if(cached!=null){active=cached;render(cached);}refresh();},error->refresh());
    }
    private void refresh(){
        status.setText("Checking for updates…");status.setOnClickListener(null);
        tasks.run(app.screens::refresh,fresh->{active=fresh;render(fresh);status.setText("Content updated");},
            error->{status.setText(active==null?"Could not load pages · Tap to retry":"Using saved pages · Tap to retry");status.setOnClickListener(v->refresh());
                if(active==null){content.removeAllViews();fill(content,button("Retry",true,this::refresh));}
            });
    }
    private void render(ScreenManifest manifest){
        content.removeAllViews();
        if(pageId==null){
            fill(content,text("Discover",24,INK,true));space(content,14);
            for(ScreenManifest.Page page:manifest.pages.values()){fill(content,button(page.title,true,()->screen(page.id)));space(content,10);}
            if(manifest.pages.isEmpty())fill(content,text("No pages available.",16,MUTED,false));
            return;
        }
        ScreenManifest.Page page=manifest.pages.get(pageId);
        if(page==null){fill(content,text("This page is no longer available.",16,MUTED,false));return;}
        fill(content,text(page.title,24,INK,true));space(content,14);
        for(ScreenManifest.Block block:page.blocks){
            switch(block.type){
                case "heading":fill(content,text(block.text,20,INK,true));break;
                case "text":fill(content,text(block.text,16,MUTED,false));break;
                case "image":
                    ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setBackground(shape(LINE,16));image.setClipToOutline(true);
                    content.addView(image,new LinearLayout.LayoutParams(-1,dp(200)));
                    Glide.with(this).load(app.api.imageUrl(block.path)).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC).placeholder(android.R.color.darker_gray).error(android.R.drawable.ic_menu_gallery).into(image);break;
                case "button":fill(content,button(block.text,true,()->dispatch(block.action)));break;
                default:break;
            }
            space(content,14);
        }
    }
    private void screen(String id){startActivity(new Intent(this,RemoteActivity.class).putExtra(EXTRA_SCREEN,id));}
    private void dispatch(ScreenManifest.Action action){
        switch(action.type){
            case "screen":screen(action.screenId);break;
            case "catalog":startActivity(new Intent(this,CatalogActivity.class).putExtra(CatalogActivity.EXTRA_CATEGORY,action.categoryId));break;
            case "product":startActivity(new Intent(this,ProductDetailActivity.class).putExtra(ProductDetailActivity.EXTRA_PRODUCT,action.productId));break;
            case "settings":open(SettingsActivity.class);break;
            case "account":open(AuthActivity.class);break;
            default:break;
        }
    }
}
