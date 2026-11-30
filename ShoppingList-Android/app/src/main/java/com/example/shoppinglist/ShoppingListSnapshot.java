package com.example.shoppinglist;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A complete server snapshot whose products retain the order of the response. */
public final class ShoppingListSnapshot {
    private final long version;
    private final List<ShoppingItem> products;

    ShoppingListSnapshot(long version, List<ShoppingItem> products) {
        this.version = version;
        this.products = Collections.unmodifiableList(new ArrayList<>(products));
    }

    public long getVersion() {
        return version;
    }

    public List<ShoppingItem> getProducts() {
        return products;
    }
}
