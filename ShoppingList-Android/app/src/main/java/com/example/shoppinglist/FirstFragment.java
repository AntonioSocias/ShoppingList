package com.example.shoppinglist;

import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.color.MaterialColors;
import com.google.android.material.snackbar.Snackbar;

import java.util.Objects;
import java.util.UUID;

public class FirstFragment extends Fragment {

    private Snackbar outdatedNotice;
    private int noticeMessage;
    private UUID noticeOperation;

    public FirstFragment() {
        super(R.layout.fragment_first);
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        ListView shoppingList = view.findViewById(R.id.shopping_list);
        ShoppingListViewModel model = new ViewModelProvider(requireActivity()).get(ShoppingListViewModel.class);
        getViewLifecycleOwner().getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onStart(@NonNull LifecycleOwner owner) {
                model.setForeground(true);
            }

            @Override
            public void onStop(@NonNull LifecycleOwner owner) {
                model.setForeground(false);
            }
        });

        ArrayAdapter<ShoppingItem> adapter = new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_list_item_1) {
            @NonNull
            @Override
            public View getView(int position, View convertView, @NonNull ViewGroup parent) {
                TextView row = (TextView) super.getView(position, convertView, parent);
                ShoppingItem item = Objects.requireNonNull(getItem(position));
                int flags = row.getPaintFlags();
                row.setPaintFlags(item.purchased
                        ? flags | Paint.STRIKE_THRU_TEXT_FLAG
                        : flags & ~Paint.STRIKE_THRU_TEXT_FLAG);
                ViewCompat.setStateDescription(row, getContext().getText(item.purchased
                        ? R.string.shopping_item_purchased : R.string.shopping_item_pending));
                return row;
            }
        };

        shoppingList.setAdapter(adapter);
        shoppingList.setOnItemClickListener((parent, row, position, id) -> {
            ShoppingItem item = Objects.requireNonNull(adapter.getItem(position));
            model.togglePurchased(item.id);
        });

        model.getItems().observe(getViewLifecycleOwner(), items -> {
            adapter.setNotifyOnChange(false);
            adapter.clear();
            adapter.addAll(items);
            adapter.notifyDataSetChanged();
        });

        Drawable normalBackground = shoppingList.getBackground();
        int warningColor = MaterialColors.layer(shoppingList,
                com.google.android.material.R.attr.colorSurface,
                com.google.android.material.R.attr.colorError, 0.12f);

        Runnable renderNotice = () -> {
            ShoppingListViewModel.SyncNotice notice = model.getSyncNotice().getValue();
            boolean outdated = Boolean.TRUE.equals(model.getListOutdated().getValue());
            int message = notice != null ? notice.message : (outdated ? R.string.shopping_list_outdated : 0);
            UUID operation = notice == null ? null : notice.rejectedOperation;
            if (noticeMessage == message && Objects.equals(noticeOperation, operation)) {
                return;
            }
            dismissOutdatedNotice();
            noticeMessage = message;
            noticeOperation = operation;
            shoppingList.setBackground(message == 0 ? normalBackground : new ColorDrawable(warningColor));
            if (message != 0) {
                int duration = notice == null ? Snackbar.LENGTH_LONG : Snackbar.LENGTH_INDEFINITE;
                Snackbar snackbar = Snackbar.make(view, message, duration).setAnchorView(R.id.fab);
                outdatedNotice = snackbar;
                if (operation != null) {
                    snackbar.setAction(R.string.shopping_sync_resolve, button -> {
                        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                                .setMessage(R.string.shopping_sync_discard_message)
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(R.string.shopping_sync_discard,
                                        (confirmed, which) -> model.discardRejectedOperation(operation))
                                .create();
                        dialog.setOnDismissListener(dismissed -> {
                            if (outdatedNotice == snackbar && view.isAttachedToWindow()) {
                                snackbar.show();
                            }
                        });
                        dialog.show();
                    });
                }
                snackbar.show();
            }
        };
        model.getListOutdated().observe(getViewLifecycleOwner(), outdated -> renderNotice.run());
        model.getSyncNotice().observe(getViewLifecycleOwner(), notice -> renderNotice.run());

        model.getStorageError().observe(getViewLifecycleOwner(), failed -> {
            if (Boolean.TRUE.equals(failed)) {
                Snackbar.make(view, R.string.shopping_list_storage_error, Snackbar.LENGTH_LONG).show();
                model.clearStorageError();
            }
        });
    }

    @Override
    public void onDestroyView() {
        dismissOutdatedNotice();
        noticeMessage = 0;
        noticeOperation = null;
        super.onDestroyView();
    }

    private void dismissOutdatedNotice() {
        if (outdatedNotice != null) {
            outdatedNotice.dismiss();
            outdatedNotice = null;
        }
    }
}
