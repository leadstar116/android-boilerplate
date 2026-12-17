package com.example.shop.ui;

import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.RequestManager;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.example.shop.model.Product;
import java.util.*;

final class ProductAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder>{
    interface Click {void open(Product product);}
    private final AppActivity activity;
    private final Click click;
    private final RequestManager images;
    private final ArrayList<Product> data=new ArrayList<>();
    private boolean skeleton=true;
    ProductAdapter(AppActivity activity,Click click){this.activity=activity;this.click=click;this.images=Glide.with(activity);setHasStableIds(true);}
    @Override public int getItemCount(){return skeleton?7:data.size();}
    @Override public int getItemViewType(int position){return skeleton?0:1;}
    @Override public long getItemId(int position){return skeleton?-100-position:data.get(position).id;}
    int size(){return data.size();}
    void loading(){
        if(skeleton)return;
        int old=getItemCount();data.clear();skeleton=true;
        if(old>0)notifyItemRangeRemoved(0,old);
        notifyItemRangeInserted(0,getItemCount());
    }
    void submit(List<Product> products){
        if(skeleton){int old=getItemCount();skeleton=false;data.clear();data.addAll(products);notifyItemRangeRemoved(0,old);if(!data.isEmpty())notifyItemRangeInserted(0,data.size());return;}
        int common=0;
        while(common<data.size()&&common<products.size()&&data.get(common).id==products.get(common).id)common++;
        for(int i=0;i<common;i++){
            Product old=data.get(i),fresh=products.get(i);
            if(old.priceCents!=fresh.priceCents||!old.title.equals(fresh.title)||!old.category.equals(fresh.category)||!old.imagePath.equals(fresh.imagePath)){
                data.set(i,fresh);notifyItemChanged(i);
            }
        }
        int removed=data.size()-common;
        if(removed>0){data.subList(common,data.size()).clear();notifyItemRangeRemoved(common,removed);}
        int added=products.size()-common;
        if(added>0){data.addAll(products.subList(common,products.size()));notifyItemRangeInserted(common,added);}
    }
    void append(List<Product> products){
        if(products.isEmpty())return;
        if(skeleton){submit(products);return;}
        int start=data.size();data.addAll(products);notifyItemRangeInserted(start,products.size());
    }
    private LinearLayout card(){
        LinearLayout row=activity.horizontal();
        row.setPadding(activity.dp(12),activity.dp(12),activity.dp(12),activity.dp(12));row.setBackground(activity.shape(Color.WHITE,16));
        RecyclerView.LayoutParams p=new RecyclerView.LayoutParams(-1,activity.dp(124));p.bottomMargin=activity.dp(10);row.setLayoutParams(p);return row;
    }
    private View skeletonBar(int width,int height){
        View v=new View(activity);v.setBackground(activity.shape(0xffe5eaec,8));v.setLayoutParams(new LinearLayout.LayoutParams(activity.dp(width),activity.dp(height)));return v;
    }
    @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent,int type){
        LinearLayout row=card();
        if(type==0){
            row.addView(skeletonBar(96,96));LinearLayout lines=activity.vertical();lines.setPadding(activity.dp(14),0,0,0);
            View first=skeletonBar(148,16);lines.addView(first);activity.space(lines,10);lines.addView(skeletonBar(105,12));activity.space(lines,12);lines.addView(skeletonBar(62,18));
            row.addView(lines,new LinearLayout.LayoutParams(0,-2,1));row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            return new RecyclerView.ViewHolder(row){};
        }
        ImageView image=new ImageView(activity);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackground(activity.shape(AppActivity.LINE,12));image.setClipToOutline(true);
        row.addView(image,new LinearLayout.LayoutParams(activity.dp(96),activity.dp(96)));
        LinearLayout labels=activity.vertical();labels.setGravity(Gravity.CENTER_VERTICAL);labels.setPadding(activity.dp(14),0,0,0);
        TextView title=activity.text("",16,AppActivity.INK,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        TextView category=activity.text("",12,AppActivity.MUTED,false);category.setMaxLines(1);
        TextView price=activity.text("",17,activity.accentText(),true);
        activity.fill(labels,title);activity.space(labels,4);activity.fill(labels,category);activity.space(labels,8);activity.fill(labels,price);
        row.addView(labels,new LinearLayout.LayoutParams(0,-1,1));
        return new ProductHolder(row,image,title,category,price);
    }
    @Override public void onBindViewHolder(RecyclerView.ViewHolder holder,int position){
        if(!(holder instanceof ProductHolder))return;
        ProductHolder h=(ProductHolder)holder;Product p=data.get(position);
        h.title.setText(p.title);h.category.setText(p.category);h.price.setText(p.displayPrice());h.image.setContentDescription(p.title);
        images.load(activity.services.api().imageUrl(p.imagePath)).diskCacheStrategy(DiskCacheStrategy.AUTOMATIC)
            .placeholder(android.R.color.darker_gray).error(android.R.drawable.ic_menu_gallery)
            .override(activity.dp(96),activity.dp(96)).centerCrop().into(h.image);
        h.itemView.setOnClickListener(v->click.open(p));h.itemView.setContentDescription(p.title+", "+p.displayPrice());
    }
    @Override public void onViewRecycled(RecyclerView.ViewHolder holder){
        if(holder instanceof ProductHolder){images.clear(((ProductHolder)holder).image);holder.itemView.setOnClickListener(null);}
        super.onViewRecycled(holder);
    }
    private static final class ProductHolder extends RecyclerView.ViewHolder {
        final ImageView image;final TextView title,category,price;
        ProductHolder(View row,ImageView image,TextView title,TextView category,TextView price){super(row);this.image=image;this.title=title;this.category=category;this.price=price;}
    }
}
