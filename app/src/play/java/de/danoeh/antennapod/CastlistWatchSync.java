package de.danoeh.antennapod;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import com.google.android.gms.tasks.Tasks;
import com.google.android.gms.wearable.ChannelClient;
import com.google.android.gms.wearable.DataItem;
import com.google.android.gms.wearable.DataItemBuffer;
import com.google.android.gms.wearable.DataMapItem;
import com.google.android.gms.wearable.PutDataMapRequest;
import com.google.android.gms.wearable.Wearable;

import java.io.File;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.model.playlist.Playlist;
import de.danoeh.antennapod.net.sync.wearinterface.CastlistWearPlaylists;
import de.danoeh.antennapod.net.sync.wearinterface.CastlistWearSync;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.database.FeedSkipForward;
import de.danoeh.antennapod.storage.database.PlaylistCatalog;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.storage.preferences.WatchSyncPreferences;
import de.danoeh.antennapod.ui.episodes.PlaybackSpeedUtils;

/**
 * Phone side of playlists on the watch (see {@link CastlistWearSync}). Call off the main thread.
 */
final class CastlistWatchSync {
    private static final String TAG = "CastlistWatchSync";
    private static final String PREF_SYNC_NOW_TOKEN = "watchSyncNowToken";
    private static final String PREF_APPLIED_UNTIL = "watchSyncAppliedUntil";
    private static final String PREF_PUBLISHED_KEY = "watchSyncPublishedManifest";
    private static final String PREF_PUBLISHED_CREATED_AT = "watchSyncPublishedManifestCreatedAt";
    /** Used when the feed gives no size: 128 kbit/s. */
    private static final long ESTIMATED_BYTES_PER_SECOND = 16_000;
    private static final long TIMEOUT_SECONDS = 30;

    private CastlistWatchSync() {
    }

    /** Handles the watch's sync messages; returns false for other paths. */
    static boolean handleMessage(@NonNull Context context, @NonNull String path, @NonNull String sourceNodeId) {
        if (!path.startsWith(CastlistWearSync.PREFIX)) {
            return false;
        }
        Context appContext = context.getApplicationContext();
        Long watchManifestCreatedAt = CastlistWearSync.parseRequest(path);
        if (watchManifestCreatedAt != null) {
            applyLatestState(appContext);
            if (!publishManifest(appContext, false, watchManifestCreatedAt)) {
                sendUnchanged(appContext, sourceNodeId);
            }
            return true;
        }
        Long wanted = CastlistWearSync.parseId(path, CastlistWearSync.WANT_PREFIX);
        if (wanted != null) {
            sendFile(appContext, sourceNodeId, wanted);
        }
        return true;
    }

    static void publishManifest(@NonNull Context context, boolean syncNow) {
        publishManifest(context, syncNow, CastlistWearSync.NOT_A_REQUEST);
    }

    private static boolean publishManifest(@NonNull Context context, boolean syncNow, long watchManifestCreatedAt) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        long token = prefs.getLong(PREF_SYNC_NOW_TOKEN, 0);
        if (syncNow) {
            token = System.currentTimeMillis();
            prefs.edit().putLong(PREF_SYNC_NOW_TOKEN, token).apply();
        }
        CastlistWearSync.Manifest manifest = buildManifest(context, token);
        String key = manifest.contentKey();
        if (!CastlistWearSync.needsPublish(key, prefs.getString(PREF_PUBLISHED_KEY, null),
                prefs.getLong(PREF_PUBLISHED_CREATED_AT, 0), watchManifestCreatedAt)) {
            Log.d(TAG, "Manifest unchanged, not publishing");
            return false;
        }
        PutDataMapRequest request = PutDataMapRequest.create(CastlistWearSync.MANIFEST);
        request.getDataMap().putString(CastlistWearSync.KEY_JSON, manifest.toJson());
        request.setUrgent();
        try {
            Tasks.await(Wearable.getDataClient(context).putDataItem(request.asPutDataRequest()),
                    TIMEOUT_SECONDS, TimeUnit.SECONDS);
            prefs.edit().putString(PREF_PUBLISHED_KEY, key)
                    .putLong(PREF_PUBLISHED_CREATED_AT, manifest.createdAt).apply();
            Log.d(TAG, "Published manifest: " + manifest.episodes.size() + " episodes, enabled "
                    + manifest.enabled);
        } catch (Exception e) {
            Log.e(TAG, "Failed to publish manifest", e);
        }
        return true;
    }

    private static void sendUnchanged(@NonNull Context context, @NonNull String nodeId) {
        try {
            Tasks.await(Wearable.getMessageClient(context).sendMessage(nodeId, CastlistWearSync.UNCHANGED, null),
                    TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            Log.e(TAG, "Failed to tell the watch the manifest is unchanged", e);
        }
    }

    @NonNull
    static CastlistWearSync.Manifest buildManifest(@NonNull Context context, long syncNowToken) {
        CastlistWearSync.Manifest manifest = new CastlistWearSync.Manifest();
        manifest.createdAt = System.currentTimeMillis();
        manifest.enabled = WatchSyncPreferences.isEnabled(context);
        if (!manifest.enabled) {
            return manifest;
        }
        manifest.syncNowToken = syncNowToken;
        manifest.wifiDownload = WatchSyncPreferences.isWifiDownloadAllowed(context);
        manifest.limitBytes = WatchSyncPreferences.getStorageLimitBytes(context);
        manifest.rewindSeconds = UserPreferences.getRewindSecs();
        int perPlaylist = WatchSyncPreferences.getEpisodesPerPlaylist(context);
        long budget = manifest.limitBytes;
        Set<Long> chosen = new HashSet<>();
        for (Playlist playlist : PlaylistCatalog.getInstance().getPlaylists()) {
            if (!playlist.isSyncToWatch()) {
                continue;
            }
            CastlistWearSync.PlaylistEntry entry = new CastlistWearSync.PlaylistEntry();
            entry.id = playlist.getId();
            entry.name = playlist.getName();
            entry.kind = playlist.isManual() ? CastlistWearPlaylists.KIND_MANUAL : CastlistWearPlaylists.KIND_SMART;
            int considered = 0;
            for (FeedItem item : PlaylistCatalog.getInstance().getEpisodes(playlist.getId())) {
                if (considered >= perPlaylist) {
                    break;
                }
                FeedMedia media = item.getMedia();
                if (media == null) {
                    continue;
                }
                considered++;
                if (chosen.contains(item.getId())) {
                    entry.episodeIds.add(item.getId());
                    continue;
                }
                long size = sizeOf(media);
                if (size > budget) {
                    entry.didNotFit++;
                    continue;
                }
                budget -= size;
                chosen.add(item.getId());
                entry.episodeIds.add(item.getId());
                manifest.episodes.add(toEpisode(item, media, size));
            }
            manifest.playlists.add(entry);
        }
        return manifest;
    }

    @NonNull
    private static CastlistWearSync.Episode toEpisode(FeedItem item, FeedMedia media, long size) {
        CastlistWearSync.Episode episode = new CastlistWearSync.Episode();
        episode.id = item.getId();
        episode.podcast = item.getFeed() != null && item.getFeed().getTitle() != null ? item.getFeed().getTitle() : "";
        episode.title = item.getTitle() != null ? item.getTitle() : "";
        episode.durationMillis = media.getDuration();
        episode.positionMillis = media.getPosition();
        Date lastPlayed = media.getLastPlayedTimeHistory();
        episode.positionTime = lastPlayed != null ? lastPlayed.getTime() : 0;
        episode.sizeBytes = size;
        episode.url = media.getDownloadUrl() != null ? media.getDownloadUrl() : "";
        episode.mimeType = media.getMimeType() != null ? media.getMimeType() : "";
        episode.onPhone = localFile(media) != null;
        FeedPreferences preferences = item.getFeed() != null ? item.getFeed().getPreferences() : null;
        episode.needsLogin = preferences != null && !TextUtils.isEmpty(preferences.getUsername());
        episode.skipForwardSeconds = FeedSkipForward.getEffectiveSeconds(media);
        episode.speed = PlaybackSpeedUtils.getCurrentPlaybackSpeed(media);
        return episode;
    }

    private static long sizeOf(@NonNull FeedMedia media) {
        File file = localFile(media);
        if (file != null) {
            return file.length();
        }
        if (media.getSize() > 0) {
            return media.getSize();
        }
        return Math.max(1, media.getDuration() / 1000) * ESTIMATED_BYTES_PER_SECOND;
    }

    @Nullable
    private static File localFile(@NonNull FeedMedia media) {
        if (!media.isDownloaded() || media.getLocalFileUrl() == null) {
            return null;
        }
        File file = new File(media.getLocalFileUrl());
        return file.exists() ? file : null;
    }

    private static void sendFile(@NonNull Context context, @NonNull String nodeId, long itemId) {
        FeedItem item = DBReader.getFeedItem(itemId);
        File file = item != null && item.getMedia() != null ? localFile(item.getMedia()) : null;
        try {
            if (file == null) {
                Log.d(TAG, "No file on the phone for " + itemId);
                Tasks.await(Wearable.getMessageClient(context).sendMessage(nodeId,
                        CastlistWearSync.UNAVAILABLE_PREFIX + itemId, null), TIMEOUT_SECONDS, TimeUnit.SECONDS);
                return;
            }
            ChannelClient channels = Wearable.getChannelClient(context);
            ChannelClient.Channel channel = Tasks.await(channels.openChannel(nodeId,
                    CastlistWearSync.FILE_PREFIX + itemId), TIMEOUT_SECONDS, TimeUnit.SECONDS);
            Tasks.await(channels.sendFile(channel, Uri.fromFile(file)), TIMEOUT_SECONDS, TimeUnit.SECONDS);
            Log.d(TAG, "Sending " + file.length() + " bytes for " + itemId);
        } catch (Exception e) {
            Log.e(TAG, "Failed to send episode " + itemId, e);
        }
    }

    /** Reads the watch's last report, so positions are up to date before the manifest is built. */
    private static void applyLatestState(@NonNull Context context) {
        try {
            DataItemBuffer buffer = Tasks.await(Wearable.getDataClient(context).getDataItems(
                    new Uri.Builder().scheme("wear").path(CastlistWearSync.STATE).build()),
                    TIMEOUT_SECONDS, TimeUnit.SECONDS);
            try {
                for (DataItem dataItem : buffer) {
                    applyState(context, dataItem);
                }
            } finally {
                buffer.release();
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to read watch state", e);
        }
    }

    static void applyState(@NonNull Context context, @NonNull DataItem dataItem) {
        if (!CastlistWearSync.STATE.equals(dataItem.getUri().getPath())) {
            return;
        }
        CastlistWearSync.State state = CastlistWearSync.State.fromJson(
                DataMapItem.fromDataItem(dataItem).getDataMap().getString(CastlistWearSync.KEY_JSON));
        applyState(context, state);
    }

    static synchronized void applyState(@NonNull Context context, @NonNull CastlistWearSync.State state) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        long appliedUntil = prefs.getLong(PREF_APPLIED_UNTIL, 0);
        long newest = appliedUntil;
        for (CastlistWearSync.Progress progress : state.progress) {
            if (progress.time <= appliedUntil) {
                continue;
            }
            newest = Math.max(newest, progress.time);
            FeedItem item = DBReader.getFeedItem(progress.id);
            if (item == null || item.getMedia() == null) {
                continue;
            }
            FeedMedia media = item.getMedia();
            if (media.getId() == PlaybackPreferences.getCurrentlyPlayingFeedMediaId()
                    && PlaybackPreferences.getCurrentPlayerStatus() == PlaybackPreferences.PLAYER_STATUS_PLAYING) {
                continue;
            }
            if (progress.played) {
                if (!item.isPlayed()) {
                    DBWriter.markItemsPlayed(FeedItem.PLAYED, true, Collections.singletonList(item));
                    Log.d(TAG, "Played on the watch: " + progress.id);
                }
                continue;
            }
            Date lastPlayed = media.getLastPlayedTimeHistory();
            if (lastPlayed == null || progress.time > lastPlayed.getTime()) {
                media.setPosition((int) progress.positionMillis);
                media.setLastPlayedTimeHistory(new Date(progress.time));
                DBWriter.setFeedMediaPlaybackInformation(media);
                Log.d(TAG, "Position from the watch: " + progress.id + " at " + progress.positionMillis);
            }
        }
        prefs.edit()
                .putLong(PREF_APPLIED_UNTIL, newest)
                .putLong(WatchSyncPreferences.PREF_STATUS_LAST_SYNC, state.lastSync)
                .putLong(WatchSyncPreferences.PREF_STATUS_USED_BYTES, state.usedBytes)
                .putInt(WatchSyncPreferences.PREF_STATUS_EPISODES, state.held.size())
                .apply();
    }
}
