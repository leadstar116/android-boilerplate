package com.example.shop.presentation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Cursor state and duplicate suppression independent of Android views. */
public final class PaginationState<T> {
    public interface Id<T> { long id(T item); }
    private final Id<T> ids;
    private final List<T> items=new ArrayList<>();
    private final Set<Long> seen=new HashSet<>();
    private String cursor;
    private boolean loading,finished,failed;
    public PaginationState(Id<T> ids){this.ids=ids;}
    public void reset(){items.clear();seen.clear();cursor=null;loading=false;finished=false;failed=false;}
    public boolean begin(){if(loading||finished||failed)return false;loading=true;return true;}
    public int append(List<T> page,String nextCursor){
        if(!loading)throw new IllegalStateException("No page in progress");
        int before=items.size();
        for(T item:page)if(seen.add(ids.id(item)))items.add(item);
        finished=nextCursor==null||nextCursor.equals(cursor);
        cursor=nextCursor;loading=false;failed=false;return items.size()-before;
    }
    public void fail(){loading=false;failed=true;}
    public void retry(){failed=false;}
    public List<T> items(){return Collections.unmodifiableList(new ArrayList<>(items));}
    public String cursor(){return cursor;}
    public boolean isLoading(){return loading;}
    public boolean isFinished(){return finished;}
    public boolean isFailed(){return failed;}
}
