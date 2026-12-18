package com.example.shop.model;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/** Exact UTF-8 JSON.stringify v1 bytes for the limited category tuple contract. */
public final class CategoryHashV1 {
    public static final long MAX_SAFE_ID=9_007_199_254_740_991L;
    private static final char[] HEX="0123456789abcdef".toCharArray();
    private CategoryHashV1(){}
    public static void validate(long id,String title){
        if(id<=0||id>MAX_SAFE_ID||title==null||title.isEmpty()||title.length()>200)
            throw new IllegalArgumentException("Invalid category values");
        for(int i=0;i<title.length();i++){
            char c=title.charAt(i);
            if(Character.isHighSurrogate(c)){
                if(++i>=title.length()||!Character.isLowSurrogate(title.charAt(i)))throw new IllegalArgumentException("Unpaired surrogate");
            }else if(Character.isLowSurrogate(c))throw new IllegalArgumentException("Unpaired surrogate");
        }
    }
    public static String recordJson(long id,String title,int sortOrder){
        validate(id,title);
        return "["+id+","+quote(title)+","+sortOrder+"]";
    }
    public static byte[] recordBytes(long id,String title,int sortOrder){return recordJson(id,title,sortOrder).getBytes(StandardCharsets.UTF_8);}
    public static String recordHash(long id,String title,int sortOrder){return sha256(recordBytes(id,title,sortOrder));}
    public static String snapshotJson(List<Category> ordered){
        StringBuilder out=new StringBuilder("[");
        Category previous=null;
        for(Category category:ordered){
            validate(category.id,category.title);
            if(previous!=null&&(category.sortOrder<previous.sortOrder||
                category.sortOrder==previous.sortOrder&&category.id<=previous.id))throw new IllegalArgumentException("Categories not ordered");
            if(previous!=null)out.append(',');
            out.append('"').append(recordHash(category.id,category.title,category.sortOrder)).append('"');
            previous=category;
        }
        return out.append(']').toString();
    }
    public static byte[] snapshotBytes(List<Category> ordered){return snapshotJson(ordered).getBytes(StandardCharsets.UTF_8);}
    public static String snapshotHash(List<Category> ordered){return sha256(snapshotBytes(ordered));}
    private static String quote(String value){
        StringBuilder out=new StringBuilder(value.length()+2).append('"');
        for(int i=0;i<value.length();i++){
            char c=value.charAt(i);
            switch(c){
                case '"':out.append("\\\"");break;
                case '\\':out.append("\\\\");break;
                case '\b':out.append("\\b");break;
                case '\t':out.append("\\t");break;
                case '\n':out.append("\\n");break;
                case '\f':out.append("\\f");break;
                case '\r':out.append("\\r");break;
                default:
                    if(c<0x20){out.append("\\u00").append(HEX[c>>4]).append(HEX[c&15]);}
                    else out.append(c);
            }
        }
        return out.append('"').toString();
    }
    public static String sha256(byte[] bytes){
        try{
            byte[] hash=MessageDigest.getInstance("SHA-256").digest(bytes);
            char[] out=new char[hash.length*2];
            for(int i=0;i<hash.length;i++){out[i*2]=HEX[(hash[i]>>4)&15];out[i*2+1]=HEX[hash[i]&15];}
            return new String(out);
        }catch(Exception error){throw new IllegalStateException("SHA-256 unavailable",error);}
    }
}
