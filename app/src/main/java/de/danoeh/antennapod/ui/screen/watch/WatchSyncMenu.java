package de.danoeh.antennapod.ui.screen.watch;

import android.content.Context;
import android.view.MenuItem;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.model.playlist.Playlist;
import de.danoeh.antennapod.storage.database.PlaylistWriter;
import de.danoeh.antennapod.storage.preferences.WatchSyncPreferences;
import io.reactivex.rxjava3.core.Completable;
import io.reactivex.rxjava3.schedulers.Schedulers;

/** The playlist menu's "Sync to watch", shown only while playlists on the watch are turned on. */
public final class WatchSyncMenu {
    private WatchSyncMenu() {
    }

    public static void update(@NonNull Context context, @Nullable MenuItem item, @NonNull Playlist playlist) {
        if (item == null) {
            return;
        }
        item.setVisible(WatchSyncSettings.isSupported() && WatchSyncPreferences.isEnabled(context));
        item.setChecked(playlist.isSyncToWatch());
    }

    public static void onToggled(@NonNull Fragment fragment, @NonNull Playlist playlist) {
        Context context = fragment.requireContext().getApplicationContext();
        Completable.fromFuture(PlaylistWriter.updatePlaylist(playlist))
                .subscribeOn(Schedulers.io())
                .subscribe(() -> WatchSyncPreferences.push(context, false), Throwable::printStackTrace);
        if (playlist.isSyncToWatch()) {
            int count = WatchSyncPreferences.getEpisodesPerPlaylist(context);
            Toast.makeText(context, context.getResources().getQuantityString(R.plurals.playlist_sync_to_watch_on,
                    count, count), Toast.LENGTH_LONG).show();
        }
    }
}
