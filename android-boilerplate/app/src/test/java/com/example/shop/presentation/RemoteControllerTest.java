package com.example.shop.presentation;

import com.example.shop.update.ScreenManifest;
import com.example.shop.data.ScreenRepository;
import org.junit.Test;
import com.example.shop.network.NetworkFailure;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class RemoteControllerTest {
    @Test public void cachedManifestSurvivesRefreshFailure() throws Exception {
        ScreenManifest saved=ScreenManifest.parse("{\"schemaVersion\":1,\"revision\":\"1\",\"pages\":[]}");
        List<ScreenState<ScreenManifest>> states=new ArrayList<>();
        @SuppressWarnings("unchecked") ScreenLoader.Callback<ScreenManifest>[] refresh=new ScreenLoader.Callback[1];
        RemoteController.Port port=new RemoteController.Port(){
            public Cancellable cached(ScreenLoader.Callback<ScreenManifest> done){done.done(saved,null);return ()->{};}
            public Cancellable refresh(ScreenLoader.Callback<ScreenManifest> done){refresh[0]=done;return ()->{};}
        };
        RemoteController controller=new RemoteController(port,states::add);
        controller.start();refresh[0].done(null,new NetworkFailure(NetworkFailure.Kind.OFFLINE,"Connection unavailable"));
        ScreenState<ScreenManifest> last=states.get(states.size()-1);
        assertEquals(ScreenState.Kind.OFFLINE,last.kind);assertSame(saved,last.data);
        controller.close();
    }
    @Test public void delayedCacheCannotReplaceFreshManifest() throws Exception {
        ScreenManifest stale=ScreenManifest.parse("{\"schemaVersion\":1,\"revision\":\"old\",\"pages\":[]}");
        ScreenManifest fresh=ScreenManifest.parse("{\"schemaVersion\":1,\"revision\":\"new\",\"pages\":[]}");
        @SuppressWarnings("unchecked") ScreenLoader.Callback<ScreenManifest>[] callbacks=new ScreenLoader.Callback[2];
        List<ScreenState<ScreenManifest>> states=new ArrayList<>();
        RemoteController controller=new RemoteController(new RemoteController.Port(){
            public Cancellable cached(ScreenLoader.Callback<ScreenManifest> done){callbacks[0]=done;return ()->{};}
            public Cancellable refresh(ScreenLoader.Callback<ScreenManifest> done){callbacks[1]=done;return ()->{};}
        },states::add);
        controller.start();controller.refresh();callbacks[1].done(fresh,null);callbacks[0].done(stale,null);
        assertSame(fresh,states.get(states.size()-1).data);
    }
    @Test public void delayedCacheBecomesFallbackAfterRefreshFailure() throws Exception {
        ScreenManifest saved=ScreenManifest.parse("{\"schemaVersion\":1,\"revision\":\"saved\",\"pages\":[]}");
        @SuppressWarnings("unchecked") ScreenLoader.Callback<ScreenManifest>[] callbacks=new ScreenLoader.Callback[2];
        List<ScreenState<ScreenManifest>> states=new ArrayList<>();
        RemoteController controller=new RemoteController(new RemoteController.Port(){
            public Cancellable cached(ScreenLoader.Callback<ScreenManifest> done){callbacks[0]=done;return ()->{};}
            public Cancellable refresh(ScreenLoader.Callback<ScreenManifest> done){callbacks[1]=done;return ()->{};}
        },states::add);
        controller.start();callbacks[1].done(null,new NetworkFailure(NetworkFailure.Kind.OFFLINE,"Connection unavailable"));callbacks[0].done(saved,null);
        ScreenState<ScreenManifest> last=states.get(states.size()-1);
        assertEquals(ScreenState.Kind.OFFLINE,last.kind);assertSame(saved,last.data);
    }
    @Test public void unsupportedUpdateKeepsGoodContentAndSafeReason() throws Exception {
        ScreenManifest saved=ScreenManifest.parse("{\"schemaVersion\":1,\"revision\":\"saved\",\"pages\":[]}");
        List<ScreenState<ScreenManifest>> states=new ArrayList<>();
        RemoteController controller=new RemoteController(new RemoteController.Port(){
            public Cancellable cached(ScreenLoader.Callback<ScreenManifest> done){done.done(saved,null);return ()->{};}
            public Cancellable refresh(ScreenLoader.Callback<ScreenManifest> done){done.done(null,new ScreenRepository.UnsupportedUpdate());return ()->{};}
        },states::add);
        controller.start();ScreenState<ScreenManifest> last=states.get(states.size()-1);
        assertEquals(ScreenState.Kind.ERROR,last.kind);assertSame(saved,last.data);assertEquals("unsupported",last.message);
    }
}
