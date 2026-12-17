package com.example.shop.ui;

import android.os.Bundle;
import android.widget.*;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.shop.R;
import com.example.shop.model.Product;
import com.example.shop.presentation.ScreenLoader;
import com.example.shop.presentation.ScreenState;

public final class ProductDetailActivity extends AppActivity {
    public static final String EXTRA_PRODUCT="product_id";
    private LinearLayout content;
    private ScreenLoader<Product> loader;
    private StateView stateView;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();titleBar(getString(R.string.product_details));content=scrollContent();
        stateView=new StateView(this,()->loader.load(Long.toString(getIntent().getLongExtra(EXTRA_PRODUCT,0))));
        loader=new ScreenLoader<>((key,done)->{
            return tasks.call(()->services.catalog().product(Long.parseLong(key)),done);
        },this::renderState);
        loader.load(Long.toString(getIntent().getLongExtra(EXTRA_PRODUCT,0)));
    }
    private void renderState(ScreenState<Product> state){
        if(state.data!=null)render(state.data);
        else {
            content.removeAllViews();
            if(state.kind==ScreenState.Kind.LOADING){
                ImageView placeholder=new ImageView(this);placeholder.setBackground(shape(LINE,16));
                content.addView(placeholder,new LinearLayout.LayoutParams(-1,dp(240)));space(content,16);
            }
            fill(content,stateView);
        }
        stateView.show(state.kind,state.kind==ScreenState.Kind.LOADING?getString(R.string.loading_product):
            state.kind==ScreenState.Kind.ERROR?getString(R.string.detail_load_error):null);
    }
    private void render(Product product){
        content.removeAllViews();
        ImageView image=new ImageView(this);image.setBackground(shape(LINE,16));image.setClipToOutline(true);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setContentDescription(product.title);
        content.addView(image,new LinearLayout.LayoutParams(-1,dp(260)));
        Glide.with(this).load(services.api().imageUrl(product.imagePath)).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .placeholder(android.R.color.darker_gray).error(android.R.drawable.ic_menu_gallery).centerCrop().into(image);
        space(content,20);fill(content,text(product.category,14,MUTED,false));space(content,6);fill(content,text(product.title,25,INK,true));
        space(content,14);fill(content,text(product.displayPrice(),24,accentText(),true));space(content,20);
        fill(content,text(getString(R.string.description),16,INK,true));space(content,8);fill(content,text(product.description,16,MUTED,false));
        fill(content,stateView);
    }
    @Override protected void onDestroy(){loader.close();super.onDestroy();}
}
