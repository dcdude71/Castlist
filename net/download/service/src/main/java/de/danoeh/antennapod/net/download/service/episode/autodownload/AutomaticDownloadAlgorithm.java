package de.danoeh.antennapod.net.download.service.episode.autodownload;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.util.Log;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedItemFilter;
import de.danoeh.antennapod.model.feed.FeedPreferences;
import de.danoeh.antennapod.net.download.serviceinterface.DownloadServiceInterface;
import de.danoeh.antennapod.storage.database.DBReader;
import de.danoeh.antennapod.storage.database.EpisodeFilters;
import de.danoeh.antennapod.storage.database.PlaylistCatalog;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.net.common.NetworkUtils;

/**
 * Implements the automatic download algorithm used by AntennaPod. This class assumes that
 * the client uses the {@link EpisodeCleanupAlgorithm}.
 */
public class AutomaticDownloadAlgorithm {
    private static final String TAG = "DownloadAlgorithm";

    /**
     * Looks for undownloaded episodes in the queue or list of new items and request a download if
     * 1. Network is available
     * 2. The device is charging or the user allows auto download on battery
     * 3. There is free space in the episode cache
     * This method is executed on an internal single thread executor.
     *
     * @param context  Used for accessing the DB.
     * @return A Runnable that will be submitted to an ExecutorService.
     */
    public Runnable autoDownloadUndownloadedItems(final Context context) {
        return () -> {

            // true if we should auto download based on network status
            boolean networkShouldAutoDl = NetworkUtils.isAutoDownloadAllowed();

            // true if we should auto download based on power status
            boolean powerShouldAutoDl = deviceCharging(context) || UserPreferences.isEnableAutodownloadOnBattery();

            // we should only auto download if both network AND power are happy
            if (networkShouldAutoDl && powerShouldAutoDl) {

                Log.d(TAG, "Performing auto-dl of undownloaded episodes");

                boolean globalAutoDownloadEnabled = UserPreferences.isEnableAutodownloadGlobal();
                boolean autoDownloadQueueEnabled = UserPreferences.isEnableAutodownloadQueue();
                final List<FeedItem> newItems = DBReader.getAutoDownloadCandidates(
                        globalAutoDownloadEnabled, autoDownloadQueueEnabled);
                final List<FeedItem> playlistEpisodes = PlaylistCatalog.getInstance().getAutoDownloadEpisodes();
                final Set<Long> playlistEpisodeIds = new HashSet<>();
                for (FeedItem episode : playlistEpisodes) {
                    playlistEpisodeIds.add(episode.getId());
                }
                final List<FeedItem> candidates = new ArrayList<>();

                for (FeedItem newItem : newItems) {
                    FeedPreferences feedPrefs = newItem.getFeed().getPreferences();
                    boolean shouldAdd = (autoDownloadQueueEnabled && newItem.isTagged(FeedItem.TAG_QUEUE))
                            || (feedPrefs.isAutoDownload(globalAutoDownloadEnabled)
                            && EpisodeFilters.shouldAutoDownload(newItem));
                    if (shouldAdd && !playlistEpisodeIds.contains(newItem.getId())) {
                        candidates.add(newItem);
                    }
                }

                // filter items that are not auto downloadable
                removeNotAutoDownloadable(candidates);
                removeNotPlaylistDownloadable(playlistEpisodes, PlaylistCatalog.getInstance().getDismissedEpisodeIds());
                for (FeedItem episode : playlistEpisodes) {
                    DownloadServiceInterface.get().downloadWithoutEnqueue(context, episode);
                }

                int autoDownloadableEpisodes = candidates.size();
                int downloadedEpisodes = DBReader.getTotalEpisodeCount(new FeedItemFilter(FeedItemFilter.DOWNLOADED));
                downloadedEpisodes -= PlaylistCatalog.getInstance().getDownloadedEpisodeCountInPlaylists();
                downloadedEpisodes += DownloadServiceInterface.get().getNumberOfActiveDownloads(context);
                int deletedEpisodes = EpisodeCleanupAlgorithmFactory.build()
                        .makeRoomForEpisodes(context, autoDownloadableEpisodes);
                boolean cacheIsUnlimited =
                        UserPreferences.getEpisodeCacheSize() == UserPreferences.EPISODE_CACHE_SIZE_UNLIMITED;
                int episodeCacheSize = UserPreferences.getEpisodeCacheSize();

                int episodeSpaceLeft;
                if (cacheIsUnlimited || episodeCacheSize >= downloadedEpisodes + autoDownloadableEpisodes) {
                    episodeSpaceLeft = autoDownloadableEpisodes;
                } else {
                    episodeSpaceLeft = episodeCacheSize - (downloadedEpisodes - deletedEpisodes);
                }
                episodeSpaceLeft = Math.max(0, Math.min(episodeSpaceLeft, autoDownloadableEpisodes));

                List<FeedItem> itemsToDownload = candidates.subList(0, episodeSpaceLeft);
                if (!itemsToDownload.isEmpty()) {
                    Log.d(TAG, "Enqueueing " + itemsToDownload.size() + " items for download");

                    for (FeedItem episode : itemsToDownload) {
                        DownloadServiceInterface.get().download(context, episode);
                    }
                }
            }
        };
    }

    private static void removeNotAutoDownloadable(List<FeedItem> items) {
        Iterator<FeedItem> it = items.iterator();
        while (it.hasNext()) {
            FeedItem item = it.next();
            if (!item.isAutoDownloadEnabled()
                    || item.isDownloaded()
                    || !item.hasMedia()
                    || item.getFeed().isLocalFeed()) {
                it.remove();
            }
        }
    }

    private static void removeNotPlaylistDownloadable(List<FeedItem> items, Set<Long> dismissedIds) {
        Iterator<FeedItem> it = items.iterator();
        while (it.hasNext()) {
            FeedItem item = it.next();
            if (dismissedIds.contains(item.getId())
                    || item.isDownloaded()
                    || !item.hasMedia()
                    || item.getFeed().isLocalFeed()) {
                it.remove();
            }
        }
    }

    /**
     * @return true if the device is charging
     */
    public static boolean deviceCharging(Context context) {
        // from http://developer.android.com/training/monitoring-device-state/battery-monitoring.html
        IntentFilter intentFilter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        Intent batteryStatus = context.registerReceiver(null, intentFilter);

        int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        return (status == BatteryManager.BATTERY_STATUS_CHARGING
                || status == BatteryManager.BATTERY_STATUS_FULL);

    }
}
