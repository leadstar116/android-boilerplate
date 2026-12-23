package com.example.shop.presentation;

import java.util.Objects;
import com.example.shop.network.ApiClient;

/** Reusable single-resource presenter. Caller supplies lifecycle-scoped async work. */
public final class ScreenLoader<T> {
    public interface Source<T> { Cancellable load(String key, Callback<T> callback); }
    public interface Callback<T> { void done(T value,Exception error); }
    public interface View<T> { void render(ScreenState<T> state); }
    private final Source<T> source;
    private final View<T> view;
    private final RequestTracker requests=new RequestTracker();
    private T current;
    private String currentKey;
    public ScreenLoader(Source<T> source,View<T> view){this.source=source;this.view=view;}
    public void load(String key){
        Objects.requireNonNull(key,"key");
        long ticket=requests.begin("screen",key);
        if(ticket<0)return;
        if(!key.equals(currentKey)){current=null;currentKey=null;}
        view.render(ScreenState.loading(current));
        requests.attach("screen",ticket,source.load(key,(value,error)->{
            if(!requests.complete("screen",ticket))return;
            if(error!=null){
                if(error instanceof ApiClient.ApiException&&((ApiClient.ApiException)error).status==404){
                    current=null;currentKey=null;
                    view.render(ScreenState.errorHttp(null,FailureKind.type(error),404));
                    return;
                }
                view.render(FailureKind.offline(error)?ScreenState.offline(current,null,FailureKind.type(error)):
                    error instanceof ApiClient.ApiException?ScreenState.errorHttp(current,FailureKind.type(error),((ApiClient.ApiException)error).status):
                    ScreenState.error(current,null,FailureKind.type(error)));
                return;
            }
            current=value;
            currentKey=key;
            view.render(value==null?ScreenState.empty(null):ScreenState.content(value));
        }));
    }
    public void close(){requests.close();}
}
