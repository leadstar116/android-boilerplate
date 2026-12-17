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
    private long selectedCategory;
    private String query="";
    private Parcelable pendingScroll;
    private int pendingScrollIndex=-1;
    private final Runnable searchNow=()->{controller.setFilter(query,selectedCategory);list.scrollToPosition(0);};

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();
        selectedCategory=state==null?getIntent().getLongExtra(EXTRA_CATEGORY,0):state.getLong("category");
        query=state==null?"":state.getString("query","");
        if(state!=null){pendingScroll=state.getParcelable("list_state");pendingScrollIndex=state.getInt("scroll_index",-1);}
        controller=new CatalogController(new CatalogController.Port(){
            @Override public Cancellable page(String q,long category,String cursor,ScreenLoader.Callback<com.example.shop.model.ProductPage> done){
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
        LinearLayout headline=horizontal();TextView title=text(getString(R.string.app_name),26,INK,true);
        headline.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        headline.addView(button(getString(R.string.explore),true,()->open(RemoteActivity.class)));fill(root,headline);space(root,8);
        LinearLayout nav=horizontal();
        nav.addView(button(getString(R.string.account),false,()->open(AuthActivity.class)),new LinearLayout.LayoutParams(0,dp(48),1));
        View gap=new View(this);nav.addView(gap,new LinearLayout.LayoutParams(dp(8),1));
        nav.addView(button(getString(R.string.settings),false,()->open(SettingsActivity.class)),new LinearLayout.LayoutParams(0,dp(48),1));
        fill(root,nav);space(root,12);
        EditText search=new EditText(this);search.setSingleLine(true);search.setHint(R.string.search_hint);search.setTextSize(16);
        search.setPadding(dp(12),dp(8),dp(12),dp(8));search.setBackground(shape(SURFACE,12));search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});search.setText(query);search.setContentDescription(getString(R.string.search_products));
        fill(root,search);space(root,8);
        categories=new Spinner(this);categories.setContentDescription(getString(R.string.filter_category));
        categories.setBackgroundTintList(android.content.res.ColorStateList.valueOf(accent));fill(root,categories);
        categoryStatus=text("",12,MUTED,false);fill(root,categoryStatus);categoryStatus.setVisibility(View.GONE);
        categoryStatus.setOnClickListener(v->controller.refreshCategories());
        setCategories(Collections.emptyList(),false);space(root,8);
        list=new RecyclerView(this);manager=new LinearLayoutManager(this);list.setLayoutManager(manager);list.setHasFixedSize(true);
        list.setItemAnimator(null);adapter=new ProductAdapter(this,p->navigator.product(p.id));
        list.setAdapter(adapter);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        stateView=new StateView(this,()->controller.retry());fill(root,stateView);
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            @Override public void onTextChanged(CharSequence s,int st,int before,int count){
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
        else if(screen.kind==ScreenState.Kind.ERROR)message=getString(R.string.product_load_error);
        stateView.show(screen.kind,message);
        if((screen.kind==ScreenState.Kind.CONTENT||screen.kind==ScreenState.Kind.EMPTY)&&pendingScroll!=null){
            if(ScrollRestoration.needsMore(pendingScrollIndex,adapter.size(),hasMore)){controller.next();return;}
            manager.onRestoreInstanceState(pendingScroll);pendingScroll=null;pendingScrollIndex=-1;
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
    @Override protected void onDestroy(){debounce.removeCallbacksAndMessages(null);controller.close();super.onDestroy();}
}
