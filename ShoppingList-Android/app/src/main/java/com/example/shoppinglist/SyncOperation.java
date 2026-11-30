package com.example.shoppinglist;

import java.util.UUID;

final class SyncOperation {
    final UUID id;
    final String productId;
    final boolean purchased;
    final Integer rejectionStatus;

    SyncOperation(UUID id, String productId, boolean purchased, Integer rejectionStatus) {
        this.id = id;
        this.productId = productId;
        this.purchased = purchased;
        this.rejectionStatus = rejectionStatus;
    }
}
