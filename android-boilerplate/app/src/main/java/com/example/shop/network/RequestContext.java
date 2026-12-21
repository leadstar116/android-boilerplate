package com.example.shop.network;

import java.io.Closeable;
import java.net.HttpURLConnection;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** One cancellable deadline, beginning when work enters an Activity queue. */
public final class RequestContext {
    public interface Clock {long nanoTime();long wallTimeMillis();}
    public static final Clock SYSTEM=new Clock(){
        public long nanoTime(){return System.nanoTime();}
        public long wallTimeMillis(){return System.currentTimeMillis();}
    };
    private static final ThreadLocal<RequestContext> CURRENT=new ThreadLocal<>();
    private static final ThreadPoolExecutor FALLBACK_CLEANUP=new ThreadPoolExecutor(1,2,30,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(32),task->{Thread thread=new Thread(task,"shop-connection-cleanup");thread.setDaemon(true);return thread;});
    private final Clock clock;
    private final Executor cleanup;
    private final long deadlineNanos;
    private final AtomicInteger state=new AtomicInteger(); // 0 active, 1 cancelled, 2 expired, 3 finished
    private final Object lock=new Object();
    private HttpURLConnection connection;
    private Closeable stream;
    private Thread worker;
    private volatile boolean cleanupRejected;
    public RequestContext(Clock clock,long budgetMillis){this(clock,budgetMillis,FALLBACK_CLEANUP);}
    public RequestContext(Clock clock,long budgetMillis,Executor cleanup){
        this.clock=clock;this.cleanup=cleanup;this.deadlineNanos=clock.nanoTime()+budgetMillis*1_000_000L;
    }
    public static RequestContext current(){return CURRENT.get();}
    public static void checkCurrent() throws NetworkFailure {RequestContext context=CURRENT.get();if(context!=null)context.check();}
    public void enter(){synchronized(lock){worker=Thread.currentThread();}CURRENT.set(this);}
    public void leave(){CURRENT.remove();synchronized(lock){worker=null;}}
    public long remainingMillis(){
        long nanos=deadlineNanos-clock.nanoTime();
        return nanos<=0?0:(nanos+999_999L)/1_000_000L;
    }
    public boolean isCancelled(){return state.get()==1;}
    public boolean isActive(){return state.get()==0;}
    public boolean needsWorkerCleanup(){return cleanupRejected;}
    public boolean isExpired(){return state.get()==2||state.get()==0&&remainingMillis()==0;}
    public void check() throws NetworkFailure {
        int s=state.get();
        if(s==1)throw new NetworkFailure(NetworkFailure.Kind.CANCELLED,"Request cancelled");
        if(s==2||remainingMillis()==0){expire();throw new NetworkFailure(NetworkFailure.Kind.TIMEOUT,"Request timed out");}
        if(s!=0||Thread.currentThread().isInterrupted())throw new NetworkFailure(NetworkFailure.Kind.CANCELLED,"Request cancelled");
    }
    public boolean cancel(){return stop(1);}
    public boolean expire(){return stop(2);}
    private boolean stop(int target){
        if(!state.compareAndSet(0,target))return false;
        HttpURLConnection c;Closeable s;Thread t;
        synchronized(lock){c=connection;s=stream;t=worker;lock.notifyAll();}
        dispatchCleanup(c,s);
        if(t!=null&&t!=Thread.currentThread())t.interrupt();
        return true;
    }
    private void dispatchCleanup(HttpURLConnection c,Closeable s){
        if(c==null&&s==null)return;
        try{cleanup.execute(()->{
            if(s!=null)try{s.close();}catch(Exception ignored){}
            if(c!=null)try{c.disconnect();}catch(RuntimeException ignored){}
        });}catch(RejectedExecutionException ignored){
            // The request worker retains its own finally cleanup; never run platform close on caller/timer.
            cleanupRejected=true;
        }
    }
    public void finish(){state.compareAndSet(0,3);synchronized(lock){connection=null;stream=null;worker=null;lock.notifyAll();}}
    public void connection(HttpURLConnection value) throws NetworkFailure {
        synchronized(lock){if(state.get()==0){connection=value;return;}}
        dispatchCleanup(value,null);check();
    }
    public void stream(Closeable value) throws NetworkFailure {
        synchronized(lock){if(state.get()==0){stream=value;return;}}
        dispatchCleanup(null,value);check();
    }
    public void clearStream(Closeable value){synchronized(lock){if(stream==value)stream=null;}}
    public void clearConnection(HttpURLConnection value){synchronized(lock){if(connection==value)connection=null;}}
    public void await(long millis) throws NetworkFailure {
        long until=clock.nanoTime()+millis*1_000_000L;
        while(true){
            check();long left=until-clock.nanoTime();if(left<=0)return;
            synchronized(lock){
                try{lock.wait(Math.max(1,(left+999_999L)/1_000_000L));}
                catch(InterruptedException error){Thread.currentThread().interrupt();check();}
            }
        }
    }
}
