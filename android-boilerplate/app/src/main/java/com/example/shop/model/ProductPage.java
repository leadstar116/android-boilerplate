package com.example.shop.model;

import java.util.Collections;
import java.util.List;

public final class ProductPage {
    public final List<Product> items;
    public final String nextCursor;
    public ProductPage(List<Product> items,String nextCursor){
        this.items=Collections.unmodifiableList(items);this.nextCursor=nextCursor;
    }
}
