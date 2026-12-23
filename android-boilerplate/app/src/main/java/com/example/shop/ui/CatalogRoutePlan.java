package com.example.shop.ui;

/** Pure decision for a typed category command or a saved destination return. */
final class CatalogRoutePlan {
    final NavigationState.ShopAnchor target;
    final boolean filterRequest;
    final boolean scrollLoaded;
    private CatalogRoutePlan(NavigationState.ShopAnchor target,boolean filterRequest,boolean scrollLoaded){
        this.target=target;this.filterRequest=filterRequest;this.scrollLoaded=scrollLoaded;
    }
    static CatalogRoutePlan decide(NavigationState.Command command,NavigationState.ShopAnchor target,
                                   String visibleQuery,long visibleCategory,int loadedCount){
        if(command==null||target==null||visibleQuery==null||loadedCount<0)throw new IllegalArgumentException("Invalid catalog route");
        if(command==NavigationState.Command.APPLY_CATEGORY&&(!target.query.isEmpty()||target.firstVisible!=0))
            throw new IllegalArgumentException("A new category command must start at its first page");
        boolean changed=!visibleQuery.equals(target.query)||visibleCategory!=target.categoryId;
        return new CatalogRoutePlan(target,changed,!changed&&target.firstVisible<loadedCount);
    }
}
