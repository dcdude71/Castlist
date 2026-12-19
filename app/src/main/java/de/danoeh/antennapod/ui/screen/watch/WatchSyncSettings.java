package de.danoeh.antennapod.ui.screen.watch;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import androidx.preference.PreferenceFragmentCompat;
import androidx.preference.PreferenceManager;
import androidx.preference.TwoStatePreference;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;

import de.danoeh.antennapod.BuildConfig;
import de.danoeh.antennapod.R;
import de.danoeh.antennapod.model.playlist.Playlist;
import de.danoeh.antennapod.storage.database.PlaylistCatalog;
import de.danoeh.antennapod.storage.preferences.WatchSyncPreferences;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** Castlist features › Watch. Only the play flavor talks to the watch, so the section is hidden elsewhere. */
public final class WatchSyncSettings {
    private static final String PREF_CATEGORY = "prefWatchCategory";

    private WatchSyncSettings() {
    }

    public static boolean isSupported() {
        return "play".equals(BuildConfig.FLAVOR);
    }

    public static void setup(@NonNull PreferenceFragmentCompat fragment) {
        Context context = fragment.requireContext();
        Preference category = fragment.findPreference(PREF_CATEGORY);
        if (category == null) {
            return;
        }
        if (!isSupported()) {
            category.setVisible(false);
            return;
        }
        TwoStatePreference enabled = fragment.findPreference(WatchSyncPreferences.PREF_ENABLED);
        if (enabled != null) {
            enabled.setOnPreferenceChangeListener((preference, newValue) -> {
                if ((Boolean) newValue) {
                    fragment.getListView().post(() -> WatchSyncPreferences.push(context, false));
                    return true;
                }
                new MaterialAlertDialogBuilder(context)
                        .setTitle(R.string.watch_sync_turn_off_title)
                        .setMessage(R.string.watch_sync_turn_off_message)
                        .setPositiveButton(R.string.watch_sync_turn_off_confirm, (dialog, which) -> {
                            enabled.setChecked(false);
                            WatchSyncPreferences.push(context, false);
                        })
                        .setNegativeButton(R.string.cancel_label, null)
                        .show();
                return false;
            });
        }
        ListPreference episodes = fragment.findPreference(WatchSyncPreferences.PREF_EPISODES_PER_PLAYLIST);
        if (episodes != null) {
            CharSequence[] values = episodes.getEntryValues();
            CharSequence[] titles = new CharSequence[values.length];
            for (int i = 0; i < values.length; i++) {
                titles[i] = context.getString(R.string.watch_episodes_next, Integer.parseInt(values[i].toString()));
            }
            episodes.setEntries(titles);
            episodes.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
            episodes.setOnPreferenceChangeListener(pushAfterChange(fragment));
        }
        ListPreference storage = fragment.findPreference(WatchSyncPreferences.PREF_STORAGE_LIMIT_GB);
        if (storage != null) {
            CharSequence[] values = storage.getEntryValues();
            CharSequence[] titles = new CharSequence[values.length];
            for (int i = 0; i < values.length; i++) {
                titles[i] = context.getString(R.string.watch_storage_gb, Integer.parseInt(values[i].toString()));
            }
            storage.setEntries(titles);
            storage.setSummaryProvider(ListPreference.SimpleSummaryProvider.getInstance());
            storage.setOnPreferenceChangeListener(pushAfterChange(fragment));
        }
        Preference wifi = fragment.findPreference(WatchSyncPreferences.PREF_WIFI_DOWNLOAD);
        if (wifi != null) {
            wifi.setOnPreferenceChangeListener(pushAfterChange(fragment));
        }
        Preference syncNow = fragment.findPreference(WatchSyncPreferences.PREF_SYNC_NOW);
        if (syncNow != null) {
            syncNow.setOnPreferenceClickListener(preference -> {
                WatchSyncPreferences.push(context, true);
                Toast.makeText(context, R.string.watch_sync_now_sent, Toast.LENGTH_LONG).show();
                return true;
            });
        }
    }

    private static Preference.OnPreferenceChangeListener pushAfterChange(PreferenceFragmentCompat fragment) {
        Context context = fragment.requireContext();
        return (preference, newValue) -> {
            // The new value is saved after this returns.
            fragment.getListView().post(() -> WatchSyncPreferences.push(context, false));
            return true;
        };
    }

    /** Refreshes the synced playlists and the watch's last report. */
    public static void updateSummaries(@NonNull PreferenceFragmentCompat fragment) {
        if (!isSupported()) {
            return;
        }
        Context context = fragment.requireContext();
        Preference syncNow = fragment.findPreference(WatchSyncPreferences.PREF_SYNC_NOW);
        if (syncNow != null) {
            SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
            long lastSync = prefs.getLong(WatchSyncPreferences.PREF_STATUS_LAST_SYNC, 0);
            if (lastSync > 0) {
                int count = prefs.getInt(WatchSyncPreferences.PREF_STATUS_EPISODES, 0);
                String used = Formatter.formatShortFileSize(context,
                        prefs.getLong(WatchSyncPreferences.PREF_STATUS_USED_BYTES, 0));
                String limit = Formatter.formatShortFileSize(context,
                        WatchSyncPreferences.getStorageLimitBytes(context));
                String status = context.getResources().getQuantityString(R.plurals.num_episodes, count, count)
                        + ", " + context.getString(R.string.watch_storage_used, used, limit);
                syncNow.setSummary(context.getString(R.string.pref_watch_sync_now_status,
                        DateUtils.getRelativeTimeSpanString(lastSync, System.currentTimeMillis(),
                                DateUtils.MINUTE_IN_MILLIS), status));
            } else {
                syncNow.setSummary(R.string.pref_watch_sync_now_summary);
            }
        }
        Preference synced = fragment.findPreference(WatchSyncPreferences.PREF_SYNCED_PLAYLISTS);
        if (synced == null) {
            return;
        }
        Single.fromCallable(() -> {
            List<String> names = new ArrayList<>();
            for (Playlist playlist : PlaylistCatalog.getInstance().getPlaylists()) {
                if (playlist.isSyncToWatch()) {
                    names.add(playlist.getName());
                }
            }
            return names;
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(names -> synced.setSummary(names.isEmpty()
                        ? context.getString(R.string.pref_watch_synced_playlists_none)
                        : context.getString(R.string.pref_watch_synced_playlists_summary,
                                String.join(", ", names))), Throwable::printStackTrace);
    }
}
