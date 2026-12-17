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
    private final List<T> itemsView=Collections.unmodifiableList(items);
    private final Set<Long> seen=new HashSet<>();
    private final Set<String> cursors=new HashSet<>();
    private String cursor;
    private boolean loading,finished,failed;
    public PaginationState(Id<T> ids){this.ids=ids;}
    public void reset(){items.clear();seen.clear();cursors.clear();cursor=null;loading=false;finished=false;failed=false;}
    public boolean begin(){if(loading||finished||failed)return false;loading=true;return true;}
    public int append(List<T> page,String nextCursor){
        if(!loading)throw new IllegalStateException("No page in progress");
        int before=items.size();
        for(T item:page)if(seen.add(ids.id(item)))items.add(item);
        finished=nextCursor==null||nextCursor.equals(cursor)||!cursors.add(nextCursor)||items.size()==before;
        cursor=nextCursor;loading=false;failed=false;return items.size()-before;
    }
    public void fail(){loading=false;failed=true;}
    public void retry(){failed=false;}
    /** Read-only live view; consumers must use it on the presentation thread. */
    public List<T> items(){return itemsView;}
    public String cursor(){return cursor;}
    public boolean isLoading(){return loading;}
    public boolean isFinished(){return finished;}
    public boolean isFailed(){return failed;}
}
