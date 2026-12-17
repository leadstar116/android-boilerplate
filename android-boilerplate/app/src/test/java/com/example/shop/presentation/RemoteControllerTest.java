package com.example.shop.presentation;

import com.example.shop.update.ScreenManifest;
import org.junit.Test;
import java.io.IOException;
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
        controller.start();refresh[0].done(null,new IOException("offline"));
        ScreenState<ScreenManifest> last=states.get(states.size()-1);
        assertEquals(ScreenState.Kind.OFFLINE,last.kind);assertSame(saved,last.data);
        controller.close();
    }
}
