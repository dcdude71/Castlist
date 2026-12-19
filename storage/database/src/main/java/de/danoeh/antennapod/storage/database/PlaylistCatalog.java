package de.danoeh.antennapod.storage.database;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import de.danoeh.antennapod.event.FeedEvent;
import de.danoeh.antennapod.event.FeedItemEvent;
import de.danoeh.antennapod.event.FeedListUpdateEvent;
import de.danoeh.antennapod.event.PlaylistEvent;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.playlist.Playlist;
import de.danoeh.antennapod.model.playlist.PlaylistRule;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.ui.appstartintent.PlaylistPlayStarter;

public final class PlaylistCatalog {
    private static PlaylistCatalog instance;

    private final Object lock = new Object();
    private final Map<Long, Entry> entries = new LinkedHashMap<>();
    @Nullable
    private List<Playlist> playlists;
    private long generation = 0;

    private PlaylistCatalog() {
    }

    @NonNull
    public static synchronized PlaylistCatalog getInstance() {
        if (instance == null) {
            instance = new PlaylistCatalog();
            EventBus.getDefault().register(new ChangeListener(instance));
        }
        return instance;
    }

    @NonNull
    public List<Playlist> getPlaylists() {
        long seen;
        synchronized (lock) {
            if (playlists != null) {
                return playlists;
            }
            seen = generation;
        }
        List<Playlist> loaded = Collections.unmodifiableList(PlaylistReader.getPlaylists());
        synchronized (lock) {
            if (generation == seen) {
                playlists = loaded;
            }
        }
        return loaded;
    }

    @NonNull
    public List<FeedItem> getEpisodes(long playlistId) {
        return entry(playlistId).episodes;
    }

    @NonNull
    public PlaylistSummary getSummary(long playlistId) {
        Entry entry = entry(playlistId);
        return new PlaylistSummary(entry.podcastCount, entry.episodes.size(),
                liveTimeLeft(entry.episodes), entry.feedIds);
    }

    private void discard() {
        synchronized (lock) {
            generation++;
            playlists = null;
            entries.clear();
        }
    }

    @NonNull
    private Entry entry(long playlistId) {
        long playingMediaId = PlaybackPreferences.getCurrentlyPlayingFeedMediaId();
        long seen;
        synchronized (lock) {
            Entry cached = entries.get(playlistId);
            if (cached != null && cached.playingMediaId == playingMediaId) {
                return cached;
            }
            seen = generation;
        }
        Entry computed = playlistId == PlaylistPlayStarter.ALL_PLAYLISTS
                ? computeAll(playingMediaId) : compute(playlistId, playingMediaId);
        synchronized (lock) {
            if (generation == seen) {
                entries.put(playlistId, computed);
            }
        }
        return computed;
    }

    @NonNull
    private Entry compute(long playlistId, long playingMediaId) {
        Playlist playlist = null;
        for (Playlist candidate : getPlaylists()) {
            if (candidate.getId() == playlistId) {
                playlist = candidate;
            }
        }
        if (playlist == null) {
            return new Entry(0, new ArrayList<>(), new HashSet<>(), playingMediaId);
        }
        List<PlaylistRule> rules = PlaylistReader.getRules(playlistId);
        Set<Long> feedIds = new HashSet<>();
        for (PlaylistRule rule : rules) {
            feedIds.add(rule.getFeedId());
        }
        List<FeedItem> episodes = PlaylistReader.getEpisodes(playlistId);
        if (playlist.isManual()) {
            for (FeedItem episode : episodes) {
                feedIds.add(episode.getFeedId());
            }
        }
        return new Entry(rules.size(), episodes, feedIds, playingMediaId);
    }

    @NonNull
    private Entry computeAll(long playingMediaId) {
        Map<Long, FeedItem> unique = new LinkedHashMap<>();
        Set<Long> feedIds = new HashSet<>();
        Set<Long> ruleFeedIds = new HashSet<>();
        for (Playlist playlist : getPlaylists()) {
            Entry entry = entry(playlist.getId());
            for (FeedItem episode : entry.episodes) {
                unique.put(episode.getId(), episode);
            }
            feedIds.addAll(entry.feedIds);
            if (!playlist.isManual()) {
                ruleFeedIds.addAll(entry.feedIds);
            }
        }
        return new Entry(ruleFeedIds.size(), new ArrayList<>(unique.values()), feedIds, playingMediaId);
    }

    private static long liveTimeLeft(@NonNull List<FeedItem> episodes) {
        long playingMediaId = PlaybackPreferences.getCurrentlyPlayingFeedMediaId();
        long total = 0;
        for (FeedItem episode : episodes) {
            FeedMedia media = episode.getMedia();
            if (media == null) {
                continue;
            }
            if (media.getId() == playingMediaId) {
                FeedMedia live = DBReader.getFeedMedia(playingMediaId);
                if (live != null) {
                    media = live;
                }
            }
            total += Math.max(0, media.getDuration() - media.getPosition());
        }
        return total;
    }

    public static final class ChangeListener {
        private final PlaylistCatalog catalog;

        ChangeListener(@NonNull PlaylistCatalog catalog) {
            this.catalog = catalog;
        }

        @Subscribe(threadMode = ThreadMode.POSTING, priority = 100)
        public void onPlaylistChanged(PlaylistEvent event) {
            catalog.discard();
        }

        @Subscribe(threadMode = ThreadMode.POSTING, priority = 100)
        public void onEpisodesChanged(FeedItemEvent event) {
            catalog.discard();
        }

        @Subscribe(threadMode = ThreadMode.POSTING, priority = 100)
        public void onFeedsChanged(FeedListUpdateEvent event) {
            catalog.discard();
        }

        @Subscribe(threadMode = ThreadMode.POSTING, priority = 100)
        public void onFeedSettingsChanged(FeedEvent event) {
            catalog.discard();
        }
    }

    private static final class Entry {
        final int podcastCount;
        final List<FeedItem> episodes;
        final Set<Long> feedIds;
        final long playingMediaId;

        Entry(int podcastCount, @NonNull List<FeedItem> episodes, @NonNull Set<Long> feedIds,
                long playingMediaId) {
            this.podcastCount = podcastCount;
            this.episodes = Collections.unmodifiableList(episodes);
            this.feedIds = feedIds;
            this.playingMediaId = playingMediaId;
        }
    }
}
