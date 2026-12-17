package com.example.shop.presentation;

/** Decides when a cursor-backed list has enough rows to restore a saved position. */
public final class ScrollRestoration {
    private ScrollRestoration(){}
    public static boolean needsMore(int savedIndex,int loadedCount,boolean hasMore){
        return savedIndex>=0&&hasMore&&loadedCount<=savedIndex;
    }
}
