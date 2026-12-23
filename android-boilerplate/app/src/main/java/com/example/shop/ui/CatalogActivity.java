package com.example.shop.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcelable;
import android.text.*;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.shop.R;
import com.example.shop.model.Category;
import com.example.shop.model.Product;
import com.example.shop.presentation.Cancellable;
import com.example.shop.presentation.CatalogController;
import com.example.shop.presentation.ScreenLoader;
import com.example.shop.presentation.ScreenState;
import com.example.shop.presentation.ScrollRestoration;
import java.util.*;

public final class CatalogActivity extends AppActivity {
    public static final String EXTRA_CATEGORY="category_id";
    private final Handler debounce=new Handler(Looper.getMainLooper());
    private final List<Category> choices=new ArrayList<>();
    private CatalogController controller;
    private ProductAdapter adapter;
    private LinearLayoutManager manager;
    private RecyclerView list;
    private Spinner categories;
    private TextView categoryStatus;
    private StateView stateView;
    private EditText searchField;
    private boolean programmaticFilter;
    private int pageCallCount;
    private long selectedCategory;
    private String query="";
    private Parcelable pendingScroll;
    private int pendingScrollIndex=-1;
    private NavigationState.ShopAnchor routeAnchor;
    private final Runnable searchNow=()->{controller.setFilter(query,selectedCategory);list.scrollToPosition(0);};

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();
        boolean navigation=getIntent().getBooleanExtra(EXTRA_NAVIGATION,false);
        if(navigation){
            routeAnchor=services.navigation().shop();
            boolean categoryAction=navigationCommand(getIntent())==NavigationState.Command.APPLY_CATEGORY;
            selectedCategory=categoryAction?getIntent().getLongExtra(EXTRA_CATEGORY,0):routeAnchor.categoryId;
            query=categoryAction?"":routeAnchor.query;
            if(!categoryAction)pendingScrollIndex=routeAnchor.firstVisible;
            getIntent().removeExtra(EXTRA_NAVIGATION);getIntent().removeExtra(EXTRA_NAVIGATION_COMMAND);
        }else{
            selectedCategory=state==null?getIntent().getLongExtra(EXTRA_CATEGORY,0):state.getLong("category");
            query=state==null?"":state.getString("query","");
            if(state!=null){pendingScroll=state.getParcelable("list_state");pendingScrollIndex=state.getInt("scroll_index",-1);}
        }
        controller=new CatalogController(new CatalogController.Port(){
            @Override public Cancellable page(String q,long category,String cursor,ScreenLoader.Callback<com.example.shop.model.ProductPage> done){
                pageCallCount++;
                return tasks.call(()->services.catalog().products(q,category,cursor),done);
            }
            @Override public Cancellable cachedCategories(ScreenLoader.Callback<List<Category>> done){
                return tasks.call(services.catalog()::cachedCategories,done);
            }
            @Override public Cancellable refreshCategories(ScreenLoader.Callback<List<Category>> done){
                return tasks.call(services.catalog()::refreshCategories,done);
            }
        },new CatalogController.View(){
            @Override public void products(ScreenState<List<Product>> screen,boolean append,boolean hasMore){renderProducts(screen,append,hasMore);}
            @Override public void categories(List<Category> values,boolean authoritative,ScreenState.Kind status){renderCategories(values,authoritative,status);}
        });
        titleBar(getString(R.string.app_name));
        ShopControls.SearchControl searchControl=new ShopControls.SearchControl(this,query);
        EditText search=searchControl.input;searchField=search;search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        fill(root,searchControl);space(root,8);
        categories=new Spinner(this);categories.setContentDescription(getString(R.string.filter_category));
        categories.setBackgroundTintList(android.content.res.ColorStateList.valueOf(com.example.shop.data.ThemeTokens.FOCUS));fill(root,categories);
        categoryStatus=text("",12,MUTED,false);fill(root,categoryStatus);categoryStatus.setVisibility(View.GONE);
        categoryStatus.setOnClickListener(v->controller.refreshCategories());
        setCategories(Collections.emptyList(),false);space(root,8);
        list=new RecyclerView(this);manager=new LinearLayoutManager(this);list.setLayoutManager(manager);list.setHasFixedSize(true);
        list.setItemAnimator(null);adapter=new ProductAdapter(this,p->navigator.product(p.id));
        list.setAdapter(adapter);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        stateView=new StateView(this,()->controller.retry());fill(root,stateView);
        bottomNav(NavigationState.Tab.SHOP);
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            @Override public void onTextChanged(CharSequence s,int st,int before,int count){
                if(programmaticFilter)return;
                query=s.toString().trim();pendingScroll=null;pendingScrollIndex=-1;
                controller.invalidatePending();debounce.removeCallbacks(searchNow);debounce.postDelayed(searchNow,300);
            }
            @Override public void afterTextChanged(Editable e){}
        });
        search.setOnEditorActionListener((v,action,event)->{
            if(action==EditorInfo.IME_ACTION_SEARCH){debounce.removeCallbacks(searchNow);searchNow.run();return true;}return false;
        });
        categories.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){
                if(pos>=0&&pos<choices.size()){
                    long next=choices.get(pos).id;
                    if(next!=selectedCategory){selectedCategory=next;pendingScroll=null;pendingScrollIndex=-1;
                        debounce.removeCallbacks(searchNow);controller.setFilter(query,selectedCategory);list.scrollToPosition(0);}
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> p){}
        });
        list.addOnScrollListener(new RecyclerView.OnScrollListener(){
            @Override public void onScrolled(RecyclerView view,int dx,int dy){
                if(dy>0&&manager.findLastVisibleItemPosition()>=adapter.getItemCount()-5)controller.next();
            }
        });
        controller.loadCategories();controller.setFilter(query,selectedCategory);
    }
    void onNavigationIntent(android.content.Intent intent,NavigationState.Command command){
        NavigationState.ShopAnchor anchor=services.navigation().shop();
        if(command==NavigationState.Command.APPLY_CATEGORY){
            long category=intent.getLongExtra(EXTRA_CATEGORY,0);
            if(category<0)category=0;
            anchor=new NavigationState.ShopAnchor("",category,0,0);
        }
        CatalogRoutePlan plan=CatalogRoutePlan.decide(command,anchor,query,selectedCategory,adapter.size());
        if(plan.filterRequest){
            programmaticFilter=true;
            query=anchor.query;selectedCategory=anchor.categoryId;
            debounce.removeCallbacks(searchNow);
            searchField.setText(query);programmaticFilter=false;
            for(int i=0;i<choices.size();i++)if(choices.get(i).id==selectedCategory){categories.setSelection(i);break;}
            pendingScroll=null;pendingScrollIndex=anchor.firstVisible;routeAnchor=anchor;
            controller.setFilter(query,selectedCategory);
            if(list!=null)list.scrollToPosition(0);
        }else{
            routeAnchor=anchor;pendingScrollIndex=anchor.firstVisible;
            if(plan.scrollLoaded){
                manager.scrollToPositionWithOffset(anchor.firstVisible,anchor.offsetPx);
                pendingScrollIndex=-1;routeAnchor=null;
            }else controller.next();
        }
    }
    private void renderProducts(ScreenState<List<Product>> screen,boolean append,boolean hasMore){
        if(screen.kind==ScreenState.Kind.LOADING&&screen.data.isEmpty()){
            adapter.loading();stateView.show(ScreenState.Kind.LOADING,getString(R.string.loading_products));return;
        }
        if(screen.kind==ScreenState.Kind.CONTENT&&append){
            if(screen.data.size()>adapter.size())adapter.append(screen.data.subList(adapter.size(),screen.data.size()));
        }else if(screen.kind==ScreenState.Kind.CONTENT||screen.kind==ScreenState.Kind.EMPTY||
            ((screen.kind==ScreenState.Kind.ERROR||screen.kind==ScreenState.Kind.OFFLINE)&&screen.data!=null&&screen.data.isEmpty())){
            if(screen.data!=null)adapter.submit(screen.data);
        }
        String message=null;
        if(screen.kind==ScreenState.Kind.LOADING)message=getString(R.string.loading_more);
        else if(screen.kind==ScreenState.Kind.EMPTY)message=getString(R.string.no_matching_products);
        else if(screen.kind==ScreenState.Kind.CONTENT&&!hasMore)message=getString(R.string.end_of_results);
        stateView.show(screen.kind,message,screen.failure);
        if((screen.kind==ScreenState.Kind.CONTENT||screen.kind==ScreenState.Kind.EMPTY)&&pendingScroll!=null){
            if(ScrollRestoration.needsMore(pendingScrollIndex,adapter.size(),hasMore)){controller.next();return;}
            manager.onRestoreInstanceState(pendingScroll);pendingScroll=null;pendingScrollIndex=-1;
        }
        if((screen.kind==ScreenState.Kind.CONTENT||screen.kind==ScreenState.Kind.EMPTY)&&pendingScroll==null&&pendingScrollIndex>=0){
            if(ScrollRestoration.needsMore(pendingScrollIndex,adapter.size(),hasMore)){controller.next();return;}
            manager.scrollToPositionWithOffset(pendingScrollIndex,routeAnchor==null?0:routeAnchor.offsetPx);
            pendingScrollIndex=-1;routeAnchor=null;
        }
        if(screen.kind==ScreenState.Kind.CONTENT&&hasMore)list.post(()->{
            if(!isDestroyed()&&!list.canScrollVertically(1))controller.next();
        });
    }
    private void renderCategories(List<Category> values,boolean authoritative,ScreenState.Kind status){
        if(status==ScreenState.Kind.ERROR||status==ScreenState.Kind.OFFLINE){
            categoryStatus.setText(R.string.category_refresh_error);categoryStatus.setVisibility(View.VISIBLE);categoryStatus.setClickable(true);return;
        }
        setCategories(values,authoritative);
        categoryStatus.setVisibility(authoritative?View.GONE:View.VISIBLE);
        categoryStatus.setText(R.string.refreshing_categories);categoryStatus.setClickable(false);
    }
    private void setCategories(List<Category> values,boolean authoritative){
        choices.clear();choices.add(new Category(0,getString(R.string.all_categories),0,""));choices.addAll(values);
        int index=0;for(int i=0;i<choices.size();i++)if(choices.get(i).id==selectedCategory)index=i;
        if(index==0&&selectedCategory>0&&!authoritative){choices.add(new Category(selectedCategory,getString(R.string.selected_category),0,""));index=choices.size()-1;}
        boolean removed=authoritative&&index==0&&selectedCategory>0;
        if(removed)selectedCategory=0;
        ArrayAdapter<Category> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new ArrayList<>(choices));a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        categories.setAdapter(a);categories.setSelection(index);
        if(removed&&adapter!=null){pendingScroll=null;pendingScrollIndex=-1;controller.setFilter(query,0);list.scrollToPosition(0);}
    }
    @Override protected void onSaveInstanceState(Bundle state){
        state.putLong("category",selectedCategory);state.putString("query",query);
        state.putParcelable("list_state",pendingScroll!=null?pendingScroll:manager.onSaveInstanceState());
        state.putInt("scroll_index",pendingScroll!=null?pendingScrollIndex:manager.findFirstVisibleItemPosition());
        super.onSaveInstanceState(state);
    }
    @Override protected void captureNavigationAnchor(){
        if(manager==null)return;
        int position=Math.max(0,manager.findFirstVisibleItemPosition());
        View first=manager.findViewByPosition(position);
        int offset=first==null?0:first.getTop()-list.getPaddingTop();
        services.navigation().shop(new NavigationState.ShopAnchor(query,selectedCategory,position,offset));
    }
    @Override protected void onDestroy(){debounce.removeCallbacksAndMessages(null);controller.close();super.onDestroy();}
    int pageCallCount(){return pageCallCount;}
}
