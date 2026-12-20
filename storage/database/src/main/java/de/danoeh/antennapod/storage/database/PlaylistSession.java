package de.danoeh.antennapod.storage.database;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.WorkerThread;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.greenrobot.eventbus.EventBus;

import de.danoeh.antennapod.event.PlaylistTransitionEvent;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.playlist.Playlist;
import de.danoeh.antennapod.net.download.serviceinterface.AutoDownloadManager;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.PlaylistPreferences;

public final class PlaylistSession {
    public static final long NO_PLAYLIST = 0;
    public static final long ALL_PLAYLISTS = -1;
    private static final String PREF_NAME = "PlaylistPlayback";
    private static final String PREF_ACTIVE_PLAYLIST = "activePlaylist";
    private static final String PREF_ACTIVE_PODCAST = "activePodcast";
    private static final String PREF_SKIPPED = "skipped";

    private PlaylistSession() {
    }

    public static void start(@NonNull Context context, long playlistId) {
        getPrefs(context).edit().putLong(PREF_ACTIVE_PLAYLIST, playlistId)
                .putLong(PREF_ACTIVE_PODCAST, NO_PLAYLIST).remove(PREF_SKIPPED).apply();
    }

    public static void startPodcast(@NonNull Context context, long feedId) {
        getPrefs(context).edit().putLong(PREF_ACTIVE_PLAYLIST, NO_PLAYLIST)
                .putLong(PREF_ACTIVE_PODCAST, feedId).remove(PREF_SKIPPED).apply();
    }

    public static void stop(@NonNull Context context) {
        getPrefs(context).edit().putLong(PREF_ACTIVE_PLAYLIST, NO_PLAYLIST)
                .putLong(PREF_ACTIVE_PODCAST, NO_PLAYLIST).remove(PREF_SKIPPED).apply();
    }

    /**
     * Starts a session on the playlist, or on the first playlist with something to play for ALL_PLAYLISTS,
     * and returns the episode to play first. Returns null, without starting, when there is nothing to play.
     */
    @Nullable
    @WorkerThread
    public static FeedItem begin(@NonNull Context context, long requestedId) {
        PlaylistCatalog catalog = PlaylistCatalog.getInstance();
        List<Long> playlistIds = new ArrayList<>();
        if (requestedId == ALL_PLAYLISTS) {
            for (Playlist playlist : catalog.getPlaylists()) {
                playlistIds.add(playlist.getId());
            }
        } else {
            playlistIds.add(requestedId);
        }
        for (long playlistId : playlistIds) {
            List<FeedItem> episodes = catalog.getEpisodes(playlistId);
            if (!episodes.isEmpty() && episodes.get(0).getMedia() != null) {
                start(context, playlistId);
                return episodes.get(0);
            }
        }
        return null;
    }

    /**
     * Starts a session on the podcast and returns the episode to play first: the one already playing,
     * else the most recently played one in progress, else the podcast's first episode.
     */
    @Nullable
    @WorkerThread
    public static FeedItem beginPodcast(@NonNull Context context, long feedId) {
        long current = PlaybackPreferences.getCurrentlyPlayingFeedMediaId();
        FeedItem first = null;
        FeedItem inProgress = null;
        for (FeedItem episode : PlaylistCatalog.getInstance().getPodcastEpisodes(feedId, Collections.emptySet())) {
            FeedMedia media = episode.getMedia();
            if (media == null) {
                continue;
            }
            if (media.getId() == current) {
                first = episode;
                inProgress = null;
                break;
            }
            if (first == null) {
                first = episode;
            }
            if (media.getPosition() > 0 && (inProgress == null
                    || media.getLastPlayedTimeStatistics() > inProgress.getMedia().getLastPlayedTimeStatistics())) {
                inProgress = episode;
            }
        }
        FeedItem start = inProgress != null ? inProgress : first;
        if (start != null) {
            startPodcast(context, feedId);
        }
        return start;
    }

    public static long getActivePodcast(@NonNull Context context) {
        return getPrefs(context).getLong(PREF_ACTIVE_PODCAST, NO_PLAYLIST);
    }

    public static boolean isActive(@NonNull Context context) {
        return getActivePlaylist(context) != NO_PLAYLIST || getActivePodcast(context) != NO_PLAYLIST;
    }

    public static synchronized void unskip(@NonNull Context context, long itemId) {
        Set<String> skipped = new HashSet<>(getPrefs(context).getStringSet(PREF_SKIPPED, Collections.emptySet()));
        if (skipped.remove(String.valueOf(itemId))) {
            getPrefs(context).edit().putStringSet(PREF_SKIPPED, skipped).apply();
        }
    }

    private static synchronized void skip(@NonNull Context context, long itemId) {
        Set<String> skipped = new HashSet<>(getPrefs(context).getStringSet(PREF_SKIPPED, Collections.emptySet()));
        if (skipped.add(String.valueOf(itemId))) {
            getPrefs(context).edit().putStringSet(PREF_SKIPPED, skipped).apply();
        }
    }

    @NonNull
    private static Set<Long> getSkippedIds(@NonNull Context context) {
        Set<Long> ids = new HashSet<>();
        for (String id : getPrefs(context).getStringSet(PREF_SKIPPED, Collections.emptySet())) {
            ids.add(Long.parseLong(id));
        }
        return ids;
    }

    /**
     * Episodes still to play in the active playlist or podcast, including the current one.
     * Episodes skipped in this session are left out: playback does not come back to them.
     */
    @NonNull
    public static List<FeedItem> getRemainingEpisodes(@NonNull Context context) {
        Set<Long> skippedIds = getSkippedIds(context);
        List<FeedItem> episodes;
        long podcastId = getActivePodcast(context);
        long playlistId = getActivePlaylist(context);
        if (podcastId != NO_PLAYLIST) {
            episodes = PlaylistCatalog.getInstance().getPodcastEpisodes(podcastId, skippedIds);
        } else if (playlistId != NO_PLAYLIST) {
            episodes = PlaylistCatalog.getInstance().getEpisodes(playlistId, skippedIds);
        } else {
            return new ArrayList<>();
        }
        List<FeedItem> remaining = new ArrayList<>();
        for (FeedItem item : episodes) {
            if (!skippedIds.contains(item.getId())) {
                remaining.add(item);
            }
        }
        return remaining;
    }

    public static long getActivePlaylist(@NonNull Context context) {
        return getPrefs(context).getLong(PREF_ACTIVE_PLAYLIST, NO_PLAYLIST);
    }

    public static boolean onEpisodeStarted(@NonNull Context context, @NonNull FeedItem item) {
        long podcastId = getActivePodcast(context);
        if (podcastId != NO_PLAYLIST) {
            if (item.getFeedId() == podcastId) {
                return true;
            }
            stop(context);
            return false;
        }
        long playlistId = getActivePlaylist(context);
        if (playlistId == NO_PLAYLIST) {
            return false;
        }
        PlaylistCatalog catalog = PlaylistCatalog.getInstance();
        Playlist playlist = catalog.getPlaylist(playlistId);
        List<FeedItem> episodes = playlist != null && playlist.isManual()
                ? catalog.getManualEpisodes(playlistId) : catalog.getEpisodes(playlistId);
        for (FeedItem episode : episodes) {
            if (episode.getId() == item.getId()) {
                return true;
            }
        }
        stop(context);
        return false;
    }

    @Nullable
    public static FeedItem getNextItem(@NonNull Context context, @NonNull FeedItem current, boolean skipped,
                                       boolean ended) {
        long podcastId = getActivePodcast(context);
        if (podcastId != NO_PLAYLIST) {
            return getNextPodcastItem(context, podcastId, current, skipped);
        }
        long playlistId = getActivePlaylist(context);
        if (playlistId == NO_PLAYLIST) {
            return DBReader.getNextInQueue(current);
        }
        if (skipped) {
            skip(context, current.getId());
        }
        Set<Long> skippedIds = getSkippedIds(context);
        PlaylistCatalog catalog = PlaylistCatalog.getInstance();
        Playlist playlist = catalog.getPlaylist(playlistId);
        FeedItem next = playlist != null && playlist.isManual()
                ? getNextManualEpisode(catalog.getManualEpisodes(playlistId),
                        current.getId(), skippedIds, playlist.isKeepPlayed())
                : getNextEpisode(catalog.getEpisodes(playlistId, skippedIds), current.getId(), skippedIds);
        if (next == null && PlaylistPreferences.shouldContinueWithNextPlaylist(context)) {
            next = startNextPlaylist(context, playlistId, current.getId());
            if (next != null) {
                Playlist nextPlaylist = catalog.getPlaylist(getActivePlaylist(context));
                EventBus.getDefault().post(new PlaylistTransitionEvent(
                        nextPlaylist != null ? nextPlaylist.getName() : ""));
            }
        }
        if (next == null) {
            stop(context);
            EventBus.getDefault().post(new PlaylistTransitionEvent(null));
        }
        if (!ended) {
            AutoDownloadManager.getInstance().autodownloadUndownloadedItems(context);
        }
        return next;
    }

    @Nullable
    private static FeedItem getNextPodcastItem(@NonNull Context context, long podcastId,
                                               @NonNull FeedItem current, boolean skipped) {
        if (skipped) {
            skip(context, current.getId());
        }
        Set<Long> skippedIds = getSkippedIds(context);
        FeedItem next = getNextEpisode(PlaylistCatalog.getInstance().getPodcastEpisodes(podcastId, skippedIds),
                current.getId(), skippedIds);
        if (next == null) {
            stop(context);
        }
        return next;
    }

    @Nullable
    private static FeedItem startNextPlaylist(@NonNull Context context, long playlistId, long currentId) {
        List<Long> playlistIds = new ArrayList<>();
        for (Playlist playlist : PlaylistCatalog.getInstance().getPlaylists()) {
            playlistIds.add(playlist.getId());
        }
        for (long nextPlaylistId : getFollowingPlaylistIds(playlistIds, playlistId)) {
            FeedItem first = getNextEpisode(PlaylistCatalog.getInstance().getEpisodes(nextPlaylistId), currentId,
                    Collections.emptySet());
            if (first != null) {
                start(context, nextPlaylistId);
                return first;
            }
        }
        return null;
    }

    @NonNull
    static List<Long> getFollowingPlaylistIds(@NonNull List<Long> playlistIds, long playlistId) {
        int index = playlistIds.indexOf(playlistId);
        if (index < 0) {
            return new ArrayList<>();
        }
        return new ArrayList<>(playlistIds.subList(index + 1, playlistIds.size()));
    }

    @Nullable
    static FeedItem getNextEpisode(@NonNull List<FeedItem> episodes, long currentId, @NonNull Set<Long> skippedIds) {
        for (FeedItem episode : episodes) {
            if (episode.getId() != currentId && !skippedIds.contains(episode.getId())) {
                return episode;
            }
        }
        return null;
    }

    @Nullable
    static FeedItem getNextManualEpisode(@NonNull List<FeedItem> episodes, long currentId,
                                         @NonNull Set<Long> skippedIds, boolean includePlayed) {
        int start = 0;
        for (int i = 0; i < episodes.size(); i++) {
            if (episodes.get(i).getId() == currentId) {
                start = i + 1;
                break;
            }
        }
        for (int i = start; i < episodes.size(); i++) {
            FeedItem episode = episodes.get(i);
            if (episode.getId() != currentId && !skippedIds.contains(episode.getId())
                    && (includePlayed || !episode.isPlayed())) {
                return episode;
            }
        }
        return null;
    }

    private static SharedPreferences getPrefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }
}
