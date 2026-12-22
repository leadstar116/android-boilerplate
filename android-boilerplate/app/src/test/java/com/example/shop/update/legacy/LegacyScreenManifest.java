// Frozen from e713816ab8eda2d8ac06a40b97e0b163679fa0df; only package/class name changed.
package com.example.shop.update.legacy;
import org.json.*;
import java.util.*;

public final class LegacyScreenManifest {
    public static final int SCHEMA_VERSION=1;
    public final String revision;
    public final Map<String,Page> pages;
    private LegacyScreenManifest(String revision,Map<String,Page> pages){this.revision=revision;this.pages=Collections.unmodifiableMap(pages);}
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
    private static String string(JSONObject object,String key,int max) throws JSONException {
        Object value=object.get(key);
        if(!(value instanceof String)||((String)value).trim().isEmpty()||((String)value).length()>max)throw new JSONException("Invalid field: "+key);
        return (String)value;
    }
    private static String id(JSONObject o,String key) throws JSONException {
        String id=string(o,key,64);
        if(!id.matches("[a-z][a-z0-9_-]*"))throw new JSONException("Invalid screen ID");
        return id;
    }
    private static long positiveId(JSONObject o,String key) throws JSONException {
        long value=o.getLong(key);if(value<=0)throw new JSONException("Invalid ID");return value;
    }
    public static LegacyScreenManifest parse(String json) throws JSONException{
        if(json.length()>65536)throw new JSONException("Manifest exceeds limit");
        JSONObject data=new JSONObject(json);
        if(data.getInt("schemaVersion")!=SCHEMA_VERSION)throw new JSONException("Unsupported screen schema");
        String revision=string(data,"revision",64);
        JSONArray array=data.getJSONArray("pages");
        if(array.length()>30)throw new JSONException("Too many pages");
        Map<String,Page> pages=new LinkedHashMap<>();
        for(int i=0;i<array.length();i++){
            JSONObject p=array.getJSONObject(i);String id=id(p,"id"),title=string(p,"title",80);
            JSONArray components=p.getJSONArray("blocks");
            if(components.length()>40||pages.containsKey(id))throw new JSONException("Invalid page");
            List<Block> blocks=new ArrayList<>();
            for(int n=0;n<components.length();n++){
                JSONObject block=components.getJSONObject(n);String type=string(block,"type",24);
                String text="",path="";Action action=null;
                switch(type){
                    case "heading":text=string(block,"text",160);break;
                    case "text":text=string(block,"text",2000);break;
                    case "image":
                        path=string(block,"path",240);
                        if(!path.matches("/images/[A-Za-z0-9_./-]+")||path.contains(".."))throw new JSONException("Invalid image path");
                        break;
                    case "button":
                        text=string(block,"text",80);
                        JSONObject a=block.getJSONObject("action");String kind=string(a,"type",24);
                        switch(kind){
                            case "screen":action=new Action(kind,id(a,"screenId"),0,0);break;
                            case "catalog":action=new Action(kind,null,a.has("categoryId")?positiveId(a,"categoryId"):0,0);break;
                            case "product":action=new Action(kind,null,0,positiveId(a,"productId"));break;
                            case "settings":case "account":action=new Action(kind,null,0,0);break;
                            default:throw new JSONException("Unknown action");
                        }
                        break;
                    default:throw new JSONException("Unknown block");
                }
                blocks.add(new Block(type,text,path,action));
            }
            pages.put(id,new Page(id,title,blocks));
        }
        for(Page p:pages.values())for(Block b:p.blocks)
            if(b.action!=null&&"screen".equals(b.action.type)&&!pages.containsKey(b.action.screenId))throw new JSONException("Unresolved page link");
        return new LegacyScreenManifest(revision,pages);
    }
}
