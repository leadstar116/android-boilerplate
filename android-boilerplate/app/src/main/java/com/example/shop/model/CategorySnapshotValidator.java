package com.example.shop.model;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.HashSet;
import java.util.Set;

/** Whole-response validation before CategoryStore may start a write transaction. */
public final class CategorySnapshotValidator {
    public static final int MAX_CATEGORIES=10_000;
    public static final class Snapshot {
        public final String hash;
        public final boolean unchanged;
        public final List<Category> records;
        private Snapshot(String hash,boolean unchanged,List<Category> records){
            this.hash=hash;this.unchanged=unchanged;this.records=Collections.unmodifiableList(records);
        }
    }
    private CategorySnapshotValidator(){}
    public static Snapshot validate(JSONObject response,String conditionalHash) throws JSONException{
        if(response==null)throw new JSONException("Missing category response");
        Object rawHash=response.get("hash"),rawUnchanged=response.get("unchanged");
        if(!(rawHash instanceof String)||!isHash((String)rawHash)||!(rawUnchanged instanceof Boolean))throw new JSONException("Invalid category response");
        String hash=(String)rawHash;boolean unchanged=(Boolean)rawUnchanged;
        exactFields(response,unchanged?new String[]{"hash","unchanged"}:new String[]{"hash","unchanged","categories"});
        if(unchanged){
            if(conditionalHash==null||!conditionalHash.equals(hash))throw new JSONException("Untrusted unchanged response");
            return new Snapshot(hash,true,Collections.emptyList());
        }
        Object raw=response.get("categories");
        if(!(raw instanceof JSONArray))throw new JSONException("Invalid categories");
        JSONArray array=(JSONArray)raw;
        if(array.length()>MAX_CATEGORIES)throw new JSONException("Too many categories");
        List<Category> records=new ArrayList<>(array.length());
        Set<Long> ids=new HashSet<>();
        for(int i=0;i<array.length();i++){
            Object item=array.get(i);
            if(!(item instanceof JSONObject))throw new JSONException("Invalid category item");
            Category category=record((JSONObject)item);
            if(!ids.add(category.id))throw new JSONException("Duplicate category ID");
            records.add(category);
        }
        try{if(!CategoryHashV1.snapshotHash(records).equals(hash))throw new JSONException("Invalid snapshot hash");}
        catch(IllegalArgumentException error){throw new JSONException(error.getMessage());}
        return new Snapshot(hash,false,records);
    }
    public static Category record(JSONObject json) throws JSONException{
        exactFields(json,new String[]{"id","title","sortOrder","hash"});
        Object rawId=json.get("id"),rawTitle=json.get("title"),rawOrder=json.get("sortOrder"),rawHash=json.get("hash");
        if(!integer(rawId)||!integer(rawOrder)||!(rawTitle instanceof String)||!(rawHash instanceof String)||!isHash((String)rawHash))
            throw new JSONException("Invalid category fields");
        long id=((Number)rawId).longValue(),order=((Number)rawOrder).longValue();
        if(order<Integer.MIN_VALUE||order>Integer.MAX_VALUE)throw new JSONException("Invalid order");
        String title=(String)rawTitle,hash=(String)rawHash;
        try{
            CategoryHashV1.validate(id,title);
            if(!CategoryHashV1.recordHash(id,title,(int)order).equals(hash))throw new JSONException("Invalid record hash");
        }catch(IllegalArgumentException error){throw new JSONException(error.getMessage());}
        return new Category(id,title,(int)order,hash);
    }
    private static boolean integer(Object value){return value instanceof Integer||value instanceof Long;}
    public static boolean isHash(String hash){return hash!=null&&hash.matches("[0-9a-f]{64}");}
    private static void exactFields(JSONObject object,String[] expected) throws JSONException{
        if(object==null||object.length()!=expected.length)throw new JSONException("Unexpected fields");
        for(String name:expected)if(!object.has(name))throw new JSONException("Missing field");
        Iterator<String> keys=object.keys();
        while(keys.hasNext()){
            String key=keys.next();boolean found=false;
            for(String name:expected)if(name.equals(key)){found=true;break;}
            if(!found)throw new JSONException("Unexpected field");
        }
    }
}
