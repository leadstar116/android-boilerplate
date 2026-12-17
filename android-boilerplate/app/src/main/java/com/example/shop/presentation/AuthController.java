package com.example.shop.presentation;

import org.json.JSONObject;

/** Account flow logic independent of Activity widgets. */
public final class AuthController {
    public interface Port {
        Cancellable current(ScreenLoader.Callback<JSONObject> done);
        Cancellable verify(ScreenLoader.Callback<JSONObject> done);
        Cancellable signIn(String email,String password,boolean register,ScreenLoader.Callback<JSONObject> done);
        Cancellable signOut(ScreenLoader.Callback<Boolean> done);
    }
    public interface View {void render(ScreenState<JSONObject> state);}
    private final Port port;
    private final View view;
    private final RequestTracker requests=new RequestTracker();
    private JSONObject account;
    public AuthController(Port port,View view){this.port=port;this.view=view;}
    public void start(){
        long ticket=requests.begin("account","current");if(ticket<0)return;
        view.render(ScreenState.loading(null));
        requests.attach("account",ticket,port.current((session,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null||session==null){view.render(ScreenState.empty(null));return;}
            account=session;view.render(ScreenState.loading(account));verify();
        }));
    }
    public void verify(){
        long ticket=requests.begin("account","verify");if(ticket<0)return;
        requests.attach("account",ticket,port.verify((session,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null){view.render(FailureKind.offline(error)?ScreenState.offline(account,error.getMessage()):ScreenState.error(account,error.getMessage()));return;}
            if(session==null){account=null;view.render(ScreenState.empty(null));return;}
            account=session;view.render(ScreenState.content(account));
        }));
    }
    public void signIn(String email,String password,boolean register){
        long ticket=requests.begin("account","sign-in");if(ticket<0)return;
        view.render(ScreenState.loading(null));
        requests.attach("account",ticket,port.signIn(email,password,register,(session,error)->{
            if(!requests.complete("account",ticket))return;
            if(error!=null){view.render(FailureKind.offline(error)?ScreenState.offline(null,error.getMessage()):ScreenState.error(null,error.getMessage()));return;}
            account=session;view.render(ScreenState.content(account));
        }));
    }
    public void signOut(){
        long ticket=requests.begin("account","sign-out");if(ticket<0)return;
        view.render(ScreenState.loading(account));
        requests.attach("account",ticket,port.signOut((ignored,error)->{
            if(!requests.complete("account",ticket))return;
            account=null;view.render(error==null?ScreenState.empty(null):ScreenState.offline(null,error.getMessage()));
        }));
    }
    public void close(){requests.close();}
}
