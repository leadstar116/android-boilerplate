package com.example.shop.ui;

import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.recyclerview.widget.RecyclerView;
import com.example.shop.data.ThemeTokens;
import com.example.shop.model.Product;
import com.example.shop.presentation.ScreenState;
import com.example.shop.network.NetworkFailure;
import java.util.*;

final class ProductAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder>{
    interface Click {void open(Product product);}
    private final AppActivity activity;
    private final Click click;
    private final Runnable retry;
    private final ArrayList<Product> data=new ArrayList<>();
    private boolean skeleton=true;
    private ScreenState.Kind statusKind=ScreenState.Kind.LOADING;
    private String statusMessage;
    private NetworkFailure.Kind statusFailure;
    ProductAdapter(AppActivity activity,Click click,Runnable retry){this.activity=activity;this.click=click;this.retry=retry;setHasStableIds(true);}
    private int rowCount(){return skeleton?7:data.size();}
    @Override public int getItemCount(){return rowCount()+1;}
    @Override public int getItemViewType(int position){return position==rowCount()?2:skeleton?0:1;}
    @Override public long getItemId(int position){return position==rowCount()?-999999:skeleton?-100-position:data.get(position).id;}
    int size(){return data.size();}
    boolean hasLoadedRows(){return !skeleton;}
    long productIdAt(int position){return !skeleton&&position>=0&&position<data.size()?data.get(position).id:-1;}
    void status(ScreenState.Kind kind,String message,NetworkFailure.Kind failure){
        if(statusKind==kind&&java.util.Objects.equals(statusMessage,message)&&statusFailure==failure)return;
        statusKind=kind;statusMessage=message;statusFailure=failure;notifyItemChanged(rowCount());
    }
    void loading(){
        if(skeleton)return;
        int old=getItemCount();data.clear();skeleton=true;
        if(old>0)notifyItemRangeRemoved(0,old);
        notifyItemRangeInserted(0,getItemCount());
    }
    void submit(List<Product> products){
        if(skeleton){int old=getItemCount();skeleton=false;data.clear();data.addAll(products);notifyItemRangeRemoved(0,old);notifyItemRangeInserted(0,getItemCount());return;}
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
        row.setPadding(activity.dp(9),activity.dp(9),activity.dp(9),activity.dp(9));
        row.setMinimumHeight(activity.dp(ThemeTokens.PRODUCT_ROW_DP));
        row.setBackground(ShopControls.surface(activity,ThemeTokens.SURFACE,ThemeTokens.CONTROL_OUTLINE,16));
        RecyclerView.LayoutParams p=new RecyclerView.LayoutParams(-1,-2);p.bottomMargin=activity.dp(8);row.setLayoutParams(p);return row;
    }
    private View skeletonBar(int width,int height){
        View v=new View(activity);v.setBackground(activity.shape(ThemeTokens.SKELETON,8));v.setLayoutParams(new LinearLayout.LayoutParams(activity.dp(width),activity.dp(height)));return v;
    }
    @Override public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent,int type){
        if(type==2){
            StateView status=new StateView(activity,retry);
            status.setLayoutParams(new RecyclerView.LayoutParams(-1,-2));
            return new RecyclerView.ViewHolder(status){};
        }
        LinearLayout row=card();
        if(type==0){
            row.addView(skeletonBar(ThemeTokens.PRODUCT_IMAGE_DP,ThemeTokens.PRODUCT_IMAGE_DP));LinearLayout lines=activity.vertical();lines.setPadding(activity.dp(12),0,0,0);
            View first=skeletonBar(148,16);lines.addView(first);activity.space(lines,10);lines.addView(skeletonBar(105,12));activity.space(lines,12);lines.addView(skeletonBar(62,18));
            row.addView(lines,new LinearLayout.LayoutParams(0,-2,1));row.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            return new RecyclerView.ViewHolder(row){};
        }
        ProductImageView image=new ProductImageView(activity);
        row.addView(image,new LinearLayout.LayoutParams(activity.dp(ThemeTokens.PRODUCT_IMAGE_DP),activity.dp(ThemeTokens.PRODUCT_IMAGE_DP)));
        LinearLayout labels=activity.vertical();labels.setGravity(Gravity.CENTER_VERTICAL);labels.setPadding(activity.dp(12),0,0,0);
        TextView title=activity.text("",ThemeTokens.PRODUCT_TITLE_SP,AppActivity.INK,true);
        TextView category=activity.text("",ThemeTokens.LABEL_SP,AppActivity.MUTED,false);
        TextView price=activity.text("",19,activity.accentText(),true);
        activity.fill(labels,title);activity.space(labels,4);activity.fill(labels,category);activity.space(labels,8);activity.fill(labels,price);
        row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        row.setFocusable(true);row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        return new ProductHolder(row,image,title,category,price);
    }
    @Override public void onBindViewHolder(RecyclerView.ViewHolder holder,int position){
        if(getItemViewType(position)==2){((StateView)holder.itemView).show(statusKind,statusMessage,statusFailure);return;}
        if(!(holder instanceof ProductHolder))return;
        ProductHolder h=(ProductHolder)holder;Product p=data.get(position);
        h.title.setText(p.title);h.category.setText(p.category);h.price.setText(p.displayPrice());
        h.image.bind(activity.services.api().imageUrl(p.imagePath),p.title,
            activity.dp(ThemeTokens.PRODUCT_IMAGE_DP),activity.dp(ThemeTokens.PRODUCT_IMAGE_DP),true);
        h.itemView.setOnClickListener(v->click.open(p));h.itemView.setContentDescription(p.title+", "+p.category+", "+p.displayPrice());
    }
    @Override public void onViewRecycled(RecyclerView.ViewHolder holder){
        if(holder instanceof ProductHolder){((ProductHolder)holder).image.clear();holder.itemView.setOnClickListener(null);}
        super.onViewRecycled(holder);
    }
    private static final class ProductHolder extends RecyclerView.ViewHolder {
        final ProductImageView image;final TextView title,category,price;
        ProductHolder(View row,ProductImageView image,TextView title,TextView category,TextView price){super(row);this.image=image;this.title=title;this.category=category;this.price=price;}
    }
}
