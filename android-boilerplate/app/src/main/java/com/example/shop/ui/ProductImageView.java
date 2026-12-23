package com.example.shop.ui;

import android.widget.ImageView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.example.shop.data.ThemeTokens;
import com.example.shop.R;
import android.graphics.drawable.Drawable;
import android.view.View;

/** View-owned Glide request cleared on recycle; Activity manager requires programmatic construction. */
@android.annotation.SuppressLint("ViewConstructor")
final class ProductImageView extends ImageView {
    private final RequestManager requests;
    private String boundUrl;
    private String boundDescription;
    private boolean boundParentDescribes;
    private boolean bound;
    private int boundWidth,boundHeight;
    private boolean hero;
    ProductImageView(AppActivity host){
        super(host);requests=Glide.with(host);
        setScaleType(ScaleType.CENTER_CROP);
        setBackground(ShopControls.surface(host,ThemeTokens.SKELETON,ThemeTokens.DIVIDER,12));
        setClipToOutline(true);
    }
    void heroRatio(){hero=true;requestLayout();}
    @Override protected void onMeasure(int widthMeasureSpec,int heightMeasureSpec){
        if(hero){
            int width=View.MeasureSpec.getSize(widthMeasureSpec);
            heightMeasureSpec=View.MeasureSpec.makeMeasureSpec(Math.round(width/1.28f),View.MeasureSpec.EXACTLY);
        }
        super.onMeasure(widthMeasureSpec,heightMeasureSpec);
    }
    void bind(String url,String description,int widthPx,int heightPx,boolean parentDescribes){
        if(bound&&java.util.Objects.equals(boundUrl,url)&&boundWidth==widthPx&&boundHeight==heightPx&&
            boundParentDescribes==parentDescribes&&java.util.Objects.equals(boundDescription,description))return;
        bound=true;boundUrl=url;boundWidth=widthPx;boundHeight=heightPx;boundDescription=description;boundParentDescribes=parentDescribes;
        setContentDescription(parentDescribes?null:description);
        if(parentDescribes)setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        else setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        com.bumptech.glide.RequestBuilder<android.graphics.drawable.Drawable> request=requests.load(url)
            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC).placeholder(android.R.color.darker_gray)
            .error(android.R.drawable.ic_menu_gallery).centerCrop()
            .listener(new RequestListener<Drawable>(){
                @Override public boolean onLoadFailed(GlideException error,Object model,Target<Drawable> target,boolean first){
                    if(!parentDescribes)setContentDescription(getContext().getString(R.string.image_unavailable,description));
                    return false;
                }
                @Override public boolean onResourceReady(Drawable resource,Object model,Target<Drawable> target,DataSource source,boolean first){
                    if(!parentDescribes)setContentDescription(description);
                    return false;
                }
            });
        if(widthPx>0&&heightPx>0)request=request.override(widthPx,heightPx);
        request.into(this);
    }
    void clear(){requests.clear(this);bound=false;boundUrl=boundDescription=null;boundWidth=boundHeight=0;setContentDescription(null);}
}
