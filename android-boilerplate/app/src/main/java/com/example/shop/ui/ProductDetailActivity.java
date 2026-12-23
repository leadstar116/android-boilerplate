package com.example.shop.ui;

import android.os.Bundle;
import android.view.View;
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
    void renderState(ScreenState<Product> state){
        if(state.data!=null&&state.httpStatus!=404){if(!same(lastRendered,state.data))render(state.data);}
        else {
            if(currentImage!=null){currentImage.clear();currentImage=null;}
            lastRendered=null;
            content.removeAllViews();
            if(state.kind==ScreenState.Kind.LOADING){
                ProductImageView placeholder=new ProductImageView(this);placeholder.heroRatio();
                placeholder.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                content.addView(placeholder,new LinearLayout.LayoutParams(-1,-2));space(content,16);
            }
            if(state.httpStatus==404){
                fill(content,text(getString(R.string.product_unavailable),16,INK,false));
                stateView.setVisibility(View.GONE);
            }else fill(content,stateView);
        }
        if(state.httpStatus!=404)stateView.show(state.kind,state.kind==ScreenState.Kind.LOADING?getString(R.string.loading_product):null,state.failure);
    }
    private void render(Product product){
        if(currentImage!=null)currentImage.clear();
        content.removeAllViews();
        lastRendered=product;
        ProductImageView image=new ProductImageView(this);
        currentImage=image;
        image.heroRatio();content.addView(image,new LinearLayout.LayoutParams(-1,-2));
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
