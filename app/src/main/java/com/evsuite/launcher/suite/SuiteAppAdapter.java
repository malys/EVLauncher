package com.evsuite.launcher.suite;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.evsuite.launcher.R;

import java.util.List;

final class SuiteAppAdapter extends RecyclerView.Adapter<SuiteAppAdapter.Holder> {
    interface Listener {
        void onAction(SuiteAppState app);
        void onBeta(SuiteAppState app);
    }

    private final List<SuiteAppState> apps;
    private final Listener listener;

    SuiteAppAdapter(List<SuiteAppState> apps, Listener listener) {
        this.apps = apps;
        this.listener = listener;
    }

    @NonNull @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_suite_app, parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Holder holder, int position) {
        SuiteAppState app = apps.get(position);
        holder.name.setText(app.beta
                ? holder.itemView.getContext().getString(R.string.suite_beta_name, app.name) : app.name);
        String status = status(holder.itemView, app);
        if (app.thirdPartySigner != null) {
            status += "\n" + holder.itemView.getContext().getString(R.string.suite_third_party_warning);
        }
        if (app.thirdPartySigner != null && app.betaEnabled) {
            status += "\n" + holder.itemView.getContext().getString(R.string.suite_beta_replaces);
        }
        if (app.beta) status += "\n" + holder.itemView.getContext().getString(R.string.suite_beta_warning);
        holder.status.setText(status);
        holder.beta.setVisibility(app.canOfferBeta() ? View.VISIBLE : View.GONE);
        holder.beta.setText(app.betaEnabled ? R.string.suite_beta_on : R.string.suite_beta_off);
        holder.beta.setOnClickListener(v -> listener.onBeta(app));
        holder.action.setText(app.downloaded ? R.string.suite_install : actionLabel(holder.itemView, app.action));
        holder.action.setVisibility(app.action == SuiteAppState.Action.NONE ? View.INVISIBLE : View.VISIBLE);
        holder.action.setOnClickListener(v -> listener.onAction(app));
    }

    @Override public int getItemCount() { return apps.size(); }

    private static String status(View view, SuiteAppState app) {
        if (app.disabled) return view.getContext().getString(R.string.service_mode_app_disabled);
        if (app.action == SuiteAppState.Action.UPDATE) return view.getContext().getString(
                app.downloaded ? R.string.suite_update_downloaded : R.string.suite_update_available,
                app.installedVersion, app.localVersion);
        if (app.action == SuiteAppState.Action.INSTALL) return view.getContext().getString(
                R.string.suite_ready_to_install, app.localVersion);
        if (app.installedVersionCode >= 0 && app.localVersion != null) return view.getContext().getString(
                R.string.suite_up_to_date, app.installedVersion);
        if (app.installedVersionCode >= 0) return view.getContext().getString(
                R.string.suite_installed, app.installedVersion);
        return view.getContext().getString(R.string.suite_not_installed);
    }

    private static int actionLabel(View view, SuiteAppState.Action action) {
        switch (action) {
            case INSTALL:
            case UPDATE: return R.string.suite_download;
            case OPEN: return R.string.suite_open;
            default: return R.string.suite_open;
        }
    }

    static final class Holder extends RecyclerView.ViewHolder {
        final TextView name, status, action, beta;
        Holder(View item) {
            super(item);
            name = item.findViewById(R.id.suite_app_name);
            status = item.findViewById(R.id.suite_app_status);
            action = item.findViewById(R.id.suite_app_action);
            beta = item.findViewById(R.id.suite_app_beta);
        }
    }
}
