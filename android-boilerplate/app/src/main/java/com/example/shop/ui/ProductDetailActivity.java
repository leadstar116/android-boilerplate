package com.example.shop.ui;

import android.os.Bundle;
import android.graphics.Color;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.shop.model.Product;

public final class ProductDetailActivity extends AppActivity {
    public static final String EXTRA_PRODUCT="product_id";
    private LinearLayout content;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();titleBar("Product details");content=scrollContent();load();
    }
    private void load(){
        content.removeAllViews();
        ImageView placeholder=new ImageView(this);placeholder.setBackground(shape(LINE,16));
        content.addView(placeholder,new LinearLayout.LayoutParams(-1,dp(240)));
        space(content,16);fill(content,text("Loading product…",16,MUTED,false));
        long id=getIntent().getLongExtra(EXTRA_PRODUCT,0);
        tasks.run(()->app.catalog.product(id),this::render,e->{
            content.removeAllViews();fill(content,text("Product could not be loaded.",16,MUTED,false));space(content,12);fill(content,button("Retry",true,this::load));
        });
    }
    private void render(Product product){
        content.removeAllViews();
        ImageView image=new ImageView(this);image.setBackground(shape(LINE,16));image.setClipToOutline(true);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setContentDescription(product.title);
        content.addView(image,new LinearLayout.LayoutParams(-1,dp(260)));
        Glide.with(this).load(app.api.imageUrl(product.imagePath)).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .placeholder(android.R.color.darker_gray).error(android.R.drawable.ic_menu_gallery).centerCrop().into(image);
        space(content,20);fill(content,text(product.category,14,MUTED,false));space(content,6);fill(content,text(product.title,25,INK,true));
        space(content,14);fill(content,text(product.displayPrice(),24,accentText(),true));space(content,20);
        fill(content,text("Description",16,INK,true));space(content,8);fill(content,text(product.description,16,MUTED,false));
    }
}
