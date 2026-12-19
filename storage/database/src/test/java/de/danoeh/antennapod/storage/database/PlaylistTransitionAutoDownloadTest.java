package de.danoeh.antennapod.storage.database;

import android.content.Context;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.Date;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.playlist.Playlist;
import de.danoeh.antennapod.model.playlist.PlaylistRule;
import de.danoeh.antennapod.net.download.serviceinterface.AutoDownloadManager;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
public class PlaylistTransitionAutoDownloadTest {
    private Context context;
    private CountingAutoDownloadManager autoDownload;
    private Feed feed;

    @Before
    public void setUp() throws Exception {
        context = RuntimeEnvironment.getApplication();
        UserPreferences.init(context);
        PlaybackPreferences.init(context);
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.getPlaylistDbAdapter().deleteAll();
        adapter.close();
        autoDownload = new CountingAutoDownloadManager();
        AutoDownloadManager.setInstance(autoDownload);

        feed = createFeed(3);
        long playlistId = PlaylistWriter.createPlaylist(new Playlist("Morning")).get();
        PlaylistWriter.addRule(new PlaylistRule(playlistId, feed.getId())).get();
        PlaylistPlayback.start(context, playlistId);
    }

    @After
    public void tearDown() {
        PlaylistPlayback.stop(context);
        AutoDownloadManager.setInstance(null);
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void endedEpisodeLeavesAutoDownloadToAntennaPod() {
        PlaylistPlayback.getNextItem(context, feed.getItems().get(0), false, true);
        assertEquals(0, autoDownload.runs);
    }

    @Test
    public void skippedEpisodeRunsAutoDownloadOnce() {
        PlaylistPlayback.getNextItem(context, feed.getItems().get(0), true, false);
        assertEquals(1, autoDownload.runs);
    }

    private Feed createFeed(int numEpisodes) {
        Feed feed = new Feed("url-" + System.nanoTime(), null, "Feed");
        feed.setItems(new ArrayList<>());
        for (int i = 0; i < numEpisodes; i++) {
            FeedItem item = new FeedItem(0, "Episode " + i, "guid-" + i, null,
                    new Date(1_000_000L * (i + 1)), FeedItem.UNPLAYED, feed);
            item.setMedia(new FeedMedia(item, "url-" + i, 2, "audio/mp3"));
            feed.getItems().add(item);
        }
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.close();
        return feed;
    }

    private static class CountingAutoDownloadManager extends AutoDownloadManager {
        int runs = 0;

        @Override
        public Future<?> autodownloadUndownloadedItems(Context context) {
            runs++;
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void performAutoCleanup(Context context) {
        }
    }
}
