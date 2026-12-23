package com.example.shop.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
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
import java.util.*;

public final class CatalogActivity extends AppActivity {
    @Override protected int horizontalInsetDp(){
        int width=getResources().getConfiguration().screenWidthDp;
        return width<360?14:width<470?19:16;
    }
    public static final String EXTRA_CATEGORY="category_id";
    private final Handler debounce=new Handler(Looper.getMainLooper());
    private final List<Category> choices=new ArrayList<>();
    private final List<Category> knownCategories=new ArrayList<>();
    private final CatalogAnchorCoordinator anchors=new CatalogAnchorCoordinator();
    private boolean categoriesAuthoritative;
    private CatalogController controller;
    private ProductAdapter adapter;
    private LinearLayoutManager manager;
    private RecyclerView list;
    private HorizontalScrollView categoryScroll;
    private LinearLayout categoryChips;
    private Button clearAll,categoryRetry;
    private Button filterToggle;
    private ScrollView filterPanel;
    private LinearLayout filterContent;
    private boolean filtersOpen,compactFilters;
    private TextView categoryStatus;
    private EditText searchField;
    private boolean programmaticFilter;
    private int pageCallCount;
    private boolean lastHasMore;
    private ScreenState.Kind displayedKind=ScreenState.Kind.LOADING;
    private CatalogAnchorCoordinator.Ticket positionTicket;
    private long selectedCategory;
    private String query="";
    private final Runnable searchNow=()->{controller.setFilter(query,selectedCategory);list.scrollToPosition(0);};

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();
        boolean navigation=getIntent().getBooleanExtra(EXTRA_NAVIGATION,false);
        NavigationState.ShopAnchor target;
        if(navigation){
            target=services.navigation().shop();
            boolean categoryAction=navigationCommand(getIntent())==NavigationState.Command.APPLY_CATEGORY;
            selectedCategory=categoryAction?getIntent().getLongExtra(EXTRA_CATEGORY,0):target.categoryId;
            query=categoryAction?"":target.query;
            if(!categoryAction)anchors.restore(target);
            getIntent().removeExtra(EXTRA_NAVIGATION);getIntent().removeExtra(EXTRA_NAVIGATION_COMMAND);
        }else{
            target=state==null?services.navigation().shop():(NavigationState.ShopAnchor)state.getSerializable("shop_anchor");
            if(target==null)target=new NavigationState.ShopAnchor(state==null?"":state.getString("query",""),
                state==null?getIntent().getLongExtra(EXTRA_CATEGORY,0):state.getLong("category"),
                state==null?0:Math.max(0,state.getInt("scroll_index",0)),0);
            selectedCategory=target.categoryId;query=target.query;anchors.restore(target);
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
        filterToggle=button(getString(R.string.show_filters),false,()->{
            filtersOpen=!filtersOpen;updateFilterPanel();
        });
        filterToggle.setVisibility(View.GONE);fill(root,filterToggle);
        filterPanel=new ScrollView(this);filterPanel.setFillViewport(false);
        filterContent=vertical();filterPanel.addView(filterContent,new ScrollView.LayoutParams(-1,-2));
        root.addView(filterPanel,new LinearLayout.LayoutParams(-1,-2));
        fill(filterContent,text(getString(R.string.catalog_heading),23,INK,true));space(filterContent,8);
        fill(filterContent,text(getString(R.string.search_products),com.example.shop.data.ThemeTokens.LABEL_SP,INK,true));space(filterContent,4);
        ShopControls.SearchControl searchControl=new ShopControls.SearchControl(this,query);
        EditText search=searchControl.input;searchField=search;search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});
        fill(filterContent,searchControl);space(filterContent,8);
        fill(filterContent,text(getString(R.string.filter_category),com.example.shop.data.ThemeTokens.LABEL_SP,INK,true));space(filterContent,4);
        categoryScroll=new HorizontalScrollView(this);categoryScroll.setHorizontalScrollBarEnabled(false);
        categoryScroll.setContentDescription(getString(R.string.filter_category));
        categoryChips=horizontal();categoryScroll.addView(categoryChips);fill(filterContent,categoryScroll);
        clearAll=button(getString(R.string.clear_all_filters),false,this::clearAllFilters);
        fill(filterContent,clearAll);
        categoryStatus=text("",12,MUTED,false);fill(filterContent,categoryStatus);categoryStatus.setVisibility(View.GONE);
        categoryRetry=button(getString(R.string.retry_categories),false,()->controller.refreshCategories());
        fill(filterContent,categoryRetry);categoryRetry.setVisibility(View.GONE);
        setCategories(Collections.emptyList(),false);space(filterContent,8);
        list=new RecyclerView(this);manager=new LinearLayoutManager(this);list.setLayoutManager(manager);list.setHasFixedSize(false);
        list.setItemAnimator(null);adapter=new ProductAdapter(this,p->navigator.product(p.id),()->controller.retry());
        list.setAdapter(adapter);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        bottomNav(NavigationState.Tab.SHOP);
        root.addOnLayoutChangeListener((v,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom)->updateFilterPanel());
        View.OnFocusChangeListener searchFocus=search.getOnFocusChangeListener();
        search.setOnFocusChangeListener((v,focused)->{
            if(searchFocus!=null)searchFocus.onFocusChange(v,focused);
            if(focused&&compactFilters){filtersOpen=true;updateFilterPanel();}
        });
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            @Override public void onTextChanged(CharSequence s,int st,int before,int count){
                if(programmaticFilter)return;
                query=s.toString().trim();anchors.filterChanged();updateClearAll();
                controller.invalidatePending();list.scrollToPosition(0);
                debounce.removeCallbacks(searchNow);debounce.postDelayed(searchNow,300);
            }
            @Override public void afterTextChanged(Editable e){}
        });
        search.setOnEditorActionListener((v,action,event)->{
            if(action==EditorInfo.IME_ACTION_SEARCH){debounce.removeCallbacks(searchNow);searchNow.run();return true;}return false;
        });
        list.addOnScrollListener(new RecyclerView.OnScrollListener(){
            @Override public void onScrolled(RecyclerView view,int dx,int dy){
                if(dy>0&&manager.findLastVisibleItemPosition()>=adapter.size()-4)controller.next();
            }
            @Override public void onScrollStateChanged(RecyclerView view,int state){
                if(state==RecyclerView.SCROLL_STATE_DRAGGING||state==RecyclerView.SCROLL_STATE_SETTLING)
                    anchors.filterChanged();
            }
        });
        list.addOnLayoutChangeListener((view,left,top,right,bottom,oldLeft,oldTop,oldRight,oldBottom)->completeAnchorIfVisible(positionTicket));
        list.getViewTreeObserver().addOnGlobalLayoutListener(()->completeAnchorIfVisible(positionTicket));
        controller.loadCategories();controller.setFilter(query,selectedCategory);
    }
    void onNavigationIntent(android.content.Intent intent,NavigationState.Command command){
        positionTicket=null;
        NavigationState.ShopAnchor anchor=services.navigation().shop();
        if(command==NavigationState.Command.APPLY_CATEGORY){
            long category=intent.getLongExtra(EXTRA_CATEGORY,0);
            if(category<0)category=0;
            anchor=new NavigationState.ShopAnchor("",category,0,0);
        }
        if(CatalogCategoryPolicy.resolve(anchor.categoryId,knownCategories,categoriesAuthoritative)==CatalogCategoryPolicy.Resolution.REMOVED){
            anchor=new NavigationState.ShopAnchor(anchor.query,0,0,0);
            if(ownsRoute(services.navigation().current()))services.navigation().shop(anchor);
        }
        final NavigationState.ShopAnchor requested=anchor;
        CatalogRoutePlan plan=CatalogRoutePlan.decide(command,anchor,query,selectedCategory,adapter.size());
        if(plan.filterRequest){
            programmaticFilter=true;
            query=anchor.query;selectedCategory=anchor.categoryId;
            debounce.removeCallbacks(searchNow);
            searchField.setText(query);
            setCategories(knownCategories,categoriesAuthoritative,false);
            programmaticFilter=false;
            anchors.filterChanged();
            if(command==NavigationState.Command.RESTORE)anchors.restore(requested);
            controller.setFilter(query,selectedCategory);
            if(list!=null)list.scrollToPosition(0);
        }else{
            programmaticFilter=true;
            selectedCategory=anchor.categoryId;setCategories(knownCategories,categoriesAuthoritative,false);
            programmaticFilter=false;
            anchors.restore(anchor);
            if(plan.scrollLoaded){
                manager.scrollToPositionWithOffset(anchor.firstVisible,anchor.offsetPx);
                schedulePosition(lastHasMore);
            }else controller.replay();
        }
    }
    void renderProducts(ScreenState<List<Product>> screen,boolean append,boolean hasMore){
        displayedKind=screen.kind;lastHasMore=hasMore;positionTicket=null;
        if(screen.kind==ScreenState.Kind.LOADING&&screen.data.isEmpty()){
            adapter.loading();adapter.status(ScreenState.Kind.LOADING,getString(R.string.loading_products),null);return;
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
        adapter.status(screen.kind,message,screen.failure);
        if(screen.kind==ScreenState.Kind.CONTENT||screen.kind==ScreenState.Kind.EMPTY){
            CatalogAnchorCoordinator.Step step=anchors.step(query,selectedCategory,adapter.size(),hasMore,true);
            if(step==CatalogAnchorCoordinator.Step.MORE){if(ownsRoute(services.navigation().current()))controller.next();return;}
            if(step==CatalogAnchorCoordinator.Step.EMPTY&&screen.kind==ScreenState.Kind.EMPTY&&
                ownsRoute(services.navigation().current())){
                anchors.positioned();services.navigation().shop(new NavigationState.ShopAnchor(query,selectedCategory,0,0));
            }
            if(step==CatalogAnchorCoordinator.Step.POSITION)schedulePosition(hasMore);
        }
        if(screen.kind==ScreenState.Kind.CONTENT&&hasMore){
            final long generation=controller.pageGeneration();
            list.post(()->{
                if(!isDestroyed()&&generation==controller.pageGeneration()&&displayedKind==ScreenState.Kind.CONTENT&&
                    ownsRoute(services.navigation().current())&&!list.canScrollVertically(1))controller.next();
            });
        }
    }
    void renderCategories(List<Category> values,boolean authoritative,ScreenState.Kind status){
        if(status==ScreenState.Kind.ERROR||status==ScreenState.Kind.OFFLINE){
            categoryStatus.setText(R.string.category_refresh_error);categoryStatus.setVisibility(View.VISIBLE);
            categoryRetry.setVisibility(View.VISIBLE);return;
        }
        setCategories(values,authoritative,true);
        categoryRetry.setVisibility(View.GONE);
        categoryStatus.setVisibility(authoritative?View.GONE:View.VISIBLE);
        categoryStatus.setText(R.string.refreshing_categories);
    }
    private void setCategories(List<Category> values,boolean authoritative){setCategories(values,authoritative,false);}
    private void setCategories(List<Category> values,boolean authoritative,boolean reloadOnRemoval){
        List<Category> source=new ArrayList<>(values);
        knownCategories.clear();knownCategories.addAll(source);categoriesAuthoritative=authoritative;
        choices.clear();choices.add(new Category(0,getString(R.string.all_categories),0,""));choices.addAll(source);
        CatalogCategoryPolicy.Resolution resolution=CatalogCategoryPolicy.resolve(selectedCategory,source,authoritative);
        boolean removed=resolution==CatalogCategoryPolicy.Resolution.REMOVED;
        if(removed){
            selectedCategory=0;anchors.filterChanged();
            if(ownsRoute(services.navigation().current()))services.navigation().shop(new NavigationState.ShopAnchor(query,0,0,0));
        }
        if(resolution==CatalogCategoryPolicy.Resolution.PROVISIONAL)
            choices.add(new Category(selectedCategory,getString(R.string.selected_category),0,""));
        categoryChips.removeAllViews();
        for(Category category:choices){
            Button chip=ShopControls.chip(this,category.title,category.id==selectedCategory,()->selectCategory(category.id));
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-2,-2);params.rightMargin=dp(8);
            categoryChips.addView(chip,params);
        }
        updateClearAll();
        if(removed&&reloadOnRemoval&&adapter!=null){controller.setFilter(query,0);list.scrollToPosition(0);}
    }
    private void selectCategory(long id){
        if(id==selectedCategory)return;
        selectedCategory=id;anchors.filterChanged();debounce.removeCallbacks(searchNow);
        setCategories(knownCategories,categoriesAuthoritative,false);
        controller.setFilter(query,id);list.scrollToPosition(0);
    }
    private void clearAllFilters(){
        if(query.isEmpty()&&selectedCategory==0)return;
        debounce.removeCallbacks(searchNow);anchors.filterChanged();programmaticFilter=true;
        query="";selectedCategory=0;searchField.setText("");programmaticFilter=false;
        setCategories(knownCategories,categoriesAuthoritative,false);
        controller.setFilter("",0);list.scrollToPosition(0);
    }
    private void updateClearAll(){if(clearAll!=null)clearAll.setVisibility(query.isEmpty()&&selectedCategory==0?View.GONE:View.VISIBLE);}
    private void updateFilterPanel(){
        if(root==null||filterPanel==null||filterToggle==null||root.getHeight()==0)return;
        int usable=root.getHeight()-root.getPaddingTop()-root.getPaddingBottom();
        compactFilters=usable<dp(510);
        if(compactFilters&&isKeyboardVisible()&&searchField!=null&&searchField.hasFocus())filtersOpen=true;
        filterToggle.setVisibility(compactFilters?View.VISIBLE:View.GONE);
        filterToggle.setText(getString(filtersOpen?R.string.hide_filters:R.string.show_filters));
        filterPanel.setVisibility(!compactFilters||filtersOpen?View.VISIBLE:View.GONE);
        int wanted=compactFilters?Math.min(dp(220),Math.max(dp(96),usable/3)):-2;
        LinearLayout.LayoutParams params=(LinearLayout.LayoutParams)filterPanel.getLayoutParams();
        if(params.height!=wanted){params.height=wanted;filterPanel.setLayoutParams(params);}
        setBottomNavVisible(!compactFilters||!filtersOpen);
    }
    @Override protected void onSaveInstanceState(Bundle state){
        if(ownsRoute(services.navigation().current()))captureNavigationAnchor();
        state.putLong("category",selectedCategory);state.putString("query",query);
        state.putSerializable("shop_anchor",anchors.capture(query,selectedCategory,
            manager==null?0:Math.max(0,manager.findFirstVisibleItemPosition()),visibleOffset()));
        super.onSaveInstanceState(state);
    }
    @Override protected void captureNavigationAnchor(){
        if(manager==null||!ownsRoute(services.navigation().current()))return;
        services.navigation().shop(anchors.capture(query,selectedCategory,manager.findFirstVisibleItemPosition(),visibleOffset()));
    }
    private int visibleOffset(){
        if(manager==null||list==null)return 0;
        int position=manager.findFirstVisibleItemPosition();View first=manager.findViewByPosition(position);
        return first==null?0:first.getTop()-list.getPaddingTop();
    }
    private void schedulePosition(boolean hasMore){
        if(displayedKind!=ScreenState.Kind.CONTENT||!adapter.hasLoadedRows()||adapter.size()==0)return;
        int position=anchors.position(adapter.size());
        CatalogAnchorCoordinator.Ticket ticket=anchors.ticket(query,selectedCategory,adapter.size(),hasMore,true,
            controller.pageGeneration(),adapter.productIdAt(position));
        if(ticket==null)return;
        positionTicket=ticket;
        manager.scrollToPositionWithOffset(ticket.row,ticket.offset);
        list.post(()->completeAnchorIfVisible(ticket));
    }
    private void completeAnchorIfVisible(CatalogAnchorCoordinator.Ticket ticket){
        if(ticket==null||isDestroyed()||displayedKind!=ScreenState.Kind.CONTENT||
            !ownsRoute(services.navigation().current())||list.getVisibility()!=View.VISIBLE||
            list.getHeight()<=0||list.getWidth()<=0||!adapter.hasLoadedRows())return;
        RecyclerView.ViewHolder holder=list.findViewHolderForAdapterPosition(ticket.row);
        if(holder==null||holder.getItemViewType()!=1)return;
        int actualOffset=holder.itemView.getTop()-list.getPaddingTop();
        if(anchors.complete(ticket,query,selectedCategory,controller.pageGeneration(),holder.getAdapterPosition(),
            holder.getItemId(),actualOffset,true,!list.canScrollVertically(1))){
            positionTicket=null;captureNavigationAnchor();
        }
    }
    @Override protected void onDestroy(){debounce.removeCallbacksAndMessages(null);controller.close();super.onDestroy();}
    int pageCallCount(){return pageCallCount;}
}
