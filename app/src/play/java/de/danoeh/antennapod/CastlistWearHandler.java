package de.danoeh.antennapod;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.android.gms.wearable.Wearable;

import java.util.ArrayList;
import java.util.List;

import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.playlist.Playlist;
import de.danoeh.antennapod.net.sync.wearinterface.CastlistWearPlaylists;
import de.danoeh.antennapod.playback.service.PlaybackServiceStarter;
import de.danoeh.antennapod.storage.database.PlaylistPlayback;
import de.danoeh.antennapod.storage.database.PlaylistCatalog;
import de.danoeh.antennapod.storage.database.PlaylistSummary;

final class CastlistWearHandler {
    private static final String TAG = "CastlistWearHandler";

    private CastlistWearHandler() {
    }

    static boolean handle(@NonNull Context context, @NonNull String path, @NonNull String sourceNodeId) {
        if (CastlistWatchSync.handleMessage(context, path, sourceNodeId)) {
            return true;
        }
        if (CastlistWearPlaylists.PLAYLISTS.equals(path)) {
            byte[] payload = CastlistWearPlaylists.toBytes(listPlaylists(context));
            Wearable.getMessageClient(context).sendMessage(sourceNodeId, path, payload)
                    .addOnFailureListener(e -> Log.e(TAG, "Failed to send playlists", e));
            return true;
        }
        Long playlistId = CastlistWearPlaylists.parsePlayPlaylistPath(path);
        if (playlistId != null) {
            playPlaylist(context, playlistId);
            return true;
        }
        return path.startsWith(CastlistWearPlaylists.PLAY_PLAYLIST_PREFIX);
    }

    @NonNull
    private static List<CastlistWearPlaylists.Entry> listPlaylists(@NonNull Context context) {
        List<CastlistWearPlaylists.Entry> entries = new ArrayList<>();
        PlaylistCatalog catalog = PlaylistCatalog.getInstance();
        for (Playlist playlist : catalog.getPlaylists()) {
            PlaylistSummary summary = catalog.getSummary(playlist.getId());
            entries.add(new CastlistWearPlaylists.Entry(playlist.getId(), playlist.getName(),
                    playlist.isManual() ? CastlistWearPlaylists.KIND_MANUAL : CastlistWearPlaylists.KIND_SMART,
                    summary.getEpisodeCount(), summary.getTimeLeftMillis()));
        }
        if (!entries.isEmpty()) {
            PlaylistSummary all = catalog.getSummary(CastlistWearPlaylists.ALL_PLAYLISTS);
            entries.add(0, new CastlistWearPlaylists.Entry(CastlistWearPlaylists.ALL_PLAYLISTS,
                    context.getString(R.string.playlists_all), CastlistWearPlaylists.KIND_ALL,
                    all.getEpisodeCount(), all.getTimeLeftMillis()));
        }
        return entries;
    }

    private static void playPlaylist(@NonNull Context context, long requestedId) {
        long target = requestedId;
        FeedItem first = null;
        if (requestedId == CastlistWearPlaylists.ALL_PLAYLISTS) {
            for (Playlist playlist : PlaylistCatalog.getInstance().getPlaylists()) {
                List<FeedItem> episodes = PlaylistCatalog.getInstance().getEpisodes(playlist.getId());
                if (!episodes.isEmpty() && episodes.get(0).getMedia() != null) {
                    target = playlist.getId();
                    first = episodes.get(0);
                    break;
                }
            }
        } else {
            List<FeedItem> episodes = PlaylistCatalog.getInstance().getEpisodes(requestedId);
            if (!episodes.isEmpty() && episodes.get(0).getMedia() != null) {
                first = episodes.get(0);
            }
        }
        if (first == null) {
            Log.d(TAG, "Nothing to play in playlist " + requestedId);
            return;
        }
        Context appContext = context.getApplicationContext();
        PlaylistPlayback.start(appContext, target);
        new PlaybackServiceStarter(appContext, first.getMedia())
                .start();
    }
}
