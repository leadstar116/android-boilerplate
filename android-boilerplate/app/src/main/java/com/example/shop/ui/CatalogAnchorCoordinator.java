package com.example.shop.ui;

/** Keeps a restoration target until matching content has actually reached the list viewport. */
final class CatalogAnchorCoordinator {
    enum Step {NONE, WAIT, MORE, POSITION, EMPTY}
    static final class Ticket {
        final long revision,generation,productId;
        final int row,offset;
        final boolean terminal;
        private Ticket(long revision,long generation,long productId,int row,int offset,boolean terminal){
            this.revision=revision;this.generation=generation;this.productId=productId;
            this.row=row;this.offset=offset;this.terminal=terminal;
        }
    }
    private NavigationState.ShopAnchor desired;
    private long revision;
    NavigationState.ShopAnchor desired(){return desired;}
    void restore(NavigationState.ShopAnchor anchor){desired=anchor;revision++;}
    void filterChanged(){desired=null;revision++;}
    NavigationState.ShopAnchor capture(String query,long category,int visible,int offset){
        return desired!=null&&desired.query.equals(query)&&desired.categoryId==category
            ?desired:new NavigationState.ShopAnchor(query,category,Math.max(0,visible),offset);
    }
    Step step(String query,long category,int loaded,boolean hasMore,boolean ready){
        if(desired==null)return Step.NONE;
        if(!desired.query.equals(query)||desired.categoryId!=category){filterChanged();return Step.NONE;}
        if(!ready)return Step.WAIT;
        if(loaded==0)return hasMore?Step.MORE:Step.EMPTY;
        return desired.firstVisible>=loaded&&hasMore?Step.MORE:Step.POSITION;
    }
    int position(int loaded){return desired==null||loaded<=0?0:Math.min(desired.firstVisible,loaded-1);}
    int offset(int loaded){return desired!=null&&desired.firstVisible<loaded?desired.offsetPx:0;}
    Ticket ticket(String query,long category,int loaded,boolean hasMore,boolean successful,
                  long generation,long productId){
        if(!successful||step(query,category,loaded,hasMore,true)!=Step.POSITION||productId<=0)return null;
        return new Ticket(revision,generation,productId,position(loaded),offset(loaded),!hasMore);
    }
    boolean complete(Ticket ticket,String query,long category,long generation,int actualRow,long actualProductId,
                     int actualOffset,boolean ready,boolean atPhysicalEnd){
        if(ticket==null||desired==null||ticket.revision!=revision||ticket.generation!=generation||
            !desired.query.equals(query)||desired.categoryId!=category||!ready||
            actualRow!=ticket.row||actualProductId!=ticket.productId)return false;
        if(Math.abs((long)actualOffset-ticket.offset)>2&&!(ticket.terminal&&atPhysicalEnd))return false;
        positioned();return true;
    }
    void positioned(){desired=null;revision++;}
}
