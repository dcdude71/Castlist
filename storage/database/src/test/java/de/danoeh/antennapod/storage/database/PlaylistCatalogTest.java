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
import java.util.Set;

import de.danoeh.antennapod.event.FeedEvent;
import de.danoeh.antennapod.event.FeedItemEvent;
import de.danoeh.antennapod.event.FeedListUpdateEvent;
import de.danoeh.antennapod.event.PlaylistEvent;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.playlist.Playlist;
import de.danoeh.antennapod.model.playlist.PlaylistRule;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;
import de.danoeh.antennapod.ui.appstartintent.PlaylistPlayStarter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

@RunWith(RobolectricTestRunner.class)
public class PlaylistCatalogTest {
    private static final long MINUTE = 60_000;

    private PlaylistCatalog catalog;

    @Before
    public void setUp() {
        Context context = RuntimeEnvironment.getApplication();
        UserPreferences.init(context);
        PlaybackPreferences.init(context);
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.getPlaylistDbAdapter().deleteAll();
        adapter.close();
        PlaybackPreferences.writeNoMediaPlaying();
        catalog = PlaylistCatalog.getInstance();
        EventBus.getDefault().post(new PlaylistEvent(PlaylistWriter.ALL_PLAYLISTS));
    }

    @After
    public void tearDown() {
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void smartPlaylistHasTheSameEpisodesAsTheReader() throws Exception {
        Feed feed = createFeed(5);
        long playlistId = smartPlaylist(feed, 3);

        assertEquals(ids(PlaylistReader.getEpisodes(playlistId)), ids(catalog.getEpisodes(playlistId)));
        assertEquals(3, catalog.getEpisodes(playlistId).size());
    }

    @Test
    public void manualPlaylistHasTheSameEpisodesAsTheReader() throws Exception {
        Feed feed = createFeed(4);
        long playlistId = PlaylistWriter.createPlaylist(manual("Manual")).get();
        PlaylistWriter.addEpisodes(playlistId, List.of(feed.getItems().get(2), feed.getItems().get(0))).get();

        assertEquals(List.of(itemId(feed, 2), itemId(feed, 0)), ids(catalog.getEpisodes(playlistId)));
        assertEquals(ids(PlaylistReader.getEpisodes(playlistId)), ids(catalog.getEpisodes(playlistId)));
    }

    @Test
    public void playlistsAreInTabOrder() throws Exception {
        PlaylistWriter.createPlaylist(new Playlist("A")).get();
        PlaylistWriter.createPlaylist(new Playlist("B")).get();

        List<String> names = new ArrayList<>();
        for (Playlist playlist : catalog.getPlaylists()) {
            names.add(playlist.getName());
        }
        assertEquals(List.of("A", "B"), names);
    }

    @Test
    public void resultIsReusedWhileNothingRelevantChanges() throws Exception {
        Feed feed = createFeed(3);
        long playlistId = smartPlaylist(feed, PlaylistRule.ALL_EPISODES);
        assertEquals(3, catalog.getEpisodes(playlistId).size());

        markPlayedWithoutEvent(feed.getItems().get(0));

        assertEquals(3, catalog.getEpisodes(playlistId).size());
        assertEquals(3, catalog.getSummary(playlistId).getEpisodeCount());
    }

    @Test
    public void episodeChangeDiscardsResults() throws Exception {
        Feed feed = createFeed(3);
        long playlistId = smartPlaylist(feed, PlaylistRule.ALL_EPISODES);
        assertEquals(3, catalog.getEpisodes(playlistId).size());

        markPlayedWithoutEvent(feed.getItems().get(0));
        EventBus.getDefault().post(new FeedItemEvent(List.of(feed.getItems().get(0)), true));

        assertEquals(2, catalog.getEpisodes(playlistId).size());
    }

    @Test
    public void playlistEditDiscardsResults() throws Exception {
        Feed feed = createFeed(3);
        long playlistId = smartPlaylist(feed, 1);
        assertEquals(1, catalog.getEpisodes(playlistId).size());

        PlaylistRule rule = PlaylistReader.getRules(playlistId).get(0);
        rule.setEpisodeCount(2);
        PlaylistWriter.updateRule(rule).get();

        assertEquals(2, catalog.getEpisodes(playlistId).size());
    }

    @Test
    public void feedListChangeDiscardsResults() throws Exception {
        Feed feed = createFeed(3);
        long playlistId = smartPlaylist(feed, PlaylistRule.ALL_EPISODES);
        assertEquals(3, catalog.getEpisodes(playlistId).size());

        markPlayedWithoutEvent(feed.getItems().get(0));
        EventBus.getDefault().post(new FeedListUpdateEvent(feed));

        assertEquals(2, catalog.getEpisodes(playlistId).size());
    }

    @Test
    public void feedSettingsChangeDiscardsResults() throws Exception {
        Feed feed = createFeed(3);
        long playlistId = smartPlaylist(feed, PlaylistRule.ALL_EPISODES);
        assertEquals(3, catalog.getEpisodes(playlistId).size());

        markPlayedWithoutEvent(feed.getItems().get(0));
        EventBus.getDefault().post(new FeedEvent(FeedEvent.Action.FILTER_CHANGED, feed.getId()));

        assertEquals(2, catalog.getEpisodes(playlistId).size());
    }

    @Test
    public void allPlaylistsCountsEachEpisodeOnce() throws Exception {
        Feed feed = createFeed(3);
        smartPlaylist(feed, 2);
        smartPlaylist(feed, 3);

        assertEquals(3, catalog.getEpisodes(PlaylistPlayStarter.ALL_PLAYLISTS).size());
        assertEquals(3, catalog.getSummary(PlaylistPlayStarter.ALL_PLAYLISTS).getEpisodeCount());
        assertEquals(30 * MINUTE, catalog.getSummary(PlaylistPlayStarter.ALL_PLAYLISTS).getTimeLeftMillis());
    }

    @Test
    public void summaryCountsPodcastsEpisodesAndTimeLeft() throws Exception {
        Feed first = createFeed(2);
        Feed second = createFeed(1);
        long playlistId = smartPlaylist(first, PlaylistRule.ALL_EPISODES);
        PlaylistWriter.addRule(new PlaylistRule(playlistId, second.getId())).get();

        PlaylistSummary summary = catalog.getSummary(playlistId);
        assertEquals(2, summary.getPodcastCount());
        assertEquals(3, summary.getEpisodeCount());
        assertEquals(30 * MINUTE, summary.getTimeLeftMillis());
    }

    @Test
    public void timeLeftFollowsThePlayingEpisode() throws Exception {
        Feed feed = createFeed(2);
        long playlistId = smartPlaylist(feed, PlaylistRule.ALL_EPISODES);
        assertEquals(20 * MINUTE, catalog.getSummary(playlistId).getTimeLeftMillis());

        FeedMedia playing = feed.getItems().get(0).getMedia();
        PlaybackPreferences.writeMediaPlaying(playing);
        playing.setPosition((int) (4 * MINUTE));
        playing.setLastPlayedTimeHistory(new Date());
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setFeedMediaPlaybackInformation(playing);
        adapter.close();

        assertEquals(16 * MINUTE, catalog.getSummary(playlistId).getTimeLeftMillis());
    }

    @Test
    public void timeLeftKeepsThePositionOfAnEpisodeLeftForAnother() throws Exception {
        Feed feed = createFeed(2);
        long playlistId = smartPlaylist(feed, PlaylistRule.ALL_EPISODES);
        FeedMedia first = feed.getItems().get(0).getMedia();
        PlaybackPreferences.writeMediaPlaying(first);
        assertEquals(20 * MINUTE, catalog.getSummary(playlistId).getTimeLeftMillis());

        savePositionWithoutEvent(first, 4 * MINUTE);
        PlaybackPreferences.writeMediaPlaying(feed.getItems().get(1).getMedia());

        assertEquals(16 * MINUTE, catalog.getSummary(playlistId).getTimeLeftMillis());
    }

    private void savePositionWithoutEvent(FeedMedia media, long position) {
        media.setPosition((int) position);
        media.setLastPlayedTimeHistory(new Date());
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setFeedMediaPlaybackInformation(media);
        adapter.close();
    }

    @Test
    public void editingAReturnedPlaylistDoesNotChangeTheCatalog() throws Exception {
        long playlistId = PlaylistWriter.createPlaylist(new Playlist("Morning")).get();

        catalog.getPlaylist(playlistId).setName("Unsaved");
        catalog.getPlaylists().get(0).setAutoDownload(true);

        assertEquals("Morning", catalog.getPlaylist(playlistId).getName());
        assertFalse(catalog.getPlaylist(playlistId).isAutoDownload());
    }

    @Test
    public void findsAPlaylistById() throws Exception {
        long playlistId = PlaylistWriter.createPlaylist(new Playlist("Morning")).get();

        assertEquals("Morning", catalog.getPlaylist(playlistId).getName());
        assertNull(catalog.getPlaylist(playlistId + 100));
    }

    @Test
    public void skippedEpisodesAreReplacedLikeTheReaderDoes() throws Exception {
        Feed feed = createFeed(4);
        long playlistId = smartPlaylist(feed, 2);
        Set<Long> skipped = Set.of(itemId(feed, 0));

        assertEquals(List.of(itemId(feed, 1), itemId(feed, 2)), ids(catalog.getEpisodes(playlistId, skipped)));
        assertEquals(ids(PlaylistReader.getEpisodes(playlistId, skipped)), ids(catalog.getEpisodes(playlistId, skipped)));
        assertEquals(List.of(itemId(feed, 0), itemId(feed, 1)), ids(catalog.getEpisodes(playlistId)));
    }

    @Test
    public void podcastEpisodesMatchTheReaderAndAreReused() throws Exception {
        Feed feed = createFeed(3);
        Set<Long> skipped = Set.of(itemId(feed, 1));

        assertEquals(ids(PlaylistReader.getPodcastEpisodes(feed.getId(), skipped)),
                ids(catalog.getPodcastEpisodes(feed.getId(), skipped)));
        assertEquals(3, catalog.getPodcastEpisodes(feed.getId(), Collections.emptySet()).size());

        markPlayedWithoutEvent(feed.getItems().get(0));
        assertEquals(3, catalog.getPodcastEpisodes(feed.getId(), Collections.emptySet()).size());

        EventBus.getDefault().post(new FeedItemEvent(List.of(feed.getItems().get(0)), true));
        assertEquals(2, catalog.getPodcastEpisodes(feed.getId(), Collections.emptySet()).size());
    }

    @Test
    public void manualEpisodesIncludePlayedOnesInOrder() throws Exception {
        Feed feed = createFeed(3);
        long playlistId = PlaylistWriter.createPlaylist(manual("Manual")).get();
        PlaylistWriter.addEpisodes(playlistId, List.of(feed.getItems().get(2), feed.getItems().get(0))).get();
        markPlayedWithoutEvent(feed.getItems().get(2));
        EventBus.getDefault().post(new FeedItemEvent(List.of(feed.getItems().get(2)), true));

        assertEquals(List.of(itemId(feed, 2), itemId(feed, 0)), ids(catalog.getManualEpisodes(playlistId)));
        assertEquals(List.of(itemId(feed, 0)), ids(catalog.getEpisodes(playlistId)));
    }

    private long smartPlaylist(Feed feed, int episodeCount) throws Exception {
        long playlistId = PlaylistWriter.createPlaylist(new Playlist("Smart " + System.nanoTime())).get();
        PlaylistRule rule = new PlaylistRule(playlistId, feed.getId());
        rule.setEpisodeCount(episodeCount);
        rule.setPickFrom(PlaylistRule.PickFrom.OLDEST);
        PlaylistWriter.addRule(rule).get();
        return playlistId;
    }

    private static Playlist manual(String name) {
        Playlist playlist = new Playlist(name);
        playlist.setManual(true);
        return playlist;
    }

    private Feed createFeed(int numEpisodes) {
        Feed feed = new Feed("url-" + System.nanoTime(), null, "Feed");
        feed.setItems(new ArrayList<>());
        for (int i = 0; i < numEpisodes; i++) {
            FeedItem item = new FeedItem(0, "Episode " + i, "guid-" + System.nanoTime(), null,
                    new Date(1_000_000L * (i + 1)), FeedItem.UNPLAYED, feed);
            FeedMedia media = new FeedMedia(item, "url-" + System.nanoTime(), 2, "audio/mp3");
            media.setDuration((int) (10 * MINUTE));
            item.setMedia(media);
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

    private static long itemId(Feed feed, int index) {
        return feed.getItems().get(index).getId();
    }

    private static List<Long> ids(List<FeedItem> items) {
        List<Long> ids = new ArrayList<>();
        for (FeedItem item : items) {
            ids.add(item.getId());
        }
        return ids;
    }
}
