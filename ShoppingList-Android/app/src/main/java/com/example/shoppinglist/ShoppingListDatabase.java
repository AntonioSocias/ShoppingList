package com.example.shoppinglist;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class ShoppingListDatabase extends SQLiteOpenHelper {
    private static final String PROJECTED_PURCHASED = "COALESCE((SELECT q.purchased FROM sync_queue q "
            + "WHERE q.product_id = i.id AND q.rejection_status IS NULL ORDER BY q.sequence DESC LIMIT 1), i.purchased)";
    private static final String HAS_NON_DEMO_ITEMS = "SELECT 1 FROM shopping_items WHERE id NOT IN "
            + "('sample-0','sample-1','sample-2','sample-3','sample-4','sample-5','sample-6','sample-7') LIMIT 1";

    private final Context context;

    ShoppingListDatabase(Context context, String databaseName) {
        super(context.getApplicationContext(), databaseName, null, 2);
        this.context = context.getApplicationContext();
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE shopping_items ("
                + "id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, "
                + "purchased INTEGER NOT NULL CHECK (purchased IN (0, 1)), position INTEGER NOT NULL)");
        createSyncTables(db);
        String[] samples = context.getResources().getStringArray(R.array.sample_shopping_items);
        for (int position = 0; position < samples.length; position++) {
            insertItem(db, new ShoppingItem("sample-" + position, samples[position], false), position);
        }
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion != 1 || newVersion != 2) {
            throw new SQLiteException("Missing shopping list migration from " + oldVersion + " to " + newVersion);
        }
        createSyncTables(db);
    }

    private void createSyncTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE sync_metadata (id INTEGER PRIMARY KEY CHECK (id = 1), "
                + "last_applied_version INTEGER CHECK (last_applied_version > 0), server_origin TEXT, "
                + "CHECK ((last_applied_version IS NULL) = (server_origin IS NULL)))");
        db.execSQL("INSERT INTO sync_metadata (id) VALUES (1)");
        db.execSQL("CREATE TABLE sync_queue (sequence INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "operation_id TEXT NOT NULL UNIQUE, product_id TEXT NOT NULL, "
                + "purchased INTEGER NOT NULL CHECK (purchased IN (0, 1)), "
                + "rejection_status INTEGER CHECK (rejection_status IN (404, 409, 422)))");
        db.execSQL("CREATE INDEX sync_queue_product_order ON sync_queue (product_id, sequence)");
    }

    List<ShoppingItem> readItems() {
        List<ShoppingItem> items = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT i.id, i.name, " + PROJECTED_PURCHASED + " FROM shopping_items i ORDER BY i.position", null)) {
            while (cursor.moveToNext()) {
                items.add(new ShoppingItem(cursor.getString(0), cursor.getString(1), cursor.getInt(2) == 1));
            }
        }
        return items;
    }

    void togglePurchased(String id) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (readVersion(db) == 0) {
                db.execSQL("UPDATE shopping_items SET purchased = 1 - purchased WHERE id = ?", new Object[]{id});
            } else {
                try (Cursor cursor = db.rawQuery("SELECT " + PROJECTED_PURCHASED
                        + " FROM shopping_items i WHERE i.id = ?", new String[]{id})) {
                    if (cursor.moveToFirst()) {
                        ContentValues values = new ContentValues();
                        values.put("operation_id", UUID.randomUUID().toString());
                        values.put("product_id", id);
                        values.put("purchased", 1 - cursor.getInt(0));
                        db.insertOrThrow("sync_queue", null, values);
                    }
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    SyncOperation readFirstOperation() {
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT operation_id, product_id, purchased, rejection_status FROM sync_queue ORDER BY sequence LIMIT 1", null)) {
            if (!cursor.moveToFirst()) {
                return null;
            }
            return new SyncOperation(UUID.fromString(cursor.getString(0)), cursor.getString(1),
                    cursor.getInt(2) == 1, cursor.isNull(3) ? null : cursor.getInt(3));
        }
    }

    boolean hasMissingPendingProduct() {
        return hasRow(getReadableDatabase(), "SELECT 1 FROM sync_queue q WHERE NOT EXISTS "
                + "(SELECT 1 FROM shopping_items i WHERE i.id = q.product_id) LIMIT 1");
    }

    void rejectOperation(UUID id, int status) {
        getWritableDatabase().execSQL("UPDATE sync_queue SET rejection_status = ? "
                + "WHERE operation_id = ? AND rejection_status IS NULL", new Object[]{status, id.toString()});
    }

    void discardRejectedOperation(UUID id) {
        getWritableDatabase().delete("sync_queue", "operation_id = ? AND rejection_status IS NOT NULL",
                new String[]{id.toString()});
    }

    boolean canSyncWith(String origin) {
        return canSyncWith(getReadableDatabase(), origin);
    }

    private boolean canSyncWith(SQLiteDatabase db, String origin) {
        try (Cursor cursor = db.rawQuery("SELECT server_origin FROM sync_metadata WHERE id = 1", null)) {
            if (cursor.moveToFirst() && !cursor.isNull(0)) {
                return origin.equals(cursor.getString(0));
            }
        }
        return !hasRow(db, HAS_NON_DEMO_ITEMS);
    }

    boolean applySnapshot(String origin, ShoppingListSnapshot snapshot) {
        return reconcile(origin, snapshot, null);
    }

    boolean applySyncResponse(String origin, SyncResponse response) {
        return reconcile(origin, response.snapshot, response);
    }

    private boolean reconcile(String origin, ShoppingListSnapshot snapshot, SyncResponse response) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (!canSyncWith(db, origin)) {
                return false;
            }
            long version = readVersion(db);
            if (snapshot.getVersion() > version) {
                writeItems(db, snapshot.getProducts());
                version = snapshot.getVersion();
                db.execSQL("UPDATE sync_metadata SET last_applied_version = ?, server_origin = ? WHERE id = 1",
                        new Object[]{version, origin});
            }
            if (response != null && version >= response.appliedVersion) {
                db.delete("sync_queue", "operation_id = ? AND rejection_status IS NULL",
                        new String[]{response.operationId.toString()});
            }
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    long readVersion() {
        return readVersion(getReadableDatabase());
    }

    private long readVersion(SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("SELECT last_applied_version FROM sync_metadata WHERE id = 1", null)) {
            return cursor.moveToFirst() && !cursor.isNull(0) ? cursor.getLong(0) : 0;
        }
    }

    private boolean hasRow(SQLiteDatabase db, String query) {
        try (Cursor cursor = db.rawQuery(query, null)) {
            return cursor.moveToFirst();
        }
    }

    /** Replaces an unlinked local list. A linked list requires a versioned snapshot. */
    void replaceItems(List<ShoppingItem> snapshot) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            if (readVersion(db) != 0) {
                throw new SQLiteException("A linked list requires a versioned snapshot");
            }
            writeItems(db, snapshot);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private void writeItems(SQLiteDatabase db, List<ShoppingItem> snapshot) {
        db.delete("shopping_items", null, null);
        int position = 0;
        for (ShoppingItem item : snapshot) {
            insertItem(db, item, position++);
        }
    }

    private void insertItem(SQLiteDatabase db, ShoppingItem item, int position) {
        ContentValues values = new ContentValues();
        values.put("id", item.id);
        values.put("name", item.name);
        values.put("purchased", item.purchased ? 1 : 0);
        values.put("position", position);
        db.insertOrThrow("shopping_items", null, values);
    }
}
