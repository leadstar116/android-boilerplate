package com.example.shop.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import com.example.shop.model.Category;
import com.example.shop.model.CategoryHashV1;
import com.example.shop.model.CategorySnapshotValidator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** v2 category cache. SQLiteOpenHelper owns migration transactions. */
public final class CategoryStore extends SQLiteOpenHelper implements CategorySynchronizer.Cache {
    private static final int VERSION=2;
    public CategoryStore(Context context){this(context,"catalog.db");}
    public CategoryStore(Context context,String filename){super(context,filename,null,VERSION);setWriteAheadLoggingEnabled(true);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE categories(id INTEGER PRIMARY KEY,title TEXT NOT NULL,sort_order INTEGER NOT NULL,hash TEXT NOT NULL)");
        db.execSQL("CREATE TABLE meta(key TEXT PRIMARY KEY,value TEXT NOT NULL)");
        db.execSQL("CREATE INDEX categories_order_idx ON categories(sort_order,id)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){
        if(oldVersion!=1||newVersion!=2)throw new IllegalStateException("Unsupported catalog migration "+oldVersion+" to "+newVersion);
        // SQLiteOpenHelper wraps onUpgrade in its own transaction. Preserve rows and unrelated metadata.
        db.execSQL("CREATE INDEX categories_order_idx ON categories(sort_order,id)");
        db.execSQL("DELETE FROM meta WHERE key IN ('category_hash','category_hash_version')");
    }
    @Override public void onDowngrade(SQLiteDatabase db,int oldVersion,int newVersion){
        throw new IllegalStateException("Unsupported catalog downgrade "+oldVersion+" to "+newVersion);
    }
    @Override public synchronized String trustedHash(){
        SQLiteDatabase db=getReadableDatabase();return trustedHash(db,read(db));
    }
    private String trustedHash(SQLiteDatabase db,List<Category> rows){
        if(!"1".equals(meta(db,"category_hash_version")))return null;
        String marker=meta(db,"category_hash");
        if(!CategorySnapshotValidator.isHash(marker))return null;
        try{
            for(Category row:rows){
                if(!CategoryHashV1.recordHash(row.id,row.title,row.sortOrder).equals(row.hash))return null;
            }
            String actual=CategoryHashV1.snapshotHash(rows);
            return actual.equals(marker)?actual:null;
        }catch(IllegalArgumentException error){return null;}
    }
    private static String meta(SQLiteDatabase db,String key){
        try(Cursor c=db.rawQuery("SELECT value FROM meta WHERE key=?",new String[]{key})){
            return c.moveToFirst()?c.getString(0):null;
        }
    }
    @Override public synchronized List<Category> list(){return read(getReadableDatabase());}
    private static List<Category> read(SQLiteDatabase db){
        List<Category> result=new ArrayList<>();
        try(Cursor c=db.rawQuery("SELECT id,title,sort_order,hash FROM categories ORDER BY sort_order,id",null)){
            while(c.moveToNext())result.add(new Category(c.getLong(0),c.getString(1),c.getInt(2),c.getString(3)));
        }
        return result;
    }
    @Override public synchronized void merge(CategorySnapshotValidator.Snapshot snapshot){
        if(snapshot==null||snapshot.unchanged)throw new IllegalArgumentException("Complete snapshot required");
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            List<Category> local=read(db);
            Map<Long,Category> current=new HashMap<>();
            for(Category category:local)current.put(category.id,category);
            CategoryMergePlan plan=CategoryMergePlan.compare(current,snapshot.records);
            if(plan.upserts.isEmpty()&&plan.deletes.isEmpty()&&snapshot.hash.equals(trustedHash(db,local))){
                db.setTransactionSuccessful();return; // Verified no-op: no row or metadata writes.
            }
            for(Category category:plan.upserts){
                ContentValues values=new ContentValues();
                values.put("title",category.title);values.put("sort_order",category.sortOrder);values.put("hash",category.hash);
                if(current.containsKey(category.id)){
                    if(db.update("categories",values,"id=?",new String[]{Long.toString(category.id)})!=1)throw new IllegalStateException("Category update failed");
                }else{
                    values.put("id",category.id);
                    db.insertOrThrow("categories",null,values);
                }
            }
            for(long id:plan.deletes)db.delete("categories","id=?",new String[]{Long.toString(id)});
            setMeta(db,"category_hash",snapshot.hash);
            setMeta(db,"category_hash_version","1");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    private static void setMeta(SQLiteDatabase db,String key,String value){
        ContentValues values=new ContentValues();values.put("value",value);
        if(db.update("meta",values,"key=?",new String[]{key})==0){
            values.put("key",key);db.insertOrThrow("meta",null,values);
        }
    }
}
