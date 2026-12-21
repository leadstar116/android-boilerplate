package com.example.shop.data;

import com.example.shop.model.Category;
import com.example.shop.model.CategorySnapshotValidator;
import com.example.shop.network.ApiClient;
import com.example.shop.network.RequestContext;
import org.json.JSONObject;
import java.util.List;

/** Category refresh orchestration independent of Android SQLite. */
public final class CategorySynchronizer {
    public interface Feed {JSONObject get(String path) throws Exception;}
    public interface Cache {
        String trustedHash(); // null means rows/metadata are not verified.
        List<Category> list();
        void merge(CategorySnapshotValidator.Snapshot snapshot);
    }
    private final Feed feed;
    private final Cache cache;
    public CategorySynchronizer(Feed feed,Cache cache){this.feed=feed;this.cache=cache;}
    public synchronized List<Category> refresh() throws Exception{
        String trusted=cache.trustedHash();
        String path="/api/v1/categories"+(trusted==null?"":"?hash="+ApiClient.encode(trusted));
        CategorySnapshotValidator.Snapshot snapshot=CategorySnapshotValidator.validate(feed.get(path),trusted);
        if(snapshot.unchanged){
            // A local write/corruption between the initial read and 304-like response requires one full repair.
            if(trusted.equals(cache.trustedHash()))return cache.list();
            snapshot=CategorySnapshotValidator.validate(feed.get("/api/v1/categories"),null);
        }
        RequestContext.checkCurrent();
        cache.merge(snapshot);
        return cache.list();
    }
}
