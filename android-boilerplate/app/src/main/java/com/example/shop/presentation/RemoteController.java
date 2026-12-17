package com.example.shop.presentation;

import com.example.shop.update.ScreenManifest;

/** Last-valid screen presentation and refresh coordination. */
public final class RemoteController {
    public interface Port {
        Cancellable cached(ScreenLoader.Callback<ScreenManifest> done);
        Cancellable refresh(ScreenLoader.Callback<ScreenManifest> done);
    }
    public interface View {void render(ScreenState<ScreenManifest> state);}
    private final Port port;
    private final View view;
    private final RequestTracker requests=new RequestTracker();
    private ScreenManifest current;
    public RemoteController(Port port,View view){this.port=port;this.view=view;}
    public void start(){
        long ticket=requests.begin("cache","initial");if(ticket<0)return;
        view.render(ScreenState.loading(null));
        requests.attach("cache",ticket,port.cached((cached,error)->{
            if(!requests.complete("cache",ticket))return;
            if(error==null&&cached!=null){current=cached;view.render(ScreenState.loading(current));}
            refresh();
        }));
    }
    public void refresh(){
        long ticket=requests.begin("refresh","refresh");if(ticket<0)return;
        if(current!=null)view.render(ScreenState.loading(current));
        requests.attach("refresh",ticket,port.refresh((fresh,error)->{
            if(!requests.complete("refresh",ticket))return;
            if(error!=null){view.render(FailureKind.offline(error)?ScreenState.offline(current,error.getMessage()):ScreenState.error(current,error.getMessage()));return;}
            current=fresh;view.render(ScreenState.content(current));
        }));
    }
    public void close(){requests.close();}
}
