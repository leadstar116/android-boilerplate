package com.example.shop.presentation;

import com.example.shop.model.Category;
import com.example.shop.model.Product;
import com.example.shop.model.ProductPage;
import java.util.ArrayList;
import java.util.List;

/** Catalog presentation state; no Android UI or persistence dependency. */
public final class CatalogController {
    public interface Port {
        Cancellable page(String query,long categoryId,String cursor,ScreenLoader.Callback<ProductPage> callback);
        Cancellable cachedCategories(ScreenLoader.Callback<List<Category>> callback);
        Cancellable refreshCategories(ScreenLoader.Callback<List<Category>> callback);
    }
    public interface View {
        void products(ScreenState<List<Product>> state,boolean append,boolean hasMore);
        void categories(List<Category> values,boolean authoritative,ScreenState.Kind status);
    }
    private final Port port;
    private final View view;
    private final RequestTracker requests=new RequestTracker();
    private final PaginationState<Product> pages=new PaginationState<>(p->p.id);
    private String query="";
    private long categoryId;
    private boolean pendingSearch;
    public CatalogController(Port port,View view){this.port=port;this.view=view;}
    public void setFilter(String query,long categoryId){
        String normalized=query==null?"":query.trim();
        if(!pendingSearch&&normalized.equals(this.query)&&categoryId==this.categoryId&&(pages.isLoading()||!pages.items().isEmpty()))return;
        pendingSearch=false;
        this.query=normalized;this.categoryId=categoryId;
        requests.cancel("page");pages.reset();
        next();
    }
    /** Stop an old request as soon as text changes; start the new request after the UI debounce. */
    public void invalidatePending(){requests.cancel("page");pages.reset();pendingSearch=true;}
    public void next(){
        if(pendingSearch)return;
        if(!pages.begin())return;
        final String cursor=pages.cursor();
        final String input=query+"\u0000"+categoryId+"\u0000"+cursor;
        long ticket=requests.begin("page",input);
        if(ticket<0){pages.fail();return;}
        view.products(ScreenState.loading(pages.items()),cursor!=null,true);
        requests.attach("page",ticket,port.page(query,categoryId,cursor,(result,error)->{
            if(!requests.complete("page",ticket))return;
            if(error!=null){pages.fail();view.products(FailureKind.offline(error)?ScreenState.offline(pages.items(),null,FailureKind.type(error)):ScreenState.error(pages.items(),null,FailureKind.type(error)),cursor!=null,false);return;}
            if(result==null){pages.fail();view.products(ScreenState.error(pages.items(),null),cursor!=null,false);return;}
            int before=pages.items().size();
            pages.append(result.items,result.nextCursor);
            List<Product> data=pages.items();
            ScreenState<List<Product>> state=data.isEmpty()?ScreenState.empty(data):ScreenState.content(data);
            view.products(state,before>0,!pages.isFinished());
        }));
    }
    public void retry(){pages.retry();next();}
    /** Replays current rows to a reselected live destination without issuing a request. */
    public void replay(){
        List<Product> data=pages.items();
        ScreenState<List<Product>> state=pages.isLoading()?ScreenState.loading(data):
            pages.isFailed()?ScreenState.error(data,null):
            data.isEmpty()?ScreenState.empty(data):ScreenState.content(data);
        view.products(state,false,!pages.isFinished());
    }
    public void loadCategories(){
        long ticket=requests.begin("categories-cache","cache");
        if(ticket<0)return;
        requests.attach("categories-cache",ticket,port.cachedCategories((values,error)->{
            if(!requests.complete("categories-cache",ticket))return;
            if(error==null)view.categories(values,false,values.isEmpty()?ScreenState.Kind.EMPTY:ScreenState.Kind.CONTENT);
            refreshCategories();
        }));
    }
    public void refreshCategories(){
        long ticket=requests.begin("categories-refresh","refresh");
        if(ticket<0)return;
        requests.attach("categories-refresh",ticket,port.refreshCategories((values,error)->{
            if(!requests.complete("categories-refresh",ticket))return;
            if(error!=null){view.categories(new ArrayList<>(),false,FailureKind.offline(error)?ScreenState.Kind.OFFLINE:ScreenState.Kind.ERROR);return;}
            view.categories(values,true,values.isEmpty()?ScreenState.Kind.EMPTY:ScreenState.Kind.CONTENT);
        }));
    }
    public void close(){requests.close();}
}
