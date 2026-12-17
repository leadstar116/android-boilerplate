package com.example.shop.presentation;

import java.util.HashMap;
import java.util.Map;

/** Owns one request per purpose and rejects responses from cancelled/replaced requests. */
public final class RequestTracker {
    private final Map<String,Entry> active=new HashMap<>();
    private long nextId;
    private boolean closed;
    private static final class Entry {
        final long id; final String input; Cancellable work;
        Entry(long id,String input){this.id=id;this.input=input;}
    }
    public synchronized long begin(String purpose,String input){
        if(closed)return -1;
        Entry old=active.get(purpose);
        if(old!=null&&old.input.equals(input))return -1;
        if(old!=null&&old.work!=null)old.work.cancel();
        Entry fresh=new Entry(++nextId,input);active.put(purpose,fresh);return fresh.id;
    }
    public synchronized void attach(String purpose,long id,Cancellable work){
        if(work==null)throw new IllegalArgumentException("Request handle required");
        Entry current=active.get(purpose);
        if(current==null||current.id!=id||closed){work.cancel();return;}
        current.work=work;
    }
    public synchronized boolean complete(String purpose,long id){
        Entry current=active.get(purpose);
        if(current==null||current.id!=id||closed)return false;
        active.remove(purpose);return true;
    }
    public synchronized void cancel(String purpose){
        Entry current=active.remove(purpose);
        if(current!=null&&current.work!=null)current.work.cancel();
    }
    public synchronized void close(){
        closed=true;
        for(Entry entry:active.values())if(entry.work!=null)entry.work.cancel();
        active.clear();
    }
}
