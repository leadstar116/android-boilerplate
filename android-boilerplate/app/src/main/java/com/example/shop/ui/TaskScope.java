package com.example.shop.ui;

import android.os.Handler;
import android.os.Looper;
import java.util.*;
import java.util.concurrent.*;
import com.example.shop.presentation.Cancellable;
import com.example.shop.presentation.ScreenLoader;

final class TaskScope {
    interface Result<T>{void accept(T value);}
    private final ThreadPoolExecutor executor;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Set<FutureTask<?>> tasks=new HashSet<>();
    private boolean closed;
    TaskScope(ThreadPoolExecutor executor){this.executor=executor;}
    <T> Future<?> run(Callable<T> call,Result<T> success,Result<Exception> failure){
        if(closed)return null;
        FutureTask<T> task=new FutureTask<T>(call){
            @Override protected void done(){
                main.post(()->{
                    tasks.remove(this);
                    if(closed||isCancelled())return;
                    try{success.accept(get());}
                    catch(ExecutionException e){
                        Throwable cause=e.getCause();
                        failure.accept(cause instanceof Exception?(Exception)cause:new Exception(cause));
                    }catch(InterruptedException e){Thread.currentThread().interrupt();}
                    catch(CancellationException ignored){}
                });
            }
        };
        tasks.add(task);
        try{executor.execute(task);}catch(RejectedExecutionException e){tasks.remove(task);main.post(()->{if(!closed)failure.accept(e);});}
        return task;
    }
    <T> Cancellable call(Callable<T> call,ScreenLoader.Callback<T> callback){
        Future<?> future=run(call,value->callback.done(value,null),error->callback.done(null,error));
        return ()->cancel(future);
    }
    void cancel(Future<?> task){if(task!=null){task.cancel(true);if(task instanceof Runnable)executor.remove((Runnable)task);}}
    void close(){closed=true;for(FutureTask<?> task:new ArrayList<>(tasks))cancel(task);tasks.clear();main.removeCallbacksAndMessages(null);}
}
