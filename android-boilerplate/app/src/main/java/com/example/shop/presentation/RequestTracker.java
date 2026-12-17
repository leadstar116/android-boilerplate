package com.example.shop.presentation;

import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;

/** Owns one request per purpose and rejects responses from cancelled/replaced requests. */
public final class RequestTracker {
    private final Map<String,Entry> active=new HashMap<>();
    private long nextId;
    private boolean closed;
    private static final class Entry {
        final long id; final String input; Cancellable work;
        Entry(long id,String input){this.id=id;this.input=input;}
    }
    public long begin(String purpose,String input){
        Cancellable previous;
        long ticket;
        synchronized(this){
            if(closed)return -1;
            Entry old=active.get(purpose);
            if(old!=null&&old.input.equals(input))return -1;
            Entry fresh=new Entry(++nextId,input);
            active.put(purpose,fresh);
            previous=old==null?null:old.work;
            ticket=fresh.id;
        }
        cancelSafely(previous);
        return ticket;
    }
    public void attach(String purpose,long id,Cancellable work){
        if(work==null)throw new IllegalArgumentException("Request handle required");
        synchronized(this){
            Entry current=active.get(purpose);
            if(current!=null&&current.id==id&&!closed){current.work=work;return;}
        }
        cancelSafely(work);
    }
    public synchronized boolean complete(String purpose,long id){
        Entry current=active.get(purpose);
        if(current==null||current.id!=id||closed)return false;
        active.remove(purpose);return true;
    }
    public void cancel(String purpose){
        Cancellable work;
        synchronized(this){Entry current=active.remove(purpose);work=current==null?null:current.work;}
        cancelSafely(work);
    }
    public void close(){
        List<Cancellable> work=new ArrayList<>();
        synchronized(this){
            if(closed)return;
            closed=true;
            for(Entry entry:active.values())if(entry.work!=null)work.add(entry.work);
            active.clear();
        }
        for(Cancellable handle:work)cancelSafely(handle);
    }
    private static void cancelSafely(Cancellable work){
        if(work!=null)try{work.cancel();}catch(RuntimeException ignored){}
    }
}
