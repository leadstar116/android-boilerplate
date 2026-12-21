package com.example.shop.ui;

import android.os.Handler;
import android.os.Looper;
import com.example.shop.network.ApiClient;
import com.example.shop.network.NetworkFailure;
import com.example.shop.network.RequestContext;
import com.example.shop.presentation.Cancellable;
import com.example.shop.presentation.ScreenLoader;
import java.util.Set;
import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.ConcurrentHashMap;

/** Activity lifetime: queue deadline, active connection cancellation and one terminal callback. */
final class TaskScope {
    interface Dispatcher {void post(Runnable task);void clear();}
    private static final class AndroidDispatcher implements Dispatcher {
        final Handler handler=new Handler(Looper.getMainLooper());
        public void post(Runnable task){handler.post(task);}
        public void clear(){handler.removeCallbacksAndMessages(null);}
    }
    private final ThreadPoolExecutor executor;
    private final ScheduledExecutorService scheduler;
    private final Executor cleanup;
    private final Dispatcher main;
    private final long budgetMillis;
    private final Set<Work<?>> tasks=Collections.newSetFromMap(new ConcurrentHashMap<Work<?>,Boolean>());
    private volatile boolean closed;
    TaskScope(ThreadPoolExecutor executor,ScheduledExecutorService scheduler){this(executor,scheduler,null,new AndroidDispatcher(),ApiClient.DEADLINE_MILLIS);}
    TaskScope(ThreadPoolExecutor executor,ScheduledExecutorService scheduler,Executor cleanup){this(executor,scheduler,cleanup,new AndroidDispatcher(),ApiClient.DEADLINE_MILLIS);}
    TaskScope(ThreadPoolExecutor executor,ScheduledExecutorService scheduler,Dispatcher main,long budgetMillis){
        this(executor,scheduler,null,main,budgetMillis);
    }
    TaskScope(ThreadPoolExecutor executor,ScheduledExecutorService scheduler,Executor cleanup,Dispatcher main,long budgetMillis){
        if(budgetMillis<=0||budgetMillis>ApiClient.DEADLINE_MILLIS)throw new IllegalArgumentException("Invalid deadline");
        this.executor=executor;this.scheduler=scheduler;this.cleanup=cleanup;this.main=main;this.budgetMillis=budgetMillis;
    }
    private final class Work<T> implements Cancellable {
        final RequestContext context=cleanup==null?new RequestContext(RequestContext.SYSTEM,budgetMillis):
            new RequestContext(RequestContext.SYSTEM,budgetMillis,cleanup);
        final ScreenLoader.Callback<T> callback;
        final FutureTask<T> future;
        final AtomicBoolean terminal=new AtomicBoolean();
        volatile boolean cancelled;
        ScheduledFuture<?> alarm;
        Work(Callable<T> call,ScreenLoader.Callback<T> callback){
            this.callback=callback;
            future=new FutureTask<T>(()->{
                context.enter();
                try{context.check();return call.call();}
                finally{context.leave();}
            }){
                @Override protected void done(){complete();}
            };
        }
        void start(){
            tasks.add(this);
            try{
                alarm=scheduler.schedule(()->{
                    if(context.expire()){
                        future.cancel(true);executor.remove(future);
                        deliver(null,new NetworkFailure(NetworkFailure.Kind.TIMEOUT,"Request timed out"));
                    }
                },budgetMillis,TimeUnit.MILLISECONDS);
                executor.execute(future);
            }catch(RejectedExecutionException error){
                if(alarm!=null)alarm.cancel(false);
                context.finish();future.cancel(false);tasks.remove(this);
                deliver(null,new NetworkFailure(NetworkFailure.Kind.QUEUE,"Please retry shortly"));
            }
        }
        void complete(){
            tasks.remove(this);if(alarm!=null)alarm.cancel(false);
            try{
                if(future.isCancelled())return;
                T value=future.get();
                if(context.isExpired())deliver(null,new NetworkFailure(NetworkFailure.Kind.TIMEOUT,"Request timed out"));
                else deliver(value,null);
            }catch(ExecutionException error){
                if(context.isExpired()){deliver(null,new NetworkFailure(NetworkFailure.Kind.TIMEOUT,"Request timed out"));return;}
                Throwable cause=error.getCause();
                deliver(null,cause instanceof Exception?(Exception)cause:new Exception(cause));
            }catch(InterruptedException error){Thread.currentThread().interrupt();}
            catch(CancellationException ignored){}
            finally{context.finish();}
        }
        void deliver(T value,Exception error){
            if(!terminal.compareAndSet(false,true))return;
            main.post(()->{if(!closed&&!cancelled&&!context.isCancelled())callback.done(value,error);});
        }
        @Override public void cancel(){
            boolean won=context.cancel();
            if(won||!context.isExpired())cancelled=true;
            future.cancel(true);executor.remove(future);
            if(alarm!=null)alarm.cancel(false);tasks.remove(this);
        }
    }
    synchronized <T> Cancellable call(Callable<T> call,ScreenLoader.Callback<T> callback){
        if(closed)return ()->{};
        Work<T> work=new Work<>(call,callback);work.start();return work;
    }
    synchronized void close(){closed=true;for(Work<?> task:new ArrayList<>(tasks))task.cancel();main.clear();}
}
