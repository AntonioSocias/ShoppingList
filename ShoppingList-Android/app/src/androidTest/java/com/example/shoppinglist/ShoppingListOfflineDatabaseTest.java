package com.example.shoppinglist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

@RunWith(AndroidJUnit4.class)
public class ShoppingListOfflineDatabaseTest {
    private static final String ORIGIN = "http://10.0.2.2:8000/";
    private final Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final String databaseName = "shopping_list_offline_" + UUID.randomUUID() + ".db";

    @After
    public void deleteDatabase() {
        context.deleteDatabase(databaseName);
    }

    @Test
    public void migratesV1InPlaceAndBindsOnlyOnValidSnapshot() {
        createVersionOne("sample-4", "sample-0");
        try (ShoppingListDatabase database = open()) {
            List<ShoppingItem> migrated = database.readItems();
            assertEquals(2, database.getReadableDatabase().getVersion());
            assertEquals(2, migrated.size());
            assertEquals("sample-0", migrated.get(0).id);
            assertEquals("sample-4", migrated.get(1).id);
            assertTrue(migrated.get(1).purchased);
            assertEquals(0L, database.readVersion());
            assertNull(database.readFirstOperation());

            ShoppingItem repeated = new ShoppingItem("2", "Pan", false);
            try {
                database.applySnapshot(ORIGIN, new ShoppingListSnapshot(8, Arrays.asList(repeated, repeated)));
                fail("Duplicate ID should roll back binding");
            } catch (SQLiteConstraintException expected) {
                assertEquals("sample-4", database.readItems().get(1).id);
                assertTrue(database.readItems().get(1).purchased);
                assertEquals(0L, database.readVersion());
            }
            assertTrue(database.applySnapshot(ORIGIN, snapshot(1, false)));
            assertEquals("2", database.readItems().get(0).id);
            assertNull(database.readFirstOperation());
        }
        try (ShoppingListDatabase database = open()) {
            assertEquals(1L, database.readVersion());
            assertEquals(1, database.readItems().size());
        }
    }

    @Test
    public void firstBindingPreservesUnknownV1Rows() {
        createVersionOne("sample-8", "sample-0");
        try (ShoppingListDatabase database = open()) {
            assertFalse(database.applySnapshot(ORIGIN, snapshot(1, false)));
            assertEquals(0L, database.readVersion());
            assertEquals("sample-8", database.readItems().get(1).id);
            assertTrue(database.readItems().get(1).purchased);
        }
    }

    @Test
    public void offlineQueueSurvivesReopenAndHistoricalAckKeepsNewerOperation() {
        UUID firstId;
        try (ShoppingListDatabase database = open()) {
            database.applySnapshot(ORIGIN, snapshot(4, false));
            database.togglePurchased("2");
            SyncOperation first = database.readFirstOperation();
            firstId = first.id;
            assertTrue(first.purchased);
            assertTrue(purchased(database));
            database.togglePurchased("2");
            assertFalse(purchased(database));
        }

        try (ShoppingListDatabase database = open()) {
            assertEquals(firstId, database.readFirstOperation().id);
            assertFalse(purchased(database));
            database.applySnapshot(ORIGIN, snapshot(8, true));
            assertEquals(firstId, database.readFirstOperation().id);
            assertFalse(purchased(database));

            database.applySyncResponse(ORIGIN, new SyncResponse(firstId, 6, snapshot(7, false)));
            SyncOperation later = database.readFirstOperation();
            assertNotEquals(firstId, later.id);
            assertFalse(later.purchased);
            assertFalse(purchased(database));
            assertEquals(8L, database.readVersion());

            database.applySyncResponse(ORIGIN, new SyncResponse(later.id, 8, snapshot(8, true)));
            assertNull(database.readFirstOperation());
            assertTrue(purchased(database));
        }
    }

    @Test
    public void rejectedHeadPausesQueueAndOnlyExplicitDiscardRemovesIt() {
        UUID rejectedId;
        try (ShoppingListDatabase database = open()) {
            database.applySnapshot(ORIGIN, snapshot(1, false));
            database.togglePurchased("2");
            rejectedId = database.readFirstOperation().id;
            database.rejectOperation(rejectedId, 409);
            assertFalse(purchased(database));
            database.togglePurchased("2");
            assertTrue(purchased(database));
        }
        try (ShoppingListDatabase database = open()) {
            SyncOperation rejected = database.readFirstOperation();
            assertEquals(rejectedId, rejected.id);
            assertEquals(Integer.valueOf(409), rejected.rejectionStatus);
            assertTrue(purchased(database));
            database.discardRejectedOperation(rejected.id);
            SyncOperation pending = database.readFirstOperation();
            assertNotEquals(rejected.id, pending.id);
            assertNull(pending.rejectionStatus);
            database.discardRejectedOperation(pending.id);
            assertEquals(pending.id, database.readFirstOperation().id);
        }
    }

    @Test
    public void missingProductAndChangedServerPreservePendingOperations() {
        try (ShoppingListDatabase database = open()) {
            database.applySnapshot(ORIGIN, snapshot(1, false));
            database.togglePurchased("2");
            UUID id = database.readFirstOperation().id;
            assertFalse(database.applySnapshot("https://different.example/", snapshot(20, true)));
            assertEquals(1L, database.readVersion());
            assertTrue(purchased(database));
            database.applySnapshot(ORIGIN, new ShoppingListSnapshot(2, Collections.emptyList()));
            assertTrue(database.readItems().isEmpty());
            assertTrue(database.hasMissingPendingProduct());
            assertEquals(id, database.readFirstOperation().id);
            database.applySnapshot(ORIGIN, snapshot(3, false));
            assertFalse(database.hasMissingPendingProduct());
            assertTrue(purchased(database));
        }
    }

    @Test
    public void failedReconciliationRollsBackSnapshotVersionAndAck() {
        try (ShoppingListDatabase database = open()) {
            database.applySnapshot(ORIGIN, snapshot(2, false));
            database.togglePurchased("2");
            SyncOperation operation = database.readFirstOperation();
            ShoppingItem duplicate = new ShoppingItem("2", "Pan", false);
            try {
                database.applySyncResponse(ORIGIN, new SyncResponse(operation.id, 3,
                        new ShoppingListSnapshot(3, Arrays.asList(duplicate, duplicate))));
                fail("Duplicate ID should roll back the reconciliation");
            } catch (SQLiteConstraintException expected) {
                assertEquals(operation.id, database.readFirstOperation().id);
                assertEquals(2L, database.readVersion());
                assertTrue(purchased(database));
            }
        }
    }

    private ShoppingListDatabase open() {
        return new ShoppingListDatabase(context, databaseName);
    }

    private void createVersionOne(String firstId, String secondId) {
        try (SQLiteDatabase legacy = context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null)) {
            legacy.execSQL("CREATE TABLE shopping_items (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, "
                    + "purchased INTEGER NOT NULL CHECK (purchased IN (0, 1)), position INTEGER NOT NULL)");
            legacy.execSQL("INSERT INTO shopping_items VALUES (?, 'Tomates', 1, 4)", new Object[]{firstId});
            legacy.execSQL("INSERT INTO shopping_items VALUES (?, 'Leche', 0, 0)", new Object[]{secondId});
            legacy.setVersion(1);
        }
    }

    private static ShoppingListSnapshot snapshot(long version, boolean purchased) {
        return new ShoppingListSnapshot(version, Collections.singletonList(new ShoppingItem("2", "Pan", purchased)));
    }

    private static boolean purchased(ShoppingListDatabase database) {
        return database.readItems().get(0).purchased;
    }
}
