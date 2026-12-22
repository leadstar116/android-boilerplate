package com.example.shop.ui;

import java.io.Serializable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Bounded logical route history; contains keys and anchors, never credentials or loaded records. */
public final class NavigationState {
    public static final int MAX_HISTORY=8;
    public enum Tab {SHOP,EXPLORE,ACCOUNT,SETTINGS}
    public enum Kind {TAB,PRODUCT,REMOTE}
    public static final class Route implements Serializable {
        private static final long serialVersionUID=1L;
        public final Kind kind;
        public final Tab tab;
        public final long productId;
        public final String pageId;
        public final long categoryId;
        public final boolean categoryAction;
        private Route(Kind kind,Tab tab,long productId,String pageId,long categoryId,boolean categoryAction){
            this.kind=kind;this.tab=tab;this.productId=productId;this.pageId=pageId;
            this.categoryId=categoryId;this.categoryAction=categoryAction;
        }
        static Route tab(Tab tab){return new Route(Kind.TAB,tab,0,null,0,false);}
        static Route catalog(long category){return new Route(Kind.TAB,Tab.SHOP,0,null,category,true);}
        static Route product(long id){return new Route(Kind.PRODUCT,null,id,null,0,false);}
        static Route remote(String id){return new Route(Kind.REMOTE,null,0,id,0,false);}
        @Override public boolean equals(Object other){
            if(!(other instanceof Route))return false;
            Route r=(Route)other;
            return kind==r.kind&&tab==r.tab&&productId==r.productId&&categoryId==r.categoryId&&
                categoryAction==r.categoryAction&&(pageId==null?r.pageId==null:pageId.equals(r.pageId));
        }
        @Override public int hashCode(){return kind.hashCode()*31+(tab==null?0:tab.hashCode())+(int)productId+(int)categoryId+(pageId==null?0:pageId.hashCode());}
    }
    public static final class ShopAnchor implements Serializable {
        private static final long serialVersionUID=1L;
        public final String query;
        public final long categoryId;
        public final int firstVisible;
        public final int offsetPx;
        public ShopAnchor(String query,long categoryId,int firstVisible,int offsetPx){
            if(query==null||query.length()>100||categoryId<0||firstVisible<0)throw new IllegalArgumentException("Invalid shop anchor");
            this.query=query;this.categoryId=categoryId;this.firstVisible=firstVisible;this.offsetPx=offsetPx;
        }
    }
    public static final class Snapshot implements Serializable {
        private static final long serialVersionUID=1L;
        public final Route current;
        public final ArrayList<Route> history;
        public final ShopAnchor shop;
        public final ShopAnchor priorShop;
        public final int directoryPosition;
        public final boolean registerMode;
        public final long revision;
        private Snapshot(Route current,ArrayList<Route> history,ShopAnchor shop,ShopAnchor priorShop,int directoryPosition,boolean registerMode,long revision){
            this.current=current;this.history=history;this.shop=shop;this.priorShop=priorShop;this.directoryPosition=directoryPosition;this.registerMode=registerMode;this.revision=revision;
        }
    }
    private final ArrayDeque<Route> history=new ArrayDeque<>();
    private Route current=Route.tab(Tab.SHOP);
    private ShopAnchor shop=new ShopAnchor("",0,0,0);
    private ShopAnchor priorShop;
    private int directoryPosition;
    private boolean registerMode;
    private boolean used;
    private boolean restoredOnly;
    private long revision;
    public synchronized Route current(){return current;}
    public synchronized int historySize(){return history.size();}
    public synchronized ShopAnchor shop(){return shop;}
    public synchronized int directoryPosition(){return directoryPosition;}
    public synchronized boolean registerMode(){return registerMode;}
    public synchronized void shop(ShopAnchor value){if(value==null)throw new IllegalArgumentException("Missing shop anchor");shop=value;}
    public synchronized void directoryPosition(int value){if(value<0)throw new IllegalArgumentException("Invalid position");directoryPosition=value;}
    public synchronized void registerMode(boolean value){registerMode=value;}
    /** Returns false for an already selected top-level destination. */
    public synchronized boolean select(Tab tab){
        if(tab==null)throw new IllegalArgumentException("Missing tab");
        Route next=Route.tab(tab);
        if(current.kind==Kind.TAB&&current.tab==tab)return false;
        if(!history.isEmpty()&&history.peekLast().equals(next)){
            changed();history.removeLast();current=next;return true;
        }
        changed();push(current);current=next;return true;
    }
    public synchronized boolean product(long id){
        if(id<=0)return false;
        if(current.kind==Kind.PRODUCT&&current.productId==id)return false;
        changed();push(current);current=Route.product(id);return true;
    }
    public synchronized boolean remote(String id){
        if(id==null||!id.matches("[a-z][a-z0-9_-]{0,63}"))return false;
        if(current.kind==Kind.REMOTE&&current.pageId.equals(id))return false;
        changed();push(current);current=Route.remote(id);return true;
    }
    /** A catalog action changes the shown category but preserves the prior Shop anchor for Back. */
    public synchronized boolean catalog(long categoryId){
        if(categoryId<0)return false;
        Route next=Route.catalog(categoryId);
        if(current.equals(next))return false;
        changed();
        priorShop=shop;
        push(current);current=next;return true;
    }
    private void push(Route route){
        if(!history.isEmpty()&&history.peekLast().equals(route))return;
        if(history.size()==MAX_HISTORY)history.removeFirst();
        history.addLast(route);
    }
    /** Null means exit the Shop root task. Eviction always falls back to Shop. */
    public synchronized Route back(){
        changed();
        if(!history.isEmpty()){
            if(current.categoryAction&&priorShop!=null){shop=priorShop;priorShop=null;}
            current=history.removeLast();return current;
        }
        if(!current.equals(Route.tab(Tab.SHOP))){current=Route.tab(Tab.SHOP);return current;}
        return null;
    }
    public synchronized Snapshot snapshot(){return new Snapshot(current,new ArrayList<>(history),shop,priorShop,directoryPosition,registerMode,revision);}
    /** Process restoration only: rotation keeps the live application-owned state. */
    public synchronized void restoreIfFresh(Snapshot saved){
        if((used&&!restoredOnly)||saved==null||saved.revision<revision||!valid(saved.current)||saved.history==null||saved.history.size()>MAX_HISTORY||saved.shop==null)return;
        for(Route route:saved.history)if(!valid(route))return;
        current=saved.current;history.clear();history.addAll(saved.history);
        shop=saved.shop;priorShop=saved.priorShop;directoryPosition=Math.max(0,saved.directoryPosition);registerMode=saved.registerMode;
        revision=saved.revision;used=true;restoredOnly=true;
    }
    public synchronized List<Route> history(){return new ArrayList<>(history);}
    private void changed(){used=true;restoredOnly=false;revision++;}
    private static boolean valid(Route route){
        if(route==null||route.kind==null)return false;
        if(route.kind==Kind.TAB)return route.tab!=null&&route.productId==0&&route.pageId==null&&route.categoryId>=0;
        if(route.kind==Kind.PRODUCT)return route.tab==null&&route.productId>0&&route.pageId==null;
        return route.kind==Kind.REMOTE&&route.tab==null&&route.pageId!=null&&route.pageId.matches("[a-z][a-z0-9_-]{0,63}");
    }
}
