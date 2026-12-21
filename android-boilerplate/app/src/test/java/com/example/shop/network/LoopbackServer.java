package com.example.shop.network;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Test-only HTTP/1.1 wire harness using APIs visible to Android Gradle unit tests. */
final class LoopbackServer implements Closeable {
    interface Handler {void handle(Request request,OutputStream output) throws Exception;}
    static final class Request {
        final String method,path;final Map<String,String> headers;final byte[] body;
        Request(String method,String path,Map<String,String> headers,byte[] body){
            this.method=method;this.path=path;this.headers=headers;this.body=body;
        }
        String header(String name){return headers.get(name.toLowerCase(Locale.US));}
    }
    private final ServerSocket server;
    private final ExecutorService handlers=Executors.newCachedThreadPool(r->{Thread t=new Thread(r,"test-http-client");t.setDaemon(true);return t;});
    private final Map<String,Handler> routes=new HashMap<>();
    private volatile boolean closed;
    LoopbackServer() throws IOException{
        server=new ServerSocket(0,50,java.net.InetAddress.getByName("127.0.0.1"));
        server.setSoTimeout(200);
        Thread accept=new Thread(()->{
            while(!closed)try{
                Socket socket=server.accept();handlers.execute(()->serve(socket));
            }catch(SocketTimeoutException ignored){}catch(IOException error){if(!closed)throw new RuntimeException(error);}
        },"test-http-accept");accept.setDaemon(true);accept.start();
    }
    int port(){return server.getLocalPort();}
    synchronized void route(String path,Handler handler){routes.put(path,handler);}
    private void serve(Socket socket){
        try(Socket peer=socket){
            peer.setSoTimeout(5_000);
            InputStream input=peer.getInputStream();OutputStream output=peer.getOutputStream();
            String first=line(input);if(first==null)return;
            String[] parts=first.split(" ",3);if(parts.length<3)return;
            Map<String,String> headers=new HashMap<>();String header;
            while((header=line(input))!=null&&!header.isEmpty()){
                int colon=header.indexOf(':');if(colon>0)headers.put(header.substring(0,colon).toLowerCase(Locale.US),header.substring(colon+1).trim());
            }
            int length=Integer.parseInt(headers.getOrDefault("content-length","0"));
            if(length<0||length>2_100_000)return;
            byte[] body=new byte[length];int offset=0;
            while(offset<length){int count=input.read(body,offset,length-offset);if(count<0)return;offset+=count;}
            Handler handler;synchronized(this){handler=routes.get(parts[1].split("\\?",2)[0]);}
            if(handler!=null)handler.handle(new Request(parts[0],parts[1],headers,body),output);
            else respond(output,404,"{}",null);
        }catch(Exception ignored){}
    }
    private static String line(InputStream input) throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();int c;
        while((c=input.read())!=-1){
            if(c=='\n')break;if(c!='\r')bytes.write(c);
            if(bytes.size()>16_384)throw new IOException("Long HTTP line");
        }
        if(c==-1&&bytes.size()==0)return null;
        return new String(bytes.toByteArray(),StandardCharsets.ISO_8859_1);
    }
    static void respond(OutputStream out,int status,String body,Map<String,String> headers) throws IOException{
        respond(out,status,body.getBytes(StandardCharsets.UTF_8),headers);
    }
    static void respond(OutputStream out,int status,byte[] body,Map<String,String> headers) throws IOException{
        StringBuilder head=new StringBuilder("HTTP/1.1 ").append(status).append(" Test\r\nConnection: close\r\n");
        if(status!=204&&status!=304)head.append("Content-Type: application/json; charset=utf-8\r\n");
        head.append("Content-Length: ").append(body.length).append("\r\n");
        if(headers!=null)for(Map.Entry<String,String> field:headers.entrySet())head.append(field.getKey()).append(": ").append(field.getValue()).append("\r\n");
        out.write((head+"\r\n").getBytes(StandardCharsets.ISO_8859_1));
        if(status!=204&&status!=304)out.write(body);
        out.flush();
    }
    @Override public void close() throws IOException{closed=true;server.close();handlers.shutdownNow();}
}
