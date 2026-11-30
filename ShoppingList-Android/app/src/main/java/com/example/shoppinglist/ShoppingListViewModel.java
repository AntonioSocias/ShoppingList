package com.example.shoppinglist;

import android.app.Application;
import android.database.sqlite.SQLiteException;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.MainThread;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ShoppingListViewModel extends AndroidViewModel {
    private final ShoppingListDatabase database;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final MutableLiveData<List<ShoppingItem>> items = new MutableLiveData<>();
    private final MutableLiveData<Boolean> storageError = new MutableLiveData<>();
    private final MutableLiveData<Boolean> listOutdated = new MutableLiveData<>(false);
    private final MutableLiveData<SyncNotice> syncNotice = new MutableLiveData<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ConnectivityManager connectivityManager;
    private final ShoppingListSynchronizer synchronizer;
    private final String serverOrigin;
    private boolean unavailable;
    private boolean syncFailed;

    private final ConnectivityManager.NetworkCallback networkCallback =
            new ConnectivityManager.NetworkCallback() {
                @Override
                public void onAvailable(@NonNull Network network) {
                    mainHandler.post(() -> refreshConnectivity(true));
                }

                @Override
                public void onCapabilitiesChanged(@NonNull Network network,
                        @NonNull NetworkCapabilities capabilities) {
                    mainHandler.post(() -> refreshConnectivity(false));
                }

                @Override
                public void onLost(@NonNull Network network) {
                    mainHandler.post(() -> refreshConnectivity(false));
                }
            };

    public ShoppingListViewModel(@NonNull Application application) {
        super(application);
        database = new ShoppingListDatabase(application, "shopping_list.db");
        if (BuildConfig.SHOPPING_LIST_SYNC_ENABLED) {
            ShoppingListApi api = new ShoppingListApi();
            serverOrigin = api.serverOrigin();
            synchronizer = new ShoppingListSynchronizer(mainHandler, executor, database, api,
                    BuildConfig.SHOPPING_LIST_POLL_MS, this::refreshLocalState,
                    this::setSyncFailed, this::reportStorageError);
            syncFailed = true;
        } else {
            serverOrigin = null;
            synchronizer = null;
        }
        connectivityManager = application.getSystemService(ConnectivityManager.class);
        connectivityManager.registerDefaultNetworkCallback(networkCallback);
        refreshConnectivity(false);
        updateItems(() -> {});
    }

    private void refreshConnectivity(boolean reconnected) {
        Network network = connectivityManager.getActiveNetwork();
        if (synchronizer != null) {
            // A local server may be reachable over a network without validated Internet.
            unavailable = network == null;
            synchronizer.networkChanged(!unavailable, reconnected);
        } else {
            NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(network);
            unavailable = capabilities == null
                    || !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    || !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
        }
        updateListOutdated();
    }

    private void setSyncFailed(boolean failed) {
        syncFailed = failed;
        updateListOutdated();
    }

    private void updateListOutdated() {
        boolean outdated = unavailable || syncFailed;
        if (!Boolean.valueOf(outdated).equals(listOutdated.getValue())) {
            listOutdated.setValue(outdated);
        }
    }

    LiveData<Boolean> getListOutdated() {
        return listOutdated;
    }

    void setForeground(boolean foreground) {
        if (synchronizer != null) {
            synchronizer.setForeground(foreground);
        }
    }

    /** Records a failed server request. A successfully stored snapshot clears this state. */
    @MainThread
    public void reportSyncFailure() {
        executor.execute(() -> mainHandler.post(() -> setSyncFailed(true)));
    }

    LiveData<List<ShoppingItem>> getItems() {
        return items;
    }

    LiveData<Boolean> getStorageError() {
        return storageError;
    }

    LiveData<SyncNotice> getSyncNotice() {
        return syncNotice;
    }

    void clearStorageError() {
        storageError.setValue(false);
    }

    void togglePurchased(String id) {
        updateItems(() -> database.togglePurchased(id));
    }

    void discardRejectedOperation(UUID id) {
        updateItems(() -> database.discardRejectedOperation(id));
    }

    /** Imports a local list before binding. Server snapshots require a version and origin. */
    @MainThread
    public void importSnapshot(@NonNull List<ShoppingItem> snapshot) {
        List<ShoppingItem> copy = new ArrayList<>(snapshot.size());
        for (ShoppingItem item : snapshot) {
            copy.add(Objects.requireNonNull(item));
        }
        updateItems(() -> {
            database.replaceItems(copy);
            mainHandler.post(() -> setSyncFailed(false));
        });
    }

    private void updateItems(Runnable update) {
        executor.execute(() -> {
            try {
                update.run();
                refreshLocalState();
                if (synchronizer != null) {
                    mainHandler.post(synchronizer::wake);
                }
            } catch (SQLiteException e) {
                reportStorageError(e);
            }
        });
    }

    private void refreshLocalState() {
        items.postValue(database.readItems());
        SyncOperation first = database.readFirstOperation();
        SyncNotice notice = null;
        if (first != null && first.rejectionStatus != null) {
            notice = new SyncNotice(R.string.shopping_sync_rejected, first.id);
        } else if (serverOrigin != null && !database.canSyncWith(serverOrigin)) {
            notice = new SyncNotice(R.string.shopping_sync_binding_blocked, null);
        } else if (database.hasMissingPendingProduct()) {
            notice = new SyncNotice(R.string.shopping_sync_missing_product, null);
        }
        syncNotice.postValue(notice);
    }

    private void reportStorageError(SQLiteException e) {
        Log.e("ShoppingList", "Could not access the saved shopping list", e);
        storageError.postValue(true);
    }

    @Override
    protected void onCleared() {
        if (synchronizer != null) {
            synchronizer.close();
        }
        connectivityManager.unregisterNetworkCallback(networkCallback);
        executor.execute(database::close);
        executor.shutdown();
    }

    static final class SyncNotice {
        final int message;
        final UUID rejectedOperation;

        SyncNotice(int message, UUID rejectedOperation) {
            this.message = message;
            this.rejectedOperation = rejectedOperation;
        }
    }
}
