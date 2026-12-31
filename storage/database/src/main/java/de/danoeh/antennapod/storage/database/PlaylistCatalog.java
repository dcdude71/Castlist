package de.danoeh.antennapod.storage.database;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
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
    private static final int PLAYLIST = 0;
    private static final int PODCAST = 1;
    private static final int MANUAL_WITH_PLAYED = 2;

    private static PlaylistCatalog instance;

    private final Object lock = new Object();
    private final Map<Key, Entry> entries = new HashMap<>();
    @Nullable
    private List<Playlist> playlists;
    @Nullable
    private Set<Long> protectedEpisodeIds;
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
        List<Playlist> copies = new ArrayList<>();
        for (Playlist playlist : cachedPlaylists()) {
            copies.add(copy(playlist));
        }
        return copies;
    }

    @Nullable
    public Playlist getPlaylist(long playlistId) {
        Playlist playlist = findPlaylist(playlistId);
        return playlist != null ? copy(playlist) : null;
    }

    @NonNull
    private List<Playlist> cachedPlaylists() {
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

    @Nullable
    private Playlist findPlaylist(long playlistId) {
        for (Playlist playlist : cachedPlaylists()) {
            if (playlist.getId() == playlistId) {
                return playlist;
            }
        }
        return null;
    }

    @NonNull
    private static Playlist copy(@NonNull Playlist playlist) {
        Playlist copy = new Playlist(playlist.getId(), playlist.getName(), playlist.isAutoDownload(),
                playlist.isShowInAndroidAuto(), playlist.getPosition());
        copy.setDownloadedOnly(playlist.isDownloadedOnly());
        copy.setManual(playlist.isManual());
        copy.setKeepPlayed(playlist.isKeepPlayed());
        copy.setSyncToWatch(playlist.isSyncToWatch());
        copy.setEpisodeOrder(playlist.getEpisodeOrder());
        return copy;
    }

    @NonNull
    public List<FeedItem> getEpisodes(long playlistId) {
        return getEpisodes(playlistId, Collections.emptySet());
    }

    @NonNull
    public List<FeedItem> getEpisodes(long playlistId, @NonNull Set<Long> skippedIds) {
        return entry(new Key(PLAYLIST, playlistId, skippedIds)).episodes;
    }

    @NonNull
    public List<FeedItem> getPodcastEpisodes(long feedId, @NonNull Set<Long> skippedIds) {
        return entry(new Key(PODCAST, feedId, skippedIds)).episodes;
    }

    @NonNull
    public List<FeedItem> getManualEpisodes(long playlistId) {
        return entry(new Key(MANUAL_WITH_PLAYED, playlistId, Collections.emptySet())).episodes;
    }

    @NonNull
    public PlaylistSummary getSummary(long playlistId) {
        Entry entry = entry(new Key(PLAYLIST, playlistId, Collections.emptySet()));
        return new PlaylistSummary(entry.podcastCount, entry.episodes.size(),
                liveTimeLeft(entry.episodes), entry.feedIds);
    }

    public long getTimeLeftMillis(@NonNull List<FeedItem> episodes) {
        return liveTimeLeft(episodes);
    }

    @NonNull
    public List<PlaylistRule> getRules(long playlistId) {
        return PlaylistReader.getRules(playlistId);
    }

    @NonNull
    public Set<Long> getPlaylistIdsContaining(long itemId) {
        return PlaylistReader.getPlaylistIdsContaining(itemId);
    }

    public int countEpisodesHiddenByFilters(long playlistId) {
        return PlaylistReader.countEpisodesHiddenByFilters(playlistId);
    }

    @NonNull
    public List<FeedItem> getAutoDownloadEpisodes() {
        return PlaylistReader.getAutoDownloadEpisodes();
    }

    @NonNull
    public Set<Long> getDismissedEpisodeIds() {
        return PlaylistReader.getDismissedEpisodeIds();
    }

    public int getDownloadedEpisodeCountInPlaylists() {
        return PlaylistReader.getDownloadedEpisodeCountInPlaylists();
    }

    @NonNull
    public Set<Long> getEpisodeIdsInPlaylists() {
        long seen;
        synchronized (lock) {
            if (protectedEpisodeIds != null) {
                return protectedEpisodeIds;
            }
            seen = generation;
        }
        Set<Long> loaded = Collections.unmodifiableSet(new HashSet<>(PlaylistReader.getEpisodeIdsInPlaylists()));
        synchronized (lock) {
            if (generation == seen) {
                protectedEpisodeIds = loaded;
            }
        }
        return loaded;
    }

    private void discard() {
        synchronized (lock) {
            generation++;
            playlists = null;
            protectedEpisodeIds = null;
            entries.clear();
        }
    }

    @NonNull
    private Entry entry(@NonNull Key key) {
        long playingMediaId = PlaybackPreferences.getCurrentlyPlayingFeedMediaId();
        long seen;
        synchronized (lock) {
            Entry cached = entries.get(key);
            if (cached != null && cached.playingMediaId == playingMediaId) {
                return cached;
            }
            seen = generation;
        }
        Entry computed = compute(key, playingMediaId);
        synchronized (lock) {
            if (generation == seen) {
                entries.put(key, computed);
            }
        }
        return computed;
    }

    @NonNull
    private Entry compute(@NonNull Key key, long playingMediaId) {
        if (key.kind == PODCAST) {
            return new Entry(1, PlaylistReader.getPodcastEpisodes(key.id, key.skippedIds),
                    Collections.singleton(key.id), playingMediaId);
        }
        if (key.kind == PLAYLIST && key.id == PlaylistPlayStarter.ALL_PLAYLISTS) {
            return computeAll(playingMediaId);
        }
        Playlist playlist = findPlaylist(key.id);
        if (playlist == null) {
            return new Entry(0, new ArrayList<>(), new HashSet<>(), playingMediaId);
        }
        List<PlaylistRule> rules = PlaylistReader.getRules(key.id);
        Set<Long> feedIds = new HashSet<>();
        for (PlaylistRule rule : rules) {
            feedIds.add(rule.getFeedId());
        }
        List<FeedItem> episodes = key.kind == MANUAL_WITH_PLAYED
                ? PlaylistReader.getManualEpisodes(key.id, true)
                : PlaylistReader.getEpisodes(key.id, key.skippedIds);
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
        for (Playlist playlist : cachedPlaylists()) {
            Entry entry = entry(new Key(PLAYLIST, playlist.getId(), Collections.emptySet()));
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

    private static final class Key {
        final int kind;
        final long id;
        final Set<Long> skippedIds;

        Key(int kind, long id, @NonNull Set<Long> skippedIds) {
            this.kind = kind;
            this.id = id;
            this.skippedIds = Collections.unmodifiableSet(new HashSet<>(skippedIds));
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof Key)) {
                return false;
            }
            Key key = (Key) other;
            return kind == key.kind && id == key.id && skippedIds.equals(key.skippedIds);
        }

        @Override
        public int hashCode() {
            return Objects.hash(kind, id, skippedIds);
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
