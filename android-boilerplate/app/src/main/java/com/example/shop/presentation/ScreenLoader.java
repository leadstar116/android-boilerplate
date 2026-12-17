package com.example.shop.presentation;


/** Reusable single-resource presenter. Caller supplies lifecycle-scoped async work. */
public final class ScreenLoader<T> {
    public interface Source<T> { Cancellable load(String key, Callback<T> callback); }
    public interface Callback<T> { void done(T value,Exception error); }
    public interface View<T> { void render(ScreenState<T> state); }
    private final Source<T> source;
    private final View<T> view;
    private final RequestTracker requests=new RequestTracker();
    private T current;
    public ScreenLoader(Source<T> source,View<T> view){this.source=source;this.view=view;}
    public void load(String key){
        long ticket=requests.begin("screen",key);
        if(ticket<0)return;
        view.render(ScreenState.loading(current));
        requests.attach("screen",ticket,source.load(key,(value,error)->{
            if(!requests.complete("screen",ticket))return;
            if(error!=null){view.render(FailureKind.offline(error)?ScreenState.offline(current,error.getMessage()):ScreenState.error(current,error.getMessage()));return;}
            current=value;
            view.render(value==null?ScreenState.empty(null):ScreenState.content(value));
        }));
    }
    public void close(){requests.close();}
}
