package com.example.shop.network;

import com.example.shop.presentation.Cancellable;
import com.example.shop.presentation.ScreenLoader;
import com.example.shop.presentation.ScreenState;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public final class ScreenLoaderHttpTest {
    @Test public void missingProductKeepsTyped404AndNewKeyRejectsOldResponse(){
        List<ScreenLoader.Callback<String>> callbacks=new ArrayList<>();
        List<ScreenState<String>> states=new ArrayList<>();
        ScreenLoader<String> loader=new ScreenLoader<>((key,done)->{
            callbacks.add(done);return (Cancellable)()->{};
        },states::add);
        loader.load("1");loader.load("2");
        callbacks.get(0).done("old",null);
        assertNull(states.get(states.size()-1).data);
        callbacks.get(1).done(null,new ApiClient.ApiException(404,null));
        ScreenState<String> current=states.get(states.size()-1);
        assertEquals(ScreenState.Kind.ERROR,current.kind);
        assertEquals(404,current.httpStatus);assertNull(current.data);
        loader.close();
    }
}
