package com.example.shop.network;

import java.io.Closeable;
import java.net.HttpURLConnection;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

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
    // All state, worker, and resource-ownership transitions occur under lock.
    private static final int ACTIVE=0,CANCELLED=1,EXPIRED=2,FINISHED=3;
    private final Object lock=new Object();
    private final Clock clock;
    private final Executor cleanup;
    private final long deadlineNanos;
    private int state=ACTIVE;
    private Thread worker;
    private HttpURLConnection connection;
    private Closeable stream;
    private boolean cleanupPending,cleanupRejected;
    public RequestContext(Clock clock,long budgetMillis){this(clock,budgetMillis,FALLBACK_CLEANUP);}
    public RequestContext(Clock clock,long budgetMillis,Executor cleanup){
        if(clock==null||cleanup==null||budgetMillis<=0)throw new IllegalArgumentException("Invalid request context");
        this.clock=clock;this.cleanup=cleanup;this.deadlineNanos=clock.nanoTime()+budgetMillis*1_000_000L;
    }
    public static RequestContext current(){return CURRENT.get();}
    public static void checkCurrent() throws NetworkFailure {RequestContext context=CURRENT.get();if(context!=null)context.check();}
    public void enter(){
        synchronized(lock){
            if(state==ACTIVE){
                if(worker!=null&&worker!=Thread.currentThread())throw new IllegalStateException("Request already has a worker");
                worker=Thread.currentThread();
            }
        }
        CURRENT.set(this);
    }
    public void leave(){
        CURRENT.remove();
        synchronized(lock){if(worker==Thread.currentThread())worker=null;}
    }
    public long remainingMillis(){
        long nanos=deadlineNanos-clock.nanoTime();
        return nanos<=0?0:(nanos+999_999L)/1_000_000L;
    }
    public boolean isCancelled(){synchronized(lock){return state==CANCELLED;}}
    public boolean isActive(){synchronized(lock){return state==ACTIVE;}}
    public boolean needsWorkerCleanup(){synchronized(lock){return cleanupRejected;}}
    public boolean isExpired(){synchronized(lock){return state==EXPIRED||state==ACTIVE&&remainingMillis()==0;}}
    public void check() throws NetworkFailure {claimOutcome(false,null);}
    /**
     * Final operation boundary. The owned context finishes atomically; an Activity context
     * stays open for later repository calls, but the response has linearized at this check.
     */
    public void claimOutcome(boolean finishOwned,Throwable cause) throws NetworkFailure {
        while(true){
            boolean overdue;
            synchronized(lock){
                if(state==CANCELLED)throw terminal(NetworkFailure.Kind.CANCELLED,cause);
                if(state==EXPIRED)throw terminal(NetworkFailure.Kind.TIMEOUT,cause);
                if(state!=ACTIVE||Thread.currentThread().isInterrupted())throw terminal(NetworkFailure.Kind.CANCELLED,cause);
                overdue=remainingMillis()==0;
                if(!overdue){
                    if(finishOwned){state=FINISHED;worker=null;lock.notifyAll();}
                    return;
                }
            }
            expire();
        }
    }
    private static NetworkFailure terminal(NetworkFailure.Kind kind,Throwable cause){
        String message=kind==NetworkFailure.Kind.TIMEOUT?"Request timed out":"Request cancelled";
        return cause==null?new NetworkFailure(kind,message):new NetworkFailure(kind,message,cause);
    }
    public boolean cancel(){return stop(CANCELLED);}
    public boolean expire(){return stop(EXPIRED);}
    private boolean stop(int target){
        HttpURLConnection capturedConnection;Closeable capturedStream;Thread capturedWorker;
        synchronized(lock){
            if(state!=ACTIVE)return false;
            state=target;
            capturedConnection=connection;capturedStream=stream;capturedWorker=worker;
            cleanupPending=capturedConnection!=null||capturedStream!=null;
            lock.notifyAll();
        }
        boolean accepted=dispatchCleanup(capturedConnection,capturedStream);
        synchronized(lock){
            if(!accepted&&(capturedConnection!=null||capturedStream!=null))cleanupRejected=true;
            cleanupPending=false;lock.notifyAll();
            // Worker release takes this same lock. Never interrupt a thread after it left.
            if(worker==capturedWorker&&capturedWorker!=null&&capturedWorker!=Thread.currentThread())capturedWorker.interrupt();
        }
        return true;
    }
    private boolean dispatchCleanup(HttpURLConnection c,Closeable s){
        if(c==null&&s==null)return true;
        Runnable physical=()->{
            if(s!=null)try{s.close();}catch(Exception ignored){}
            if(c!=null)try{c.disconnect();}catch(RuntimeException ignored){}
        };
        Thread submitting=Thread.currentThread();
        AtomicBoolean inlineFallbackRejected=new AtomicBoolean();
        try{
            cleanup.execute(()->{
                if(Thread.currentThread()==submitting){
                    // An injected inline/caller-runs executor must never perform platform close here.
                    try{FALLBACK_CLEANUP.execute(physical);}
                    catch(RejectedExecutionException ignored){inlineFallbackRejected.set(true);}
                }else physical.run();
            });
            return !inlineFallbackRejected.get();
        }catch(RejectedExecutionException ignored){return false;}
    }
    public void finish(){
        synchronized(lock){
            if(state==ACTIVE)state=FINISHED;
            connection=null;stream=null;worker=null;lock.notifyAll();
        }
    }
    public void connection(HttpURLConnection value) throws NetworkFailure {
        synchronized(lock){if(state==ACTIVE){connection=value;return;}}
        boolean accepted=dispatchCleanup(value,null);
        if(!accepted)synchronized(lock){cleanupRejected=true;}
        check();
    }
    public void stream(Closeable value) throws NetworkFailure {
        synchronized(lock){if(state==ACTIVE){stream=value;return;}}
        boolean accepted=dispatchCleanup(null,value);
        if(!accepted)synchronized(lock){cleanupRejected=true;}
        check();
    }
    /** Transfers a registered stream to normal worker teardown, or leaves it to cleanup. */
    public boolean releaseStream(Closeable value){
        synchronized(lock){
            if(stream==value)stream=null;
            awaitCleanupDispatch();
            return state==ACTIVE||cleanupRejected;
        }
    }
    /** Transfers a registered connection to normal worker teardown, or leaves it to cleanup. */
    public boolean releaseConnection(HttpURLConnection value){
        synchronized(lock){
            if(connection==value)connection=null;
            awaitCleanupDispatch();
            return state==ACTIVE||cleanupRejected;
        }
    }
    private void awaitCleanupDispatch(){
        boolean interrupted=false;
        while(cleanupPending){
            try{lock.wait();}catch(InterruptedException error){interrupted=true;}
        }
        if(interrupted)Thread.currentThread().interrupt();
    }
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
