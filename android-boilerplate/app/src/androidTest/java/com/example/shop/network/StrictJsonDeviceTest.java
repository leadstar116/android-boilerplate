package com.example.shop.network;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

/** Device parser-path gate: same strict wire rules on Android's org.json implementation. */
@RunWith(AndroidJUnit4.class)
public final class StrictJsonDeviceTest {
    @Test public void rejectsLenientFormsOnAndroid() throws Exception{
        for(String wire:new String[]{"{'x':1}","{x:1}","{\"x\":1,}","{\"x\":01}",
            "{\"x\":1,\"x\":2}","{\"x\":1}\u0000YES","{\"x\":\"\\uD800\"}"}){
            try{StrictJson.object(wire);fail("Accepted invalid wire JSON");}
            catch(NetworkFailure error){assertEquals(NetworkFailure.Kind.PROTOCOL,error.kind);}
        }
        assertEquals("🚀",StrictJson.object("{\"x\":\"\\uD83D\\uDE80\"}").getString("x"));
    }
    @Test public void ambiguousEmptyLogoutPostIsReceivedOnlyOnceOnAndroid() throws Exception{
        ServerSocket server=new ServerSocket(0,2,java.net.InetAddress.getByName("127.0.0.1"));
        server.setSoTimeout(1_500);AtomicInteger received=new AtomicInteger();
        Thread peer=new Thread(()->{
            try{
                while(received.get()<2){
                    try(Socket socket=server.accept()){
                        socket.setSoTimeout(2_000);
                        InputStream input=socket.getInputStream();int ending=0,value;
                        while((value=input.read())!=-1){
                            ending=(ending<<8)|value;if(ending==0x0d0a0d0a)break;
                        }
                        received.incrementAndGet();
                    }
                }
            }catch(SocketTimeoutException expected){}catch(Exception ignored){}
        });peer.setDaemon(true);peer.start();
        try(ApiClient client=new ApiClient("http://127.0.0.1:"+server.getLocalPort())){
            try{client.request("POST","/api/v1/auth/logout",null,"token",null);fail();}
            catch(NetworkFailure expected){}
            peer.join(2_000);assertFalse(peer.isAlive());assertEquals(1,received.get());
        }finally{server.close();}
    }
    @Test public void conditional304RepresentationLengthWorksOnAndroid() throws Exception{
        ServerSocket server=new ServerSocket(0,1,java.net.InetAddress.getByName("127.0.0.1"));
        Thread peer=new Thread(()->{
            try(Socket socket=server.accept()){
                socket.setSoTimeout(2_000);
                InputStream input=socket.getInputStream();int ending=0,value;
                while((value=input.read())!=-1){
                    ending=(ending<<8)|value;if(ending==0x0d0a0d0a)break;
                }
                socket.getOutputStream().write("HTTP/1.1 304 Not Modified\r\nContent-Length: 123\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                socket.getOutputStream().flush();
            }catch(Exception ignored){}
        });peer.setDaemon(true);peer.start();
        try(ApiClient client=new ApiClient("http://127.0.0.1:"+server.getLocalPort())){
            ApiClient.Response result=client.request("GET","/api/v1/screens",null,null,"tag");
            assertEquals(304,result.status);assertNull(result.body);
        }finally{server.close();}
    }
}
