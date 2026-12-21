package com.example.shop.presentation;

import org.junit.Test;
import com.example.shop.network.NetworkFailure;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class ScreenLoaderTest {
    @Test public void loadingContentOfflineAndStaleResponse(){
        List<ScreenState<String>> states=new ArrayList<>();
        @SuppressWarnings("unchecked") ScreenLoader.Callback<String>[] callbacks=new ScreenLoader.Callback[2];
        final int[] calls={0};final boolean[] cancelled={false};
        ScreenLoader<String> loader=new ScreenLoader<>((key,done)->{
            int index=calls[0]++;callbacks[index]=done;return ()->cancelled[0]=true;
        },states::add);
        loader.load("old");loader.load("old");assertEquals(1,calls[0]);
        loader.load("new");assertTrue(cancelled[0]);
        callbacks[0].done("stale",null);assertEquals(ScreenState.Kind.LOADING,states.get(states.size()-1).kind);
        callbacks[1].done("fresh",null);assertEquals(ScreenState.Kind.CONTENT,states.get(states.size()-1).kind);
        loader.close();
    }
    @Test public void offlineRetainsPreviousContent(){
        List<ScreenState<String>> states=new ArrayList<>();
        @SuppressWarnings("unchecked") ScreenLoader.Callback<String>[] callbacks=new ScreenLoader.Callback[2];
        final int[] calls={0};
        ScreenLoader<String> loader=new ScreenLoader<>((key,done)->{callbacks[calls[0]++]=done;return ()->{};},states::add);
        loader.load("first");callbacks[0].done("saved",null);
        loader.load("first");callbacks[1].done(null,new NetworkFailure(NetworkFailure.Kind.OFFLINE,"Connection unavailable"));
        assertEquals(ScreenState.Kind.OFFLINE,states.get(states.size()-1).kind);
        assertEquals("saved",states.get(states.size()-1).data);
    }
    @Test public void nullResultAndFailureProduceEmptyAndError(){
        List<ScreenState<String>> states=new ArrayList<>();
        @SuppressWarnings("unchecked") ScreenLoader.Callback<String>[] callbacks=new ScreenLoader.Callback[2];
        final int[] calls={0};
        ScreenLoader<String> loader=new ScreenLoader<>((key,done)->{callbacks[calls[0]++]=done;return ()->{};},states::add);
        loader.load("empty");callbacks[0].done(null,null);
        assertEquals(ScreenState.Kind.EMPTY,states.get(states.size()-1).kind);
        loader.load("error");callbacks[1].done(null,new IllegalStateException("bad"));
        assertEquals(ScreenState.Kind.ERROR,states.get(states.size()-1).kind);
        loader.close();
    }
    @Test public void retainedContentBelongsOnlyToItsResourceKey(){
        List<ScreenState<String>> states=new ArrayList<>();
        @SuppressWarnings("unchecked") ScreenLoader.Callback<String>[] callbacks=new ScreenLoader.Callback[3];
        final int[] calls={0};
        ScreenLoader<String> loader=new ScreenLoader<>((key,done)->{callbacks[calls[0]++]=done;return ()->{};},states::add);
        loader.load("a");callbacks[0].done("A",null);
        loader.load("a");assertEquals("A",states.get(states.size()-1).data);
        callbacks[1].done("A2",null);
        loader.load("b");assertNull(states.get(states.size()-1).data);
        callbacks[2].done(null,new NetworkFailure(NetworkFailure.Kind.OFFLINE,"Connection unavailable"));assertNull(states.get(states.size()-1).data);
    }
}
