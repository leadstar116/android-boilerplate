package com.example.shop.presentation;

import com.example.shop.model.Category;
import com.example.shop.model.Product;
import com.example.shop.model.ProductPage;
import org.json.JSONObject;
import com.example.shop.network.NetworkFailure;
import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class CatalogControllerTest {
    private static Product product(long id) throws Exception {
        return Product.fromJson(new JSONObject().put("id",id).put("categoryId",1).put("priceCents",100)
            .put("title","Item "+id).put("category","Demo").put("description","").put("imagePath","/images/a.png"));
    }
    @Test public void filterCancelsOldPageAndIgnoresStaleResult() throws Exception {
        class Port implements CatalogController.Port {
            final List<ScreenLoader.Callback<ProductPage>> callbacks=new ArrayList<>();
            final List<Boolean> cancelled=new ArrayList<>();
            public Cancellable page(String q,long c,String cursor,ScreenLoader.Callback<ProductPage> done){
                callbacks.add(done);cancelled.add(false);int index=cancelled.size()-1;return ()->cancelled.set(index,true);
            }
            public Cancellable cachedCategories(ScreenLoader.Callback<List<Category>> done){return ()->{};}
            public Cancellable refreshCategories(ScreenLoader.Callback<List<Category>> done){return ()->{};}
        }
        Port port=new Port();List<ScreenState<List<Product>>> states=new ArrayList<>();
        CatalogController controller=new CatalogController(port,new CatalogController.View(){
            public void products(ScreenState<List<Product>> state,boolean append,boolean more){states.add(state);}
            public void categories(List<Category> rows,boolean authoritative,ScreenState.Kind kind){}
        });
        controller.setFilter("old",0);controller.setFilter("new",2);
        assertTrue(port.cancelled.get(0));
        port.callbacks.get(0).done(new ProductPage(Arrays.asList(product(1)),null),null);
        assertEquals(ScreenState.Kind.LOADING,states.get(states.size()-1).kind);
        port.callbacks.get(1).done(new ProductPage(Arrays.asList(product(2),product(2)),null),null);
        assertEquals(1,states.get(states.size()-1).data.size());
        assertEquals(2,states.get(states.size()-1).data.get(0).id);
        controller.close();
    }
    @Test public void pendingDebounceBlocksOldPageRequest() {
        final int[] calls={0};
        CatalogController.Port port=new CatalogController.Port(){
            public Cancellable page(String q,long c,String cursor,ScreenLoader.Callback<ProductPage> done){calls[0]++;return ()->{};}
            public Cancellable cachedCategories(ScreenLoader.Callback<List<Category>> done){return ()->{};}
            public Cancellable refreshCategories(ScreenLoader.Callback<List<Category>> done){return ()->{};}
        };
        CatalogController controller=new CatalogController(port,new CatalogController.View(){
            public void products(ScreenState<List<Product>> state,boolean append,boolean more){}
            public void categories(List<Category> rows,boolean authoritative,ScreenState.Kind kind){}
        });
        controller.setFilter("a",0);controller.invalidatePending();controller.next();assertEquals(1,calls[0]);
        controller.setFilter("ab",0);assertEquals(2,calls[0]);controller.close();
    }
    @Test public void liveReplayUsesRowsWithoutNewRequestAndAppendRetryUsesSameCursor() throws Exception {
        class Port implements CatalogController.Port {
            final List<String> cursors=new ArrayList<>();
            final List<ScreenLoader.Callback<ProductPage>> callbacks=new ArrayList<>();
            public Cancellable page(String q,long c,String cursor,ScreenLoader.Callback<ProductPage> done){
                cursors.add(cursor);callbacks.add(done);return ()->{};
            }
            public Cancellable cachedCategories(ScreenLoader.Callback<List<Category>> done){return ()->{};}
            public Cancellable refreshCategories(ScreenLoader.Callback<List<Category>> done){return ()->{};}
        }
        Port port=new Port();List<ScreenState<List<Product>>> states=new ArrayList<>();
        CatalogController controller=new CatalogController(port,new CatalogController.View(){
            public void products(ScreenState<List<Product>> state,boolean append,boolean more){states.add(state);}
            public void categories(List<Category> rows,boolean authoritative,ScreenState.Kind kind){}
        });
        controller.setFilter("mug",2);
        port.callbacks.get(0).done(new ProductPage(Arrays.asList(product(6)),"next"),null);
        controller.replay();assertEquals(1,port.cursors.size());
        assertEquals(ScreenState.Kind.CONTENT,states.get(states.size()-1).kind);
        controller.next();assertEquals("next",port.cursors.get(1));
        port.callbacks.get(1).done(null,new java.io.IOException("offline"));
        assertEquals(1,states.get(states.size()-1).data.size());
        controller.retry();assertEquals("next",port.cursors.get(2));
        port.callbacks.get(2).done(new ProductPage(Arrays.asList(product(38),product(38)),null),null);
        assertEquals(2,states.get(states.size()-1).data.size());
        controller.close();
    }
    @Test public void replayKeepsTypedFailurePendingAndTerminalEmptyWithoutImplicitRequest(){
        class Port implements CatalogController.Port {
            final List<ScreenLoader.Callback<ProductPage>> callbacks=new ArrayList<>();
            public Cancellable page(String q,long c,String cursor,ScreenLoader.Callback<ProductPage> done){callbacks.add(done);return ()->{};}
            public Cancellable cachedCategories(ScreenLoader.Callback<List<Category>> done){return ()->{};}
            public Cancellable refreshCategories(ScreenLoader.Callback<List<Category>> done){return ()->{};}
        }
        Port port=new Port();List<ScreenState<List<Product>>> states=new ArrayList<>();
        CatalogController controller=new CatalogController(port,new CatalogController.View(){
            public void products(ScreenState<List<Product>> state,boolean append,boolean more){states.add(state);}
            public void categories(List<Category> rows,boolean authoritative,ScreenState.Kind kind){}
        });
        controller.setFilter("offline",0);
        port.callbacks.get(0).done(null,new NetworkFailure(NetworkFailure.Kind.OFFLINE,"offline"));
        controller.replay();assertEquals(ScreenState.Kind.OFFLINE,states.get(states.size()-1).kind);
        assertEquals(NetworkFailure.Kind.OFFLINE,states.get(states.size()-1).failure);
        controller.setFilter("offline",0);assertEquals(1,port.callbacks.size());
        controller.retry();port.callbacks.get(1).done(new ProductPage(java.util.Collections.emptyList(),null),null);
        controller.replay();assertEquals(ScreenState.Kind.EMPTY,states.get(states.size()-1).kind);
        controller.setFilter("offline",0);assertEquals(2,port.callbacks.size());
        controller.refresh();assertEquals(3,port.callbacks.size());
        controller.invalidatePending();controller.replay();
        assertEquals(ScreenState.Kind.LOADING,states.get(states.size()-1).kind);
        assertEquals(3,port.callbacks.size());
        for(NetworkFailure.Kind kind:new NetworkFailure.Kind[]{NetworkFailure.Kind.TIMEOUT,NetworkFailure.Kind.RATE_LIMIT,NetworkFailure.Kind.TLS}){
            controller.setFilter(kind.name(),0);
            port.callbacks.get(port.callbacks.size()-1).done(null,new NetworkFailure(kind,"typed"));
            controller.replay();
            assertEquals(ScreenState.Kind.ERROR,states.get(states.size()-1).kind);
            assertEquals(kind,states.get(states.size()-1).failure);
        }
        controller.close();
    }
}
