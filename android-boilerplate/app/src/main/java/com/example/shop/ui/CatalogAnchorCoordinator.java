package com.example.shop.ui;

/** Keeps a restoration target until matching content has actually reached the list viewport. */
final class CatalogAnchorCoordinator {
    enum Step {NONE, WAIT, MORE, POSITION, EMPTY}
    private NavigationState.ShopAnchor desired;
    NavigationState.ShopAnchor desired(){return desired;}
    void restore(NavigationState.ShopAnchor anchor){desired=anchor;}
    void filterChanged(){desired=null;}
    NavigationState.ShopAnchor capture(String query,long category,int visible,int offset){
        return desired!=null&&desired.query.equals(query)&&desired.categoryId==category
            ?desired:new NavigationState.ShopAnchor(query,category,Math.max(0,visible),offset);
    }
    Step step(String query,long category,int loaded,boolean hasMore,boolean ready){
        if(desired==null)return Step.NONE;
        if(!desired.query.equals(query)||desired.categoryId!=category){desired=null;return Step.NONE;}
        if(!ready)return Step.WAIT;
        if(loaded==0)return hasMore?Step.MORE:Step.EMPTY;
        return desired.firstVisible>=loaded&&hasMore?Step.MORE:Step.POSITION;
    }
    int position(int loaded){return desired==null||loaded<=0?0:Math.min(desired.firstVisible,loaded-1);}
    int offset(int loaded){return desired!=null&&desired.firstVisible<loaded?desired.offsetPx:0;}
    void positioned(){desired=null;}
}
