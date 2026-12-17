package com.example.shop.presentation;

import org.junit.Test;
import static org.junit.Assert.*;

public class RequestTrackerTest {
    @Test public void deduplicatesCancelsAndIgnoresStaleResponses(){
        RequestTracker tracker=new RequestTracker();
        long first=tracker.begin("catalog","q=a");
        final boolean[] cancelled={false};
        tracker.attach("catalog",first,()->cancelled[0]=true);
        assertEquals(-1,tracker.begin("catalog","q=a"));
        long second=tracker.begin("catalog","q=b");
        assertTrue(cancelled[0]);
        assertFalse(tracker.complete("catalog",first));
        assertTrue(tracker.complete("catalog",second));
        assertFalse(tracker.complete("catalog",second));
    }
    @Test public void closeCancelsAndDiscardsLateWork(){
        RequestTracker tracker=new RequestTracker();
        long ticket=tracker.begin("screen","detail");
        final boolean[] cancelled={false};tracker.attach("screen",ticket,()->cancelled[0]=true);
        tracker.close();assertTrue(cancelled[0]);assertFalse(tracker.complete("screen",ticket));
        assertEquals(-1,tracker.begin("screen","other"));
        final boolean[] late={false};tracker.attach("screen",ticket,()->late[0]=true);assertTrue(late[0]);
    }
    @Test public void cancellationCallbackCannotCompleteReplacedTicket(){
        RequestTracker tracker=new RequestTracker();
        long old=tracker.begin("screen","old");
        final boolean[] accepted={true};
        tracker.attach("screen",old,()->accepted[0]=tracker.complete("screen",old));
        long next=tracker.begin("screen","next");
        assertFalse(accepted[0]);assertTrue(tracker.complete("screen",next));
    }
    @Test public void closeInvalidatesBeforeInvokingCancellation(){
        RequestTracker tracker=new RequestTracker();long ticket=tracker.begin("catalog","one");
        final boolean[] accepted={true};tracker.attach("catalog",ticket,()->accepted[0]=tracker.complete("catalog",ticket));
        tracker.close();assertFalse(accepted[0]);
    }
}
