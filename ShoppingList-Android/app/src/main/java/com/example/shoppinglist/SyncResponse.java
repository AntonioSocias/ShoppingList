package com.example.shoppinglist;

import java.util.Objects;
import java.util.UUID;

final class SyncResponse {
    final UUID operationId;
    final long appliedVersion;
    final ShoppingListSnapshot snapshot;

    SyncResponse(UUID operationId, long appliedVersion, ShoppingListSnapshot snapshot) {
        this.operationId = Objects.requireNonNull(operationId);
        this.snapshot = Objects.requireNonNull(snapshot);
        if (appliedVersion <= 0 || appliedVersion > snapshot.getVersion()) {
            throw new IllegalArgumentException("ACK version is outside the snapshot");
        }
        this.appliedVersion = appliedVersion;
    }
}
