package com.example.shop.network;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import static org.junit.Assert.*;

public final class RequestContextTest {
    private static final class Clock implements RequestContext.Clock {
        long now;
        public long nanoTime(){return now;}
        public long wallTimeMillis(){return 0;}
    }
    private static final class Connection extends HttpURLConnection {
        boolean disconnected;
        Connection() throws Exception{super(new URL("http://example.invalid"));}
        public void connect(){}
        public void disconnect(){disconnected=true;}
        public boolean usingProxy(){return false;}
    }
    @Test public void cancellationBeforeRegistrationClosesLateConnection() throws Exception{
        RequestContext context=new RequestContext(RequestContext.SYSTEM,1_000);
        assertTrue(context.cancel());assertFalse(context.cancel());
        Connection connection=new Connection();
        try{context.connection(connection);fail();}
        catch(NetworkFailure error){assertEquals(NetworkFailure.Kind.CANCELLED,error.kind);}
        assertTrue(connection.disconnected);
    }
    @Test public void monotonicBudgetExpiresWithoutWallClock() throws Exception{
        Clock clock=new Clock();RequestContext context=new RequestContext(clock,100);
        clock.now=99_000_000L;assertEquals(1,context.remainingMillis());
        clock.now=100_000_000L;
        try{context.check();fail();}catch(NetworkFailure error){assertEquals(NetworkFailure.Kind.TIMEOUT,error.kind);}
    }
    @Test public void cancellationClosesRegisteredStreamAndConnection() throws Exception{
        RequestContext context=new RequestContext(RequestContext.SYSTEM,1_000);
        Connection connection=new Connection();context.connection(connection);
        final boolean[] closed={false};
        ByteArrayInputStream stream=new ByteArrayInputStream(new byte[]{1}){
            @Override public void close(){closed[0]=true;}
        };
        context.stream(stream);context.cancel();
        assertTrue(connection.disconnected);assertTrue(closed[0]);
    }
}
