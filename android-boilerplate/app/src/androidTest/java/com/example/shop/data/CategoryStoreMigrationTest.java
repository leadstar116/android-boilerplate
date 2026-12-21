package com.example.shop.data;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.shop.model.Category;
import com.example.shop.model.CategoryHashV1;
import com.example.shop.model.CategorySnapshotValidator;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import static org.junit.Assert.*;

/** Runs against an isolated file on API 24 and a current Android device. */
@RunWith(AndroidJUnit4.class)
public final class CategoryStoreMigrationTest {
    private Context context;
    private String filename;
    private CategoryStore store;

    @Before public void setUp() {
        context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        filename="category-test-"+UUID.randomUUID()+".db";
    }
    @After public void tearDown() {
        if(store!=null)store.close();
        context.deleteDatabase(filename);
    }
    private CategoryStore open(){store=new CategoryStore(context,filename);return store;}
    private static Category row(long id,String title,int order){
        return new Category(id,title,order,CategoryHashV1.recordHash(id,title,order));
    }
    private static CategorySnapshotValidator.Snapshot snapshot(Category... rows) throws Exception {
        List<Category> ordered=Arrays.asList(rows);
        return CategorySnapshotValidator.validate(full(ordered),null);
    }
    private static JSONObject full(List<Category> ordered) throws Exception {
        JSONArray array=new JSONArray();
        for(Category row:ordered)array.put(new JSONObject().put("id",row.id).put("title",row.title)
            .put("sortOrder",row.sortOrder).put("hash",row.hash));
        return new JSONObject().put("hash",CategoryHashV1.snapshotHash(ordered))
            .put("unchanged",false).put("categories",array);
    }
    private static String scalar(SQLiteDatabase db,String sql){
        try(Cursor cursor=db.rawQuery(sql,null)){return cursor.moveToFirst()?cursor.getString(0):null;}
    }
    private static String rawState(SQLiteDatabase db){
        return scalar(db,"SELECT group_concat(quote(id)||'/'||quote(title)||'/'||quote(sort_order)||'/'||quote(hash),'|') FROM (SELECT * FROM categories ORDER BY id)")
            +";"+scalar(db,"SELECT group_concat(quote(key)||'/'||quote(value),'|') FROM (SELECT * FROM meta ORDER BY key)");
    }
    private void legacy(Category category){
        SQLiteDatabase db=context.openOrCreateDatabase(filename,Context.MODE_PRIVATE,null);
        try{
            db.execSQL("CREATE TABLE categories(id INTEGER PRIMARY KEY,title TEXT NOT NULL,sort_order INTEGER NOT NULL,hash TEXT NOT NULL)");
            db.execSQL("CREATE TABLE meta(key TEXT PRIMARY KEY,value TEXT NOT NULL)");
            db.execSQL("INSERT INTO categories VALUES(?,?,?,?)",new Object[]{category.id,category.title,category.sortOrder,category.hash});
            db.execSQL("INSERT INTO meta VALUES('category_hash',?)",new Object[]{CategoryHashV1.snapshotHash(Collections.singletonList(category))});
            db.execSQL("INSERT INTO meta VALUES('keep','user-value')");
            db.setVersion(1);
        }finally{db.close();}
    }
    @Test public void freshAndLegacyUpgradeHaveSameSchemaAndPreserveRows() throws Exception {
        Category saved=row(7,"Café / 家",-2);
        open().getWritableDatabase();
        String fresh=scalar(store.getReadableDatabase(),"SELECT group_concat(name||':'||sql,'|') FROM (SELECT name,sql FROM sqlite_master WHERE name IN ('categories','meta','categories_order_idx') ORDER BY name)");
        store.close();store=null;context.deleteDatabase(filename);
        legacy(saved);
        open().getWritableDatabase();
        assertEquals(2,store.getReadableDatabase().getVersion());
        assertEquals(fresh,scalar(store.getReadableDatabase(),"SELECT group_concat(name||':'||sql,'|') FROM (SELECT name,sql FROM sqlite_master WHERE name IN ('categories','meta','categories_order_idx') ORDER BY name)"));
        assertEquals("Café / 家",store.list().get(0).title);
        assertEquals("user-value",scalar(store.getReadableDatabase(),"SELECT value FROM meta WHERE key='keep'"));
        assertNull(scalar(store.getReadableDatabase(),"SELECT value FROM meta WHERE key='category_hash'"));
        assertNull(store.trustedHash());
        store.close();store=null;
        assertEquals("Café / 家",open().list().get(0).title);
    }
    @Test public void unknownFutureVersionFailsWithoutChangingFile() {
        Category saved=row(4,"Saved",0);legacy(saved);
        SQLiteDatabase db=context.openOrCreateDatabase(filename,Context.MODE_PRIVATE,null);
        db.setVersion(3);db.close();
        try{open().getWritableDatabase();fail("Unknown schema must fail");}
        catch(RuntimeException expected){}
        if(store!=null){store.close();store=null;}
        db=context.openOrCreateDatabase(filename,Context.MODE_PRIVATE,null);
        try{
            assertEquals(3,db.getVersion());
            assertEquals("Saved",scalar(db,"SELECT title FROM categories WHERE id=4"));
        }finally{db.close();}
    }
    @Test public void verifiedMergeIsAtomicAndNoOpDoesNotWrite() throws Exception {
        open().merge(snapshot(row(1,"Old",0),row(2,"Keep",1)));
        SQLiteDatabase db=store.getWritableDatabase();
        db.execSQL("CREATE TABLE write_audit(n INTEGER NOT NULL)");
        db.execSQL("INSERT INTO write_audit VALUES(0)");
        for(String table:new String[]{"categories","meta"})for(String action:new String[]{"INSERT","UPDATE","DELETE"})
            db.execSQL("CREATE TRIGGER audit_"+table+"_"+action+" AFTER "+action+" ON "+table+
                " BEGIN UPDATE write_audit SET n=n+1; END");
        String original=store.trustedHash();
        store.merge(snapshot(row(1,"Old",0),row(2,"Keep",1)));
        assertEquals("0",scalar(db,"SELECT n FROM write_audit"));
        db.execSQL("CREATE TRIGGER fail_second BEFORE UPDATE ON categories WHEN NEW.id=2 BEGIN SELECT RAISE(ABORT,'fixture failure'); END");
        try{store.merge(snapshot(row(1,"Changed",0),row(2,"Blocked",1)));fail("Merge must roll back");}
        catch(RuntimeException expected){}
        assertEquals("Old",store.list().get(0).title);
        assertEquals("Keep",store.list().get(1).title);
        assertEquals(original,store.trustedHash());
        assertEquals("0",scalar(db,"SELECT n FROM write_audit"));
        db.execSQL("DROP TRIGGER fail_second");
        store.merge(snapshot(row(1,"Changed",0),row(2,"Keep",1)));
        assertEquals("Changed",store.list().get(0).title);
        assertEquals("3",scalar(db,"SELECT n FROM write_audit")); // one row and two marker writes
    }
    @Test public void corruptedLocalContentForcesFullRefreshAndOfflineRetainsRows() throws Exception {
        open().merge(snapshot(row(1,"Trusted",0)));
        SQLiteDatabase db=store.getWritableDatabase();
        db.execSQL("UPDATE categories SET title='Corrupted' WHERE id=1");
        assertNull(store.trustedHash());
        CategorySynchronizer offline=new CategorySynchronizer(path->{
            assertEquals("/api/v1/categories",path);throw new IOException("fixture offline");
        },store);
        try{offline.refresh();fail("Expected network failure");}catch(IOException expected){}
        assertTrue("Corrupt rows must not be displayed",store.list().isEmpty());
        assertEquals("Corrupted",scalar(db,"SELECT title FROM categories WHERE id=1"));
        assertNull(store.trustedHash());
        Category repaired=row(1,"Repaired",0);
        new CategorySynchronizer(path->{assertEquals("/api/v1/categories",path);
            return new JSONObject().put("hash",CategoryHashV1.snapshotHash(Collections.singletonList(repaired)))
                .put("unchanged",false).put("categories",new JSONArray().put(new JSONObject()
                    .put("id",repaired.id).put("title",repaired.title).put("sortOrder",repaired.sortOrder).put("hash",repaired.hash)));
        },store).refresh();
        assertEquals("Repaired",store.list().get(0).title);
        assertEquals(CategoryHashV1.snapshotHash(Collections.singletonList(repaired)),store.trustedHash());
    }
    @Test public void tamperedResponseCannotDeletePreviouslyVerifiedRows() throws Exception {
        Category saved=row(3,"Keep",0);
        open().merge(snapshot(saved));
        String before=store.trustedHash();
        CategorySynchronizer tampered=new CategorySynchronizer(path->new JSONObject()
            .put("hash",CategoryHashV1.snapshotHash(Collections.emptyList()))
            .put("unchanged",false)
            .put("categories",new JSONArray().put(new JSONObject()
                .put("id",saved.id).put("title","Changed").put("sortOrder",saved.sortOrder).put("hash",saved.hash))),store);
        try{tampered.refresh();fail("Tampered row must fail validation");}
        catch(org.json.JSONException expected){}
        assertEquals(before,store.trustedHash());
        assertEquals("Keep",store.list().get(0).title);
    }
    @Test public void rawStorageTypesAndBoundsForceFullRepairWithoutLosingFailedResponseData() throws Exception {
        Category saved=row(1,"Valid",0);
        open().merge(snapshot(saved));
        SQLiteDatabase db=store.getWritableDatabase();
        Object[][] cases={
            {"positive overflow","UPDATE categories SET sort_order=? WHERE id=1",4294967296L,"SELECT typeof(sort_order) FROM categories WHERE id=1","integer"},
            {"negative overflow","UPDATE categories SET sort_order=? WHERE id=1",-4294967296L,"SELECT typeof(sort_order) FROM categories WHERE id=1","integer"},
            {"fractional real","UPDATE categories SET sort_order=? WHERE id=1",0.5d,"SELECT typeof(sort_order) FROM categories WHERE id=1","real"},
            {"nonnumeric text","UPDATE categories SET sort_order=? WHERE id=1","invalid","SELECT typeof(sort_order) FROM categories WHERE id=1","text"},
            {"blob title","UPDATE categories SET title=? WHERE id=1",new byte[]{0,1},"SELECT typeof(title) FROM categories WHERE id=1","blob"},
            {"blob hash","UPDATE categories SET hash=? WHERE id=1",new byte[]{0,1},"SELECT typeof(hash) FROM categories WHERE id=1","blob"},
            {"empty title","UPDATE categories SET title=? WHERE id=1","","SELECT typeof(title) FROM categories WHERE id=1","text"},
            {"malformed hash","UPDATE categories SET hash=? WHERE id=1","bad","SELECT typeof(hash) FROM categories WHERE id=1","text"},
            {"malformed marker","UPDATE meta SET value=? WHERE key='category_hash'","bad","SELECT typeof(value) FROM meta WHERE key='category_hash'","text"},
            {"blob marker","UPDATE meta SET value=? WHERE key='category_hash'",new byte[]{0,1},"SELECT typeof(value) FROM meta WHERE key='category_hash'","blob"},
            {"blob version","UPDATE meta SET value=? WHERE key='category_hash_version'",new byte[]{0,1},"SELECT typeof(value) FROM meta WHERE key='category_hash_version'","blob"},
            {"unsafe id","UPDATE categories SET id=? WHERE id=1",CategoryHashV1.MAX_SAFE_ID+1,"SELECT typeof(id) FROM categories","integer"}
        };
        for(Object[] fixture:cases){
            db.execSQL((String)fixture[1],new Object[]{fixture[2]});
            assertEquals((String)fixture[0],fixture[4],scalar(db,(String)fixture[3]));
            String before=rawState(db);
            assertNull((String)fixture[0],store.trustedHash());
            CategorySynchronizer rejected=new CategorySynchronizer(path->{
                assertEquals((String)fixture[0],"/api/v1/categories",path);return new JSONObject();
            },store);
            try{rejected.refresh();fail((String)fixture[0]);}catch(org.json.JSONException expected){}
            assertEquals((String)fixture[0],before,rawState(db));
            new CategorySynchronizer(path->{
                assertEquals((String)fixture[0],"/api/v1/categories",path);
                return full(Collections.singletonList(saved));
            },store).refresh();
            assertEquals((String)fixture[0],CategoryHashV1.snapshotHash(Collections.singletonList(saved)),store.trustedHash());
            assertEquals((String)fixture[0],"integer",scalar(db,"SELECT typeof(sort_order) FROM categories WHERE id=1"));
            assertEquals((String)fixture[0],"Valid",store.list().get(0).title);
        }
    }
    @Test public void validBoundariesAndVerifiedEmptyOrChangedSnapshotMerge() throws Exception {
        Category low=row(1,"Minimum",Integer.MIN_VALUE);
        Category high=row(CategoryHashV1.MAX_SAFE_ID,"Maximum",Integer.MAX_VALUE);
        open().merge(snapshot(low,high));
        assertEquals(CategoryHashV1.snapshotHash(Arrays.asList(low,high)),store.trustedHash());
        Category changed=row(1,"Changed",0),inserted=row(3,"Inserted",1);
        store.merge(snapshot(changed,inserted));
        assertEquals(2,store.list().size());
        assertEquals("Changed",store.list().get(0).title);
        assertEquals("Inserted",store.list().get(1).title);
        assertNull(scalar(store.getReadableDatabase(),"SELECT id FROM categories WHERE id="+CategoryHashV1.MAX_SAFE_ID));
        store.merge(snapshot());
        assertTrue(store.list().isEmpty());
        assertEquals(CategoryHashV1.snapshotHash(Collections.emptyList()),store.trustedHash());
    }
    @Test public void unreadableSchemaFailsWithoutTreatingCacheAsEmpty() throws Exception {
        open().merge(snapshot(row(1,"Saved",0)));
        SQLiteDatabase db=store.getWritableDatabase();
        String marker=scalar(db,"SELECT value FROM meta WHERE key='category_hash'");
        db.execSQL("DROP TABLE categories"); // Isolated fixture only: model an I/O or schema read failure.
        try{store.trustedHash();fail("Read failure must not become an empty trusted snapshot");}
        catch(android.database.sqlite.SQLiteException expected){}
        assertEquals(2,db.getVersion());
        assertEquals(marker,scalar(db,"SELECT value FROM meta WHERE key='category_hash'"));
    }
}
