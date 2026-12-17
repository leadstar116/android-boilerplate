package com.example.shop.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import com.example.shop.model.Category;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class CategoryStore extends SQLiteOpenHelper {
    public CategoryStore(Context context){super(context,"catalog.db",null,1);setWriteAheadLoggingEnabled(true);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE categories(id INTEGER PRIMARY KEY,title TEXT NOT NULL,sort_order INTEGER NOT NULL,hash TEXT NOT NULL)");
        db.execSQL("CREATE TABLE meta(key TEXT PRIMARY KEY,value TEXT NOT NULL)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion){throw new IllegalStateException("Migration required");}
    public synchronized String hash(){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT value FROM meta WHERE key='category_hash'",null)){
            return c.moveToFirst()?c.getString(0):"";
        }
    }
    public synchronized List<Category> list(){
        List<Category> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,title,sort_order,hash FROM categories ORDER BY sort_order,id",null)){
            while(c.moveToNext())result.add(new Category(c.getLong(0),c.getString(1),c.getInt(2),c.getString(3)));
        }
        return result;
    }
    public synchronized void merge(String snapshotHash,List<Category> records){
        if(!snapshotHash.matches("[0-9a-f]{64}"))throw new IllegalArgumentException("Invalid snapshot hash");
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            Map<Long,String> current=new HashMap<>();
            try(Cursor cursor=db.rawQuery("SELECT id,hash FROM categories",null)){
                while(cursor.moveToNext())current.put(cursor.getLong(0),cursor.getString(1));
            }
            CategoryMergePlan plan=CategoryMergePlan.compare(current,records);
            for(Category c:plan.upserts){
                ContentValues values=new ContentValues();
                values.put("id",c.id);values.put("title",c.title);values.put("sort_order",c.sortOrder);values.put("hash",c.hash);
                if(db.insertWithOnConflict("categories",null,values,SQLiteDatabase.CONFLICT_REPLACE)==-1)throw new IllegalStateException("Category write failed");
            }
            for(long id:plan.deletes)db.delete("categories","id=?",new String[]{Long.toString(id)});
            ContentValues meta=new ContentValues();meta.put("key","category_hash");meta.put("value",snapshotHash);
            if(db.insertWithOnConflict("meta",null,meta,SQLiteDatabase.CONFLICT_REPLACE)==-1)throw new IllegalStateException("Hash write failed");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
}
