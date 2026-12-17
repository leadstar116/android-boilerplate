package com.example.shop.network;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public final class ApiClient {
    private final String baseUrl;
    public ApiClient(String baseUrl){this.baseUrl=baseUrl.replaceAll("/+$","");}
    public static String encode(String value){
        try{return URLEncoder.encode(value,"UTF-8");}catch(Exception ex){throw new IllegalStateException(ex);}
    }
    public String imageUrl(String path){
        return path!=null&&path.matches("/images/[A-Za-z0-9_./-]+")&&!path.contains("..")?baseUrl+path:null;
    }
    public static final class ApiException extends IOException {
        public final int status;
        ApiException(int status,String message){super(message);this.status=status;}
    }
    public static final class Response {
        public final int status;
        public final JSONObject body;
        public final String etag;
        Response(int status,JSONObject body,String etag){this.status=status;this.body=body;this.etag=etag;}
    }
    public JSONObject get(String path) throws Exception{return request("GET",path,null,null,null).body;}
    public Response request(String method,String path,JSONObject payload,String token,String etag) throws Exception{
        if(!path.startsWith("/api/v1/")||path.contains("\r")||path.contains("\n"))throw new IllegalArgumentException("Invalid API path");
        HttpURLConnection c=(HttpURLConnection)new URL(baseUrl+path).openConnection();
        c.setConnectTimeout(8000);c.setReadTimeout(10000);c.setInstanceFollowRedirects(false);
        c.setRequestMethod(method);c.setRequestProperty("Accept","application/json");
        if(token!=null&&!token.isEmpty()) c.setRequestProperty("Authorization","Bearer "+token);
        if(etag!=null&&!etag.isEmpty()) c.setRequestProperty("If-None-Match",etag);
        try{
            if(payload!=null){
                byte[] bytes=payload.toString().getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
                c.setFixedLengthStreamingMode(bytes.length);
                try(java.io.OutputStream out=c.getOutputStream()){out.write(bytes);}
            }
            int status=c.getResponseCode();String responseEtag=c.getHeaderField("ETag");
            if(status==304||status==204)return new Response(status,new JSONObject(),responseEtag);
            String raw=read(status>=200&&status<300?c.getInputStream():c.getErrorStream());
            if(status<200||status>=300){
                String message="Request failed ("+status+")";
                try{message=new JSONObject(raw).optString("error",message);}catch(Exception ignored){}
                throw new ApiException(status,message);
            }
            return new Response(status,new JSONObject(raw),responseEtag);
        }finally{c.disconnect();}
    }
    private String read(InputStream in) throws IOException{
        if(in==null)return "";
        try(InputStream stream=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n,total=0;
            while((n=stream.read(buf))!=-1){
                if(Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException("Request cancelled");
                total+=n;if(total>2_000_000)throw new IOException("Response too large");
                out.write(buf,0,n);
            }
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
}
