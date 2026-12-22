package com.example.shop.ui;

import android.widget.ImageView;
import android.widget.LinearLayout;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.shop.update.ScreenManifest;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Installed, finite renderer registry. Remote JSON selects an ID; it cannot add executable behavior. */
final class RemoteBlockRenderer {
    private interface Render {void draw(ScreenManifest.Block block,LinearLayout target);}
    private final AppActivity host;private final AppNavigator navigator;
    private final Map<String,Render> registered;
    RemoteBlockRenderer(AppActivity host,AppNavigator navigator){
        this.host=host;this.navigator=navigator;
        Map<String,Render> entries=new HashMap<>();
        entries.put("heading",(block,target)->host.fill(target,host.text(block.text,20,AppActivity.INK,true)));
        entries.put("text",(block,target)->host.fill(target,host.text(block.text,16,AppActivity.MUTED,false)));
        entries.put("button",(block,target)->host.fill(target,host.button(block.text,true,()->navigator.action(block.action))));
        entries.put("image",(block,target)->{
            if(!ScreenManifest.imagePath(block.path))throw new IllegalArgumentException("Invalid image path");
            ImageView image=new ImageView(host);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setBackground(host.shape(AppActivity.LINE,16));image.setClipToOutline(true);
            target.addView(image,new LinearLayout.LayoutParams(-1,host.dp(200)));
            Glide.with(host).load(host.services.api().imageUrl(block.path)).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
                .placeholder(android.R.color.darker_gray).error(android.R.drawable.ic_menu_gallery)
                .override(host.dp(600),host.dp(200)).centerCrop().into(image);
        });
        registered=Collections.unmodifiableMap(entries);
    }
    void draw(ScreenManifest.Block block,LinearLayout target){
        Render renderer=registered.get(block.type);
        if(renderer==null)throw new IllegalArgumentException("Unsupported block");
        renderer.draw(block,target);
    }
}
