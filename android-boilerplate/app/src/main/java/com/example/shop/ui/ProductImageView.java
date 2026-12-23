package com.example.shop.ui;

import android.widget.ImageView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.shop.data.ThemeTokens;

/** View-owned Glide request cleared on recycle; Activity manager requires programmatic construction. */
@android.annotation.SuppressLint("ViewConstructor")
final class ProductImageView extends ImageView {
    private final RequestManager requests;
    ProductImageView(AppActivity host){
        super(host);requests=Glide.with(host);
        setScaleType(ScaleType.CENTER_CROP);
        setBackground(ShopControls.surface(host,ThemeTokens.SKELETON,ThemeTokens.DIVIDER,12));
        setClipToOutline(true);
    }
    void bind(String url,String description,int widthPx,int heightPx,boolean parentDescribes){
        setContentDescription(parentDescribes?null:description);
        if(parentDescribes)setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        else setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        com.bumptech.glide.RequestBuilder<android.graphics.drawable.Drawable> request=requests.load(url)
            .diskCacheStrategy(DiskCacheStrategy.AUTOMATIC).placeholder(android.R.color.darker_gray)
            .error(android.R.drawable.ic_menu_gallery).centerCrop();
        if(widthPx>0&&heightPx>0)request=request.override(widthPx,heightPx);
        request.into(this);
    }
    void clear(){requests.clear(this);setContentDescription(null);}
}
