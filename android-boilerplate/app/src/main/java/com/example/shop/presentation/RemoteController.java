package com.example.shop.presentation;

import com.example.shop.data.ScreenRepository;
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
    private ScreenState.Kind refreshState=ScreenState.Kind.LOADING;
    private String lastError;
    public RemoteController(Port port,View view){this.port=port;this.view=view;}
    public void start(){
        long ticket=requests.begin("cache","initial");if(ticket<0)return;
        view.render(ScreenState.loading(null));
        requests.attach("cache",ticket,port.cached((cached,error)->{
            if(!requests.complete("cache",ticket))return;
            if(error==null&&cached!=null&&current==null){
                current=cached;
                if(refreshState==ScreenState.Kind.OFFLINE)view.render(ScreenState.offline(current,lastError));
                else if(refreshState==ScreenState.Kind.ERROR)view.render(ScreenState.error(current,lastError));
                else view.render(ScreenState.loading(current));
            }
        }));
        refresh();
    }
    public void refresh(){
        long ticket=requests.begin("refresh","refresh");if(ticket<0)return;
        refreshState=ScreenState.Kind.LOADING;
        if(current!=null)view.render(ScreenState.loading(current));
        requests.attach("refresh",ticket,port.refresh((fresh,error)->{
            if(!requests.complete("refresh",ticket))return;
            if(error!=null){
                lastError=error instanceof ScreenRepository.UnsupportedUpdate?"unsupported":
                    error instanceof ScreenRepository.ValidationFailure?"validation":null;
                refreshState=FailureKind.offline(error)?ScreenState.Kind.OFFLINE:ScreenState.Kind.ERROR;
                view.render(refreshState==ScreenState.Kind.OFFLINE?ScreenState.offline(current,lastError,FailureKind.type(error)):ScreenState.error(current,lastError,FailureKind.type(error)));return;
            }
            if(fresh==null){lastError=null;refreshState=ScreenState.Kind.ERROR;
                view.render(ScreenState.error(current,lastError));return;}
            current=fresh;lastError=null;refreshState=ScreenState.Kind.CONTENT;view.render(ScreenState.content(current));
        }));
    }
    public void close(){requests.close();}
}
