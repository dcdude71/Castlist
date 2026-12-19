package de.danoeh.antennapod.ui.screen.playlist;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.playlist.Playlist;
import de.danoeh.antennapod.storage.database.PlaylistCatalog;
import de.danoeh.antennapod.storage.database.PlaylistSummary;
import de.danoeh.antennapod.ui.appstartintent.PlaylistPlayStarter;

public class PlaylistChangeDispatcher {
    static final String PREF_NAME = "PlaylistChangeDispatcher";
    private static final String PREF_PLAYLISTS = "playlists";
    private static final String PREF_SUMMARIES = "summaries";

    public interface Listener {
        void onPlaylistsChanged();

        void onSummariesChanged();

        boolean wantsSummaries();
    }

    private final SharedPreferences prefs;
    private final Listener listener;

    public PlaylistChangeDispatcher(@NonNull Context context, @NonNull Listener listener) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        this.listener = listener;
    }

    public synchronized void check() {
        PlaylistCatalog catalog = PlaylistCatalog.getInstance();
        List<Playlist> playlists = catalog.getPlaylists();
        StringBuilder names = new StringBuilder(Locale.getDefault().toString()).append('\n');
        for (Playlist playlist : playlists) {
            names.append(playlist.getId()).append(':').append(playlist.getName()).append('\n');
        }
        String playlistsKey = names.toString();
        String summariesKey = prefs.getString(PREF_SUMMARIES, null);
        if (listener.wantsSummaries()) {
            StringBuilder summaries = new StringBuilder();
            for (Playlist playlist : playlists) {
                append(summaries, playlist.getId(), catalog.getSummary(playlist.getId()),
                        catalog.getEpisodes(playlist.getId()));
            }
            append(summaries, PlaylistPlayStarter.ALL_PLAYLISTS,
                    catalog.getSummary(PlaylistPlayStarter.ALL_PLAYLISTS),
                    catalog.getEpisodes(PlaylistPlayStarter.ALL_PLAYLISTS));
            summariesKey = summaries.toString();
        }
        boolean playlistsChanged = !playlistsKey.equals(prefs.getString(PREF_PLAYLISTS, null));
        boolean summariesChanged = !Objects.equals(summariesKey, prefs.getString(PREF_SUMMARIES, null));
        if (!playlistsChanged && !summariesChanged) {
            return;
        }
        prefs.edit().putString(PREF_PLAYLISTS, playlistsKey).putString(PREF_SUMMARIES, summariesKey).apply();
        if (playlistsChanged) {
            listener.onPlaylistsChanged();
        } else {
            listener.onSummariesChanged();
        }
    }

    private static void append(@NonNull StringBuilder builder, long id, @NonNull PlaylistSummary summary,
                               @NonNull List<FeedItem> episodes) {
        List<Long> episodeIds = new ArrayList<>();
        for (FeedItem episode : episodes) {
            episodeIds.add(episode.getId());
        }
        builder.append(id).append(':').append(summary.getEpisodeCount()).append(':')
                .append(summary.getPodcastCount()).append(':').append(summary.getTimeLeftMillis() / 60_000)
                .append(':').append(episodeIds.hashCode()).append('\n');
    }
}
