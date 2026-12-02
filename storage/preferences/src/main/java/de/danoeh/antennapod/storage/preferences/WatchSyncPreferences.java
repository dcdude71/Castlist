package de.danoeh.antennapod.storage.preferences;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceManager;

/** Castlist: playlists copied to the watch (play flavor only; the settings stay hidden elsewhere). */
public final class WatchSyncPreferences {
    public static final String PREF_ENABLED = "prefWatchSync";
    public static final String PREF_EPISODES_PER_PLAYLIST = "prefWatchEpisodesPerPlaylist";
    public static final String PREF_STORAGE_LIMIT_GB = "prefWatchStorageLimit";
    public static final String PREF_WIFI_DOWNLOAD = "prefWatchWifiDownload";
    public static final String PREF_SYNC_NOW = "prefWatchSyncNow";
    public static final String PREF_SYNCED_PLAYLISTS = "prefWatchSyncedPlaylists";
    /** What the watch last reported: written by the play flavor, shown in settings. */
    public static final String PREF_STATUS_LAST_SYNC = "watchSyncLastSync";
    public static final String PREF_STATUS_USED_BYTES = "watchSyncUsedBytes";
    public static final String PREF_STATUS_EPISODES = "watchSyncEpisodes";
    public static final int DEFAULT_EPISODES_PER_PLAYLIST = 3;
    public static final int DEFAULT_STORAGE_LIMIT_GB = 2;

    /** Handled by the play flavor's watch sync; nothing receives it elsewhere. */
    public static final String ACTION_PUSH = "io.github.dcdude71.castlist.WATCH_SYNC_PUSH";
    public static final String EXTRA_SYNC_NOW = "syncNow";

    private WatchSyncPreferences() {
    }

    public static boolean isEnabled(@NonNull Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREF_ENABLED, false);
    }

    public static int getEpisodesPerPlaylist(@NonNull Context context) {
        return parse(PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF_EPISODES_PER_PLAYLIST, null), DEFAULT_EPISODES_PER_PLAYLIST);
    }

    public static long getStorageLimitBytes(@NonNull Context context) {
        int gigabytes = parse(PreferenceManager.getDefaultSharedPreferences(context)
                .getString(PREF_STORAGE_LIMIT_GB, null), DEFAULT_STORAGE_LIMIT_GB);
        // Decimal, like the sizes Android shows.
        return gigabytes * 1_000_000_000L;
    }

    public static boolean isWifiDownloadAllowed(@NonNull Context context) {
        return PreferenceManager.getDefaultSharedPreferences(context).getBoolean(PREF_WIFI_DOWNLOAD, true);
    }

    /** Sends the current settings and playlists to the watch; with syncNow the watch also copies episodes. */
    public static void push(@NonNull Context context, boolean syncNow) {
        context.sendBroadcast(new Intent(ACTION_PUSH)
                .setPackage(context.getPackageName())
                .putExtra(EXTRA_SYNC_NOW, syncNow));
    }

    private static int parse(String value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
