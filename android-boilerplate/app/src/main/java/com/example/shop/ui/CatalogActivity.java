package com.example.shop.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.content.Intent;
import android.graphics.Color;
import android.text.*;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.shop.model.*;
import java.util.*;
import java.util.concurrent.Future;

public final class CatalogActivity extends AppActivity {
    public static final String EXTRA_CATEGORY="category_id";
    private EditText search;
    private Spinner categories;
    private TextView status,categoryStatus;
    private Button retry;
    private RecyclerView list;
    private LinearLayoutManager manager;
    private ProductAdapter adapter;
    private final Handler debounce=new Handler(Looper.getMainLooper());
    private final List<Category> choices=new ArrayList<>();
    private long selectedCategory;
    private String query="",cursor;
    private int generation;
    private boolean loading,finished,failed;
    private Future<?> loadTask;
    private final Runnable performSearch=()->resetAndLoad();
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);root();
        selectedCategory=state==null?getIntent().getLongExtra(EXTRA_CATEGORY,0):state.getLong("category");
        query=state==null?"":state.getString("query","");
        LinearLayout headline=horizontal();TextView title=text("Everyday Shop",26,INK,true);
        headline.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        Button explore=button("Explore",true,()->open(RemoteActivity.class));headline.addView(explore);
        fill(root,headline);space(root,8);
        LinearLayout nav=horizontal();
        nav.addView(button("Account",false,()->open(AuthActivity.class)),new LinearLayout.LayoutParams(0,dp(48),1));
        View gap=new View(this);nav.addView(gap,new LinearLayout.LayoutParams(dp(8),1));
        nav.addView(button("Settings",false,()->open(SettingsActivity.class)),new LinearLayout.LayoutParams(0,dp(48),1));
        fill(root,nav);space(root,12);
        search=new EditText(this);search.setSingleLine(true);search.setHint("Search title or category");search.setTextSize(16);
        search.setPadding(dp(12),dp(8),dp(12),dp(8));search.setBackground(shape(SURFACE,12));search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.setFilters(new InputFilter[]{new InputFilter.LengthFilter(100)});search.setText(query);search.setContentDescription("Search products");
        fill(root,search);space(root,8);
        categories=new Spinner(this);categories.setContentDescription("Filter by category");categories.setBackgroundTintList(android.content.res.ColorStateList.valueOf(accent));
        fill(root,categories);categoryStatus=text("",12,MUTED,false);fill(root,categoryStatus);categoryStatus.setVisibility(View.GONE);categoryStatus.setOnClickListener(v->syncCategories());
        setCategories(Collections.emptyList(),false);
        space(root,8);
        list=new RecyclerView(this);manager=new LinearLayoutManager(this);list.setLayoutManager(manager);list.setHasFixedSize(true);
        list.setItemAnimator(null);adapter=new ProductAdapter(this,p->startActivity(new Intent(this,ProductDetailActivity.class).putExtra(ProductDetailActivity.EXTRA_PRODUCT,p.id)));
        list.setAdapter(adapter);root.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        status=text("",13,MUTED,false);status.setGravity(android.view.Gravity.CENTER);fill(root,status);
        retry=button("Retry",true,()->{failed=false;loadNext();});fill(root,retry);retry.setVisibility(View.GONE);
        search.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            @Override public void onTextChanged(CharSequence s,int st,int before,int count){
                query=s.toString().trim();invalidateLoad();debounce.removeCallbacks(performSearch);debounce.postDelayed(performSearch,300);
            }
            @Override public void afterTextChanged(Editable e){}
        });
        search.setOnEditorActionListener((v,action,event)->{
            if(action==EditorInfo.IME_ACTION_SEARCH){debounce.removeCallbacks(performSearch);resetAndLoad();return true;}return false;
        });
        categories.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){
                if(pos>=0&&pos<choices.size()){
                    long newId=choices.get(pos).id;
                    if(newId!=selectedCategory){selectedCategory=newId;debounce.removeCallbacks(performSearch);resetAndLoad();}
                }
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> p){}
        });
        list.addOnScrollListener(new RecyclerView.OnScrollListener(){
            @Override public void onScrolled(RecyclerView view,int dx,int dy){
                if(dy>0&&manager.findLastVisibleItemPosition()>=adapter.getItemCount()-5)loadNext();
            }
        });
        syncCategories();resetAndLoad();
    }
    private void setCategories(List<Category> values,boolean authoritative){
        // Preserve a requested filter until the authoritative category response arrives.
        choices.clear();choices.add(new Category(0,"All categories",0,""));choices.addAll(values);
        int index=0;for(int i=0;i<choices.size();i++)if(choices.get(i).id==selectedCategory)index=i;
        if(index==0&&selectedCategory>0&&!authoritative){
            choices.add(new Category(selectedCategory,"Selected category",0,""));index=choices.size()-1;
        }
        boolean removed=authoritative&&index==0&&selectedCategory>0;
        if(removed)selectedCategory=0;
        ArrayAdapter<Category> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,new ArrayList<>(choices));a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        categories.setAdapter(a);categories.setSelection(index);
        if(removed&&adapter!=null){debounce.removeCallbacks(performSearch);resetAndLoad();}
    }
    private void syncCategories(){
        categoryStatus.setVisibility(View.VISIBLE);categoryStatus.setText("Refreshing categories…");categoryStatus.setClickable(false);
        tasks.run(app.catalog::cachedCategories,values->{
            setCategories(values,false);
            tasks.run(app.catalog::refreshCategories,fresh->{setCategories(fresh,true);categoryStatus.setVisibility(View.GONE);},
                error->{categoryStatus.setText("Category refresh unavailable · Tap to retry");categoryStatus.setClickable(true);});
        },error->{
            tasks.run(app.catalog::refreshCategories,fresh->{setCategories(fresh,true);categoryStatus.setVisibility(View.GONE);},
                e->{categoryStatus.setText("Category refresh unavailable · Tap to retry");categoryStatus.setClickable(true);});
        });
    }
    private void invalidateLoad(){generation++;tasks.cancel(loadTask);loading=false;failed=false;finished=true;}
    private void resetAndLoad(){
        invalidateLoad();finished=false;cursor=null;adapter.loading();list.scrollToPosition(0);loadNext();
    }
    private void loadNext(){
        if(loading||finished||failed)return;
        loading=true;retry.setVisibility(View.GONE);
        status.setText(cursor==null?"Loading products…":"Loading more…");
        final int requestGeneration=generation;final String requestCursor=cursor,requestQuery=query;final long requestCategory=selectedCategory;
        loadTask=tasks.run(()->app.catalog.products(requestQuery,requestCategory,requestCursor),page->{
            if(generation!=requestGeneration)return;
            loading=false;adapter.append(page.items);cursor=page.nextCursor;
            finished=cursor==null||cursor.equals(requestCursor);
            status.setText(adapter.size()==0?"No matching products":finished?"End of results":"");
            if(!finished)list.post(()->{if(generation==requestGeneration&&!list.canScrollVertically(1))loadNext();});
        },error->{
            if(generation!=requestGeneration)return;
            loading=false;failed=true;if(requestCursor==null)adapter.reset();
            status.setText("Could not load products.");retry.setVisibility(View.VISIBLE);
        });
    }
    @Override protected void onSaveInstanceState(Bundle state){state.putLong("category",selectedCategory);state.putString("query",query);super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){debounce.removeCallbacksAndMessages(null);super.onDestroy();}
}
