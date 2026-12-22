package com.example.shop.ui;

import android.os.Bundle;
import android.widget.*;
import com.example.shop.R;
import com.example.shop.model.Product;
import com.example.shop.presentation.ScreenLoader;
import com.example.shop.presentation.ScreenState;

public final class ProductDetailActivity extends AppActivity {
    public static final String EXTRA_PRODUCT="product_id";
    private LinearLayout content;
    private ScreenLoader<Product> loader;
    private StateView stateView;
    private ProductImageView currentImage;
    private Product lastRendered;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();titleBar(getString(R.string.product_details));content=scrollContent();
        stateView=new StateView(this,()->loader.load(Long.toString(getIntent().getLongExtra(EXTRA_PRODUCT,0))));
        loader=new ScreenLoader<>((key,done)->{
            return tasks.call(()->services.catalog().product(Long.parseLong(key)),done);
        },this::renderState);
        loader.load(Long.toString(getIntent().getLongExtra(EXTRA_PRODUCT,0)));
    }
    private void renderState(ScreenState<Product> state){
        if(state.data!=null){if(!same(lastRendered,state.data))render(state.data);}
        else {
            if(currentImage!=null){currentImage.clear();currentImage=null;}
            lastRendered=null;
            content.removeAllViews();
            if(state.kind==ScreenState.Kind.LOADING){
                ImageView placeholder=new ImageView(this);placeholder.setBackground(shape(LINE,16));
                content.addView(placeholder,new LinearLayout.LayoutParams(-1,dp(240)));space(content,16);
            }
            fill(content,stateView);
        }
        stateView.show(state.kind,state.kind==ScreenState.Kind.LOADING?getString(R.string.loading_product):null,state.failure);
    }
    private void render(Product product){
        if(currentImage!=null)currentImage.clear();
        content.removeAllViews();
        lastRendered=product;
        ProductImageView image=new ProductImageView(this);
        currentImage=image;
        content.addView(image,new LinearLayout.LayoutParams(-1,dp(260)));
        image.bind(services.api().imageUrl(product.imagePath),product.title,0,0,false);
        space(content,20);fill(content,text(product.category,14,MUTED,false));space(content,6);fill(content,text(product.title,25,INK,true));
        space(content,14);fill(content,text(product.displayPrice(),24,accentText(),true));space(content,20);
        fill(content,text(getString(R.string.description),16,INK,true));space(content,8);fill(content,text(product.description,16,MUTED,false));
        fill(content,stateView);
    }
    private static boolean same(Product a,Product b){
        return a!=null&&b!=null&&a.id==b.id&&a.categoryId==b.categoryId&&a.priceCents==b.priceCents&&
            a.title.equals(b.title)&&a.category.equals(b.category)&&a.description.equals(b.description)&&
            a.imagePath.equals(b.imagePath);
    }
    @Override protected void onDestroy(){if(currentImage!=null)currentImage.clear();loader.close();super.onDestroy();}
}
