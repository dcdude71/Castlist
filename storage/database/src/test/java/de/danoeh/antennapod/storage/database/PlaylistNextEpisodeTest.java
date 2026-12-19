package de.danoeh.antennapod.storage.database;

import android.content.Context;

import org.greenrobot.eventbus.EventBus;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Future;

import de.danoeh.antennapod.event.PlaylistEvent;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.playlist.Playlist;
import de.danoeh.antennapod.model.playlist.PlaylistRule;
import de.danoeh.antennapod.net.download.serviceinterface.AutoDownloadManager;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class PlaylistNextEpisodeTest {
    private Context context;
    private Feed feed;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        UserPreferences.init(context);
        PlaybackPreferences.init(context);
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.getPlaylistDbAdapter().deleteAll();
        adapter.close();
        AutoDownloadManager.setInstance(new NoAutoDownload());
        EventBus.getDefault().post(new PlaylistEvent(PlaylistWriter.ALL_PLAYLISTS));
        feed = createFeed(4);
    }

    @After
    public void tearDown() {
        PlaylistPlayback.stop(context);
        AutoDownloadManager.setInstance(null);
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void endedEpisodeIsFollowedByTheNextOldest() throws Exception {
        PlaylistPlayback.start(context, smartPlaylist());

        assertEquals(item(1).getId(), PlaylistPlayback.getNextItem(context, item(0), false, true).getId());
    }

    @Test
    public void skippedEpisodeStaysOutForTheSession() throws Exception {
        PlaylistPlayback.start(context, smartPlaylist());

        assertEquals(item(1).getId(), PlaylistPlayback.getNextItem(context, item(0), true, false).getId());
        assertEquals(List.of(item(1).getId(), item(2).getId(), item(3).getId()),
                ids(PlaylistPlayback.getRemainingEpisodes(context)));
    }

    @Test
    public void nextEpisodeComesFromTheCatalogWithoutRecomputing() throws Exception {
        long playlistId = smartPlaylist();
        PlaylistPlayback.start(context, playlistId);
        PlaylistCatalog.getInstance().getEpisodes(playlistId);

        markPlayedWithoutEvent(item(1));

        assertEquals(item(1).getId(), PlaylistPlayback.getNextItem(context, item(0), false, true).getId());
    }

    @Test
    public void manualPlaylistFollowsItsOwnOrder() throws Exception {
        Playlist manual = new Playlist("Manual");
        manual.setManual(true);
        long playlistId = PlaylistWriter.createPlaylist(manual).get();
        PlaylistWriter.addEpisodes(playlistId, List.of(item(3), item(0))).get();
        PlaylistPlayback.start(context, playlistId);

        assertEquals(item(0).getId(), PlaylistPlayback.getNextItem(context, item(3), false, true).getId());
        assertTrue(PlaylistPlayback.isPlayingFromPlaylist(context, item(3)));
    }

    @Test
    public void episodeOutsideThePlaylistEndsTheSession() throws Exception {
        long playlistId = PlaylistWriter.createPlaylist(new Playlist("One")).get();
        PlaylistRule rule = new PlaylistRule(playlistId, feed.getId());
        rule.setEpisodeCount(1);
        rule.setPickFrom(PlaylistRule.PickFrom.OLDEST);
        PlaylistWriter.addRule(rule).get();
        PlaylistPlayback.start(context, playlistId);

        assertTrue(PlaylistPlayback.isPlayingFromPlaylist(context, item(0)));
        assertFalse(PlaylistPlayback.isPlayingFromPlaylist(context, item(2)));
        assertEquals(PlaylistPlayback.NO_PLAYLIST, PlaylistPlayback.getActivePlaylist(context));
    }

    private long smartPlaylist() throws Exception {
        long playlistId = PlaylistWriter.createPlaylist(new Playlist("Smart")).get();
        PlaylistRule rule = new PlaylistRule(playlistId, feed.getId());
        rule.setPickFrom(PlaylistRule.PickFrom.OLDEST);
        PlaylistWriter.addRule(rule).get();
        return playlistId;
    }

    private FeedItem item(int index) {
        return feed.getItems().get(index);
    }

    private Feed createFeed(int numEpisodes) {
        Feed feed = new Feed("url-" + System.nanoTime(), null, "Feed");
        feed.setItems(new ArrayList<>());
        for (int i = 0; i < numEpisodes; i++) {
            FeedItem item = new FeedItem(0, "Episode " + i, "guid-" + System.nanoTime(), null,
                    new Date(1_000_000L * (i + 1)), FeedItem.UNPLAYED, feed);
            item.setMedia(new FeedMedia(item, "url-" + System.nanoTime(), 2, "audio/mp3"));
            feed.getItems().add(item);
        }
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.close();
        return feed;
    }

    private void markPlayedWithoutEvent(FeedItem item) {
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setFeedItemsRead(FeedItem.PLAYED, false, Collections.singletonList(item));
        adapter.close();
    }

    private static List<Long> ids(List<FeedItem> items) {
        List<Long> ids = new ArrayList<>();
        for (FeedItem item : items) {
            ids.add(item.getId());
        }
        return ids;
    }

    private static class NoAutoDownload extends AutoDownloadManager {
        @Override
        public Future<?> autodownloadUndownloadedItems(Context context) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void performAutoCleanup(Context context) {
        }
    }
}
