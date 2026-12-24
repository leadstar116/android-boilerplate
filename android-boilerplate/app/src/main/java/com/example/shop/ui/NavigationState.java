package com.example.shop.ui;

import java.io.Serializable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Small, bounded route history. Entries own keys and anchors, never loaded content or credentials. */
public final class NavigationState {
    public static final int MAX_HISTORY=8;
    private static final long MAX_ID=9007199254740991L;
    public enum Tab {SHOP,EXPLORE,ACCOUNT,SETTINGS}
    public enum Kind {TAB,PRODUCT,REMOTE}
    public enum Command {RESTORE,APPLY_CATEGORY}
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
            if(!validShop(query,categoryId,firstVisible,offsetPx))throw new IllegalArgumentException("Invalid shop anchor");
            this.query=query;this.categoryId=categoryId;this.firstVisible=firstVisible;this.offsetPx=offsetPx;
        }
    }
    public static final class DirectoryAnchor implements Serializable {
        private static final long serialVersionUID=1L;
        public final int firstVisible,offsetPx;
        public DirectoryAnchor(int firstVisible,int offsetPx){
            if(firstVisible<0||offsetPx < -1000000||offsetPx>1000000)throw new IllegalArgumentException("Invalid directory anchor");
            this.firstVisible=firstVisible;this.offsetPx=offsetPx;
        }
    }
    public static final class RemoteScroll implements Serializable {
        private static final long serialVersionUID=1L;
        public final String pageId;
        public final int scrollY;
        public RemoteScroll(String pageId,int scrollY){
            if(!validPage(pageId)||scrollY<0)throw new IllegalArgumentException("Invalid remote scroll");
            this.pageId=pageId;this.scrollY=scrollY;
        }
    }
    public static final class Entry implements Serializable {
        private static final long serialVersionUID=1L;
        public final Route route;
        public final ShopAnchor shop;
        public final DirectoryAnchor directory;
        public final RemoteScroll remote;
        private Entry(Route route,ShopAnchor shop,DirectoryAnchor directory,RemoteScroll remote){
            this.route=route;this.shop=shop;this.directory=directory;this.remote=remote;
        }
    }
    public static final class Snapshot implements Serializable {
        private static final long serialVersionUID=1L;
        public final Route current;
        public final ArrayList<Entry> history;
        public final ShopAnchor shop;
        public final DirectoryAnchor directory;
        public final RemoteScroll remote;
        public final int directoryPosition;
        public final boolean registerMode;
        public final long revision;
        public final long routeGeneration;
        public final long modeGeneration;
        private Snapshot(Route current,ArrayList<Entry> history,ShopAnchor shop,DirectoryAnchor directory,
                         RemoteScroll remote,boolean registerMode,long revision,long routeGeneration,long modeGeneration){
            this.current=current;this.history=history;this.shop=shop;this.directory=directory;this.remote=remote;
            this.directoryPosition=directory.firstVisible;this.registerMode=registerMode;this.revision=revision;
            this.routeGeneration=routeGeneration;
            this.modeGeneration=modeGeneration;
        }
    }
    public static final class Transition {
        public final Route route;
        public final Command command;
        public final ShopAnchor shop;
        private Transition(Route route,Command command,ShopAnchor shop){this.route=route;this.command=command;this.shop=shop;}
    }
    private final ArrayDeque<Entry> history=new ArrayDeque<>();
    private Route current=Route.tab(Tab.SHOP);
    private ShopAnchor shop=new ShopAnchor("",0,0,0);
    private DirectoryAnchor directory=new DirectoryAnchor(0,0);
    private RemoteScroll remote;
    private boolean registerMode,used,restoredOnly;
    private long revision;
    private long routeGeneration;
    private long modeGeneration;
    public synchronized Route current(){return current;}
    public synchronized int historySize(){return history.size();}
    public synchronized long routeGeneration(){return routeGeneration;}
    public synchronized ShopAnchor shop(){return shop;}
    public synchronized DirectoryAnchor directory(){return directory;}
    public synchronized int directoryPosition(){return directory.firstVisible;}
    public synchronized boolean registerMode(){return registerMode;}
    /** Changes only when the Account form choice changes, including a later change back. */
    public synchronized long registerModeGeneration(){return modeGeneration;}
    public synchronized int remoteScroll(String pageId){return remote!=null&&remote.pageId.equals(pageId)?remote.scrollY:0;}
    public synchronized void shop(ShopAnchor value){
        if(value==null)throw new IllegalArgumentException("Missing shop anchor");
        if(!same(shop,value)){shop=value;changed();}
    }
    public synchronized void directory(DirectoryAnchor value){
        if(value==null)throw new IllegalArgumentException("Missing directory anchor");
        if(directory.firstVisible!=value.firstVisible||directory.offsetPx!=value.offsetPx){directory=value;changed();}
    }
    public synchronized void directoryPosition(int value){directory(new DirectoryAnchor(value,0));}
    public synchronized void remoteScroll(String pageId,int scrollY){
        RemoteScroll value=new RemoteScroll(pageId,scrollY);
        if(remote==null||!remote.pageId.equals(pageId)||remote.scrollY!=scrollY){remote=value;changed();}
    }
    public synchronized void registerMode(boolean value){if(registerMode!=value){registerMode=value;changed();modeGeneration++;}}
    /** A selected tab tap is a no-op, including on a category-action Shop route. */
    public synchronized boolean select(Tab tab){
        if(tab==null)throw new IllegalArgumentException("Missing tab");
        Route next=Route.tab(tab);
        if(current.kind==Kind.TAB&&current.tab==tab)return false;
        if(!history.isEmpty()&&history.peekLast().route.equals(next)){
            routeChanged();restore(history.removeLast());return true;
        }
        routeChanged();push();current=next;return true;
    }
    public synchronized boolean product(long id){
        if(id<=0||id>MAX_ID||current.kind==Kind.PRODUCT&&current.productId==id)return false;
        routeChanged();push();current=Route.product(id);return true;
    }
    public synchronized boolean remote(String id){
        if(!validPage(id)||current.kind==Kind.REMOTE&&current.pageId.equals(id))return false;
        routeChanged();push();current=Route.remote(id);remote=new RemoteScroll(id,0);return true;
    }
    public synchronized boolean catalog(long categoryId){
        if(categoryId<0||categoryId>MAX_ID)return false;
        Route next=Route.catalog(categoryId);
        if(current.equals(next)&&shop.categoryId==categoryId&&shop.query.isEmpty())return false;
        routeChanged();push();current=next;shop=new ShopAnchor("",categoryId,0,0);return true;
    }
    public synchronized Transition categoryTransition(long categoryId){
        return catalog(categoryId)?new Transition(current,Command.APPLY_CATEGORY,shop):null;
    }
    public synchronized Transition restoreTransition(){return new Transition(current,Command.RESTORE,shop);}
    public synchronized Transition backTransition(){Route route=back();return route==null?null:new Transition(route,Command.RESTORE,shop);}
    private void push(){
        Entry entry=new Entry(current,shop,directory,remote);
        if(!history.isEmpty()&&same(history.peekLast(),entry))return;
        if(history.size()==MAX_HISTORY)history.removeFirst();
        history.addLast(entry);
    }
    private void restore(Entry entry){
        current=entry.route;shop=entry.shop;directory=entry.directory;remote=entry.remote;
    }
    /** Evicted parents are not fabricated: empty history returns to the latest Shop anchor, then exits. */
    public synchronized Route back(){
        if(!history.isEmpty()){routeChanged();restore(history.removeLast());return current;}
        if(!current.equals(Route.tab(Tab.SHOP))){routeChanged();current=Route.tab(Tab.SHOP);return current;}
        return null;
    }
    public synchronized Snapshot snapshot(){return new Snapshot(current,new ArrayList<>(history),shop,directory,remote,registerMode,revision,routeGeneration,modeGeneration);}
    /** A newer foreground snapshot may supersede an older restored task entry until live interaction. */
    public synchronized void restoreIfFresh(Snapshot saved){
        if(saved==null||(used&&!restoredOnly)||saved.revision<revision||
            restoredOnly&&saved.revision==revision||!valid(saved.current)||!valid(saved.shop)||
            !valid(saved.directory)||!valid(saved.remote)||saved.history==null||
            saved.history.size()>MAX_HISTORY||saved.revision<0||saved.routeGeneration<0||saved.routeGeneration>saved.revision||
            saved.modeGeneration<0||saved.modeGeneration>saved.revision)return;
        for(Entry entry:saved.history)if(!valid(entry))return;
        current=saved.current;history.clear();history.addAll(saved.history);
        shop=saved.shop;directory=saved.directory;remote=saved.remote;registerMode=saved.registerMode;
        revision=saved.revision;routeGeneration=saved.routeGeneration;modeGeneration=saved.modeGeneration;used=true;restoredOnly=true;
    }
    public synchronized List<Route> history(){
        ArrayList<Route> routes=new ArrayList<>(history.size());
        for(Entry entry:history)routes.add(entry.route);
        return routes;
    }
    /** A newly created launcher task starts at Shop; an existing task or saved Activity does not call this. */
    public synchronized void freshLauncherRoot(){
        history.clear();current=Route.tab(Tab.SHOP);routeChanged();
    }
    /** Instrumentation isolation only; never clears repositories, sessions, or preferences. */
    synchronized void resetForTests(){
        history.clear();current=Route.tab(Tab.SHOP);shop=new ShopAnchor("",0,0,0);
        directory=new DirectoryAnchor(0,0);remote=null;registerMode=false;modeGeneration=0;routeChanged();
    }
    private void changed(){used=true;restoredOnly=false;revision++;}
    private void routeChanged(){changed();routeGeneration++;}
    private static boolean same(Entry a,Entry b){
        return a.route.equals(b.route)&&same(a.shop,b.shop)&&a.directory.firstVisible==b.directory.firstVisible&&
            a.directory.offsetPx==b.directory.offsetPx&&
            (a.remote==null?b.remote==null:b.remote!=null&&a.remote.pageId.equals(b.remote.pageId)&&a.remote.scrollY==b.remote.scrollY);
    }
    private static boolean same(ShopAnchor a,ShopAnchor b){
        return a.query.equals(b.query)&&a.categoryId==b.categoryId&&a.firstVisible==b.firstVisible&&a.offsetPx==b.offsetPx;
    }
    private static boolean valid(Entry entry){return entry!=null&&valid(entry.route)&&valid(entry.shop)&&valid(entry.directory)&&valid(entry.remote);}
    private static boolean valid(ShopAnchor a){return a!=null&&validShop(a.query,a.categoryId,a.firstVisible,a.offsetPx);}
    private static boolean valid(DirectoryAnchor a){return a!=null&&a.firstVisible>=0&&a.offsetPx>=-1000000&&a.offsetPx<=1000000;}
    private static boolean valid(RemoteScroll a){return a==null||validPage(a.pageId)&&a.scrollY>=0;}
    private static boolean valid(Route route){
        if(route==null||route.kind==null)return false;
        if(route.kind==Kind.TAB)return route.tab!=null&&route.productId==0&&route.pageId==null&&
            (route.categoryAction?route.tab==Tab.SHOP&&route.categoryId>=0&&route.categoryId<=MAX_ID:route.categoryId==0);
        if(route.kind==Kind.PRODUCT)return route.tab==null&&route.productId>0&&route.productId<=MAX_ID&&route.pageId==null;
        return route.kind==Kind.REMOTE&&route.tab==null&&validPage(route.pageId);
    }
    private static boolean validPage(String id){return id!=null&&id.matches("[a-z][a-z0-9_-]{0,63}");}
    private static boolean validShop(String query,long category,int position,int offset){
        if(query==null||query.length()>100||category<0||category>MAX_ID||position<0||offset < -1000000||offset>1000000)return false;
        for(int i=0;i<query.length();i++){
            char ch=query.charAt(i);
            if(Character.isHighSurrogate(ch)){
                if(++i>=query.length()||!Character.isLowSurrogate(query.charAt(i)))return false;
            }else if(Character.isLowSurrogate(ch))return false;
        }
        return true;
    }
}
