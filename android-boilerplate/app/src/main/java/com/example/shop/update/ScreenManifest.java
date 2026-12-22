package com.example.shop.update;

import com.example.shop.network.StrictJson;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Bounded native renderer and action allowlist, shared by legacy and negotiated pages. */
public final class ScreenManifest {
    public static final int SCHEMA_VERSION=1;
    public static final String MODERN_VARIANT="v2/core-v1";
    private static final long MAX_ID=9007199254740991L;
    public final String revision;
    public final Map<String,Page> pages;
    private ScreenManifest(String revision,Map<String,Page> pages){this.revision=revision;this.pages=Collections.unmodifiableMap(pages);}
    public static final class Page {
        public final String id,title;public final List<Block> blocks;
        Page(String id,String title,List<Block> blocks){this.id=id;this.title=title;this.blocks=Collections.unmodifiableList(blocks);}
    }
    public static final class Block {
        public final String type,text,path;public final Action action;
        Block(String type,String text,String path,Action action){this.type=type;this.text=text;this.path=path;this.action=action;}
    }
    public static final class Action {
        public final String type,screenId;public final long categoryId,productId;
        Action(String type,String screenId,long categoryId,long productId){this.type=type;this.screenId=screenId;this.categoryId=categoryId;this.productId=productId;}
    }
    private static JSONException invalid(){return new JSONException("Invalid screen manifest");}
    private static void fields(JSONObject value,String... names) throws JSONException {
        Set<String> expected=new HashSet<>(Arrays.asList(names));
        if(value.length()!=expected.size())throw invalid();
        for(String name:names)if(!value.has(name))throw invalid();
    }
    private static JSONObject object(Object value) throws JSONException {if(!(value instanceof JSONObject))throw invalid();return (JSONObject)value;}
    private static JSONArray array(Object value) throws JSONException {if(!(value instanceof JSONArray))throw invalid();return (JSONArray)value;}
    private static String string(JSONObject value,String name,int max) throws JSONException {
        Object raw=value.get(name);if(!(raw instanceof String))throw invalid();
        String text=(String)raw;if(text.isEmpty()||text.length()>max||text.trim().isEmpty())throw invalid();
        for(int i=0;i<text.length();i++){
            char c=text.charAt(i);if(c<32||c==127)throw invalid();
            if(Character.isHighSurrogate(c)){if(++i>=text.length()||!Character.isLowSurrogate(text.charAt(i)))throw invalid();}
            else if(Character.isLowSurrogate(c))throw invalid();
        }
        return text;
    }
    private static String id(JSONObject value,String name) throws JSONException {
        String result=string(value,name,64);if(!result.matches("[a-z][a-z0-9_-]*"))throw invalid();return result;
    }
    private static long positiveId(JSONObject value,String name) throws JSONException {
        Object raw=value.get(name);long number;
        if(raw instanceof Integer||raw instanceof Long)number=((Number)raw).longValue();
        else if(raw instanceof BigInteger){
            BigInteger large=(BigInteger)raw;
            if(large.signum()<0||large.compareTo(BigInteger.valueOf(MAX_ID))>0)throw invalid();
            number=large.longValue(); // bounded above before conversion; available on API 24
        }
        else throw invalid();
        if(number<1||number>MAX_ID)throw invalid();return number;
    }
    public static boolean imagePath(String path){
        if(path==null||path.length()>240||!path.startsWith("/images/")||path.contains(".."))return false;
        for(String part:path.substring(8).split("/",-1))
            if(part.isEmpty()||part.equals(".")||part.equals("..")||!part.matches("[A-Za-z0-9_.-]+"))return false;
        return true;
    }
    public static ScreenManifest parse(String json) throws JSONException{return parseVersion(json,1);}
    public static ScreenManifest parseModern(String json) throws JSONException{return parseVersion(json,2);}
    private static ScreenManifest parseVersion(String json,int version) throws JSONException {
        if(json==null||json.getBytes(StandardCharsets.UTF_8).length>(version==1?65536:262144))throw invalid();
        JSONObject data;try{data=StrictJson.object(json,8,30000);}catch(Exception error){throw invalid();}
        fields(data,"schemaVersion","revision","pages");
        Object schema=data.get("schemaVersion");
        if(!(schema instanceof Integer||schema instanceof Long)||((Number)schema).longValue()!=version)throw invalid();
        String revision=string(data,"revision",64);
        JSONArray source=array(data.get("pages"));if(source.length()>(version==1?30:100))throw invalid();
        Map<String,Page> pages=new LinkedHashMap<>();int total=0;
        for(int i=0;i<source.length();i++){
            JSONObject p=object(source.get(i));fields(p,"id","title","blocks");
            String pageId=id(p,"id"),title=string(p,"title",80);
            JSONArray components=array(p.get("blocks"));total+=components.length();
            if(components.length()>40||total>2000||pages.containsKey(pageId))throw invalid();
            List<Block> blocks=new ArrayList<>();
            for(int n=0;n<components.length();n++){
                JSONObject block=object(components.get(n));String type=string(block,"type",24);
                String text="",path="";Action action=null;
                switch(type){
                    case "heading":fields(block,"type","text");text=string(block,"text",160);break;
                    case "text":fields(block,"type","text");text=string(block,"text",2000);break;
                    case "image":fields(block,"type","path");path=string(block,"path",240);if(!imagePath(path))throw invalid();break;
                    case "button":{
                        fields(block,"type","text","action");text=string(block,"text",80);
                        JSONObject a=object(block.get("action"));String kind=string(a,"type",24);
                        switch(kind){
                            case "screen":fields(a,"type","screenId");action=new Action(kind,id(a,"screenId"),0,0);break;
                            case "catalog":if(a.has("categoryId"))fields(a,"type","categoryId");else fields(a,"type");
                                action=new Action(kind,null,a.has("categoryId")?positiveId(a,"categoryId"):0,0);break;
                            case "product":fields(a,"type","productId");action=new Action(kind,null,0,positiveId(a,"productId"));break;
                            case "settings":case "account":fields(a,"type");action=new Action(kind,null,0,0);break;
                            default:throw invalid();
                        }break;
                    }
                    default:throw invalid();
                }
                blocks.add(new Block(type,text,path,action));
            }
            pages.put(pageId,new Page(pageId,title,blocks));
        }
        for(Page page:pages.values())for(Block block:page.blocks)
            if(block.action!=null&&"screen".equals(block.action.type)&&!pages.containsKey(block.action.screenId))throw invalid();
        return new ScreenManifest(revision,pages);
    }
}
