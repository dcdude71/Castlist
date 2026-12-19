package de.danoeh.antennapod.ui.screen.playlist;

import android.app.Application;
import android.content.Context;

import org.greenrobot.eventbus.EventBus;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import de.danoeh.antennapod.event.FeedItemEvent;
import de.danoeh.antennapod.event.PlaylistEvent;
import de.danoeh.antennapod.model.feed.Feed;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.feed.FeedMedia;
import de.danoeh.antennapod.model.playlist.Playlist;
import de.danoeh.antennapod.model.playlist.PlaylistRule;
import de.danoeh.antennapod.storage.database.DBWriter;
import de.danoeh.antennapod.storage.database.PlaylistWriter;
import de.danoeh.antennapod.storage.database.PodDBAdapter;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.storage.preferences.UserPreferences;

import static org.junit.Assert.assertEquals;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class)
public class PlaylistChangeDispatcherTest {
    private Context context;
    private CountingListener listener;
    private Feed feed;
    private long playlistId;

    @Before
    public void setUp() throws Exception {
        context = RuntimeEnvironment.getApplication();
        UserPreferences.init(context);
        PlaybackPreferences.init(context);
        PodDBAdapter.init(context);
        PodDBAdapter.deleteDatabase();
        context.getSharedPreferences(PlaylistChangeDispatcher.PREF_NAME, Context.MODE_PRIVATE).edit().clear().commit();
        feed = createFeed(3);
        playlistId = PlaylistWriter.createPlaylist(new Playlist("Morning")).get();
        PlaylistWriter.addRule(new PlaylistRule(playlistId, feed.getId())).get();
        EventBus.getDefault().post(new PlaylistEvent(playlistId));
        listener = new CountingListener();
    }

    @After
    public void tearDown() {
        PodDBAdapter.tearDownTests();
    }

    @Test
    public void firstStartBuildsShortcutsAndSecondStartDoesNot() {
        new PlaylistChangeDispatcher(context, listener).check();
        assertEquals(1, listener.playlistChanges);

        CountingListener restarted = new CountingListener();
        new PlaylistChangeDispatcher(context, restarted).check();
        assertEquals(0, restarted.playlistChanges);
        assertEquals(0, restarted.summaryChanges);
    }

    @Test
    public void changeThatLeavesSummariesTheSameRefreshesNothing() {
        PlaylistChangeDispatcher dispatcher = started();

        EventBus.getDefault().post(new FeedItemEvent(Collections.emptyList(), false));
        dispatcher.check();

        assertEquals(0, listener.playlistChanges);
        assertEquals(0, listener.summaryChanges);
    }

    @Test
    public void playedEpisodeRefreshesSummariesButNotShortcuts() throws Exception {
        PlaylistChangeDispatcher dispatcher = started();

        DBWriter.markItemsPlayed(FeedItem.PLAYED, true, List.of(feed.getItems().get(0))).get();
        dispatcher.check();

        assertEquals(0, listener.playlistChanges);
        assertEquals(1, listener.summaryChanges);
    }

    @Test
    public void renamedPlaylistRefreshesShortcutsOnly() throws Exception {
        PlaylistChangeDispatcher dispatcher = started();

        Playlist playlist = new Playlist(playlistId, "Evening", false, true, 0);
        PlaylistWriter.updatePlaylist(playlist).get();
        dispatcher.check();

        assertEquals(1, listener.playlistChanges);
        assertEquals(0, listener.summaryChanges);
    }

    @Test
    public void summariesAreNotComputedWhenNothingShowsThem() throws Exception {
        PlaylistChangeDispatcher dispatcher = started();
        listener.wantsSummaries = false;

        DBWriter.markItemsPlayed(FeedItem.PLAYED, true, List.of(feed.getItems().get(0))).get();
        dispatcher.check();
        assertEquals(0, listener.summaryChanges);

        listener.wantsSummaries = true;
        dispatcher.check();
        assertEquals(1, listener.summaryChanges);
    }

    @Test
    public void reorderedEpisodesRefreshSummaries() throws Exception {
        Playlist manual = new Playlist("Manual");
        manual.setManual(true);
        long manualId = PlaylistWriter.createPlaylist(manual).get();
        PlaylistWriter.addEpisodes(manualId, List.of(feed.getItems().get(0), feed.getItems().get(1))).get();
        PlaylistChangeDispatcher dispatcher = started();

        PlaylistWriter.setEpisodeOrder(manualId, List.of(feed.getItems().get(1), feed.getItems().get(0))).get();
        dispatcher.check();

        assertEquals(0, listener.playlistChanges);
        assertEquals(1, listener.summaryChanges);
    }

    private PlaylistChangeDispatcher started() {
        PlaylistChangeDispatcher dispatcher = new PlaylistChangeDispatcher(context, listener);
        dispatcher.check();
        listener.playlistChanges = 0;
        listener.summaryChanges = 0;
        return dispatcher;
    }

    private Feed createFeed(int numEpisodes) {
        Feed feed = new Feed("url-" + System.nanoTime(), null, "Feed");
        feed.setItems(new ArrayList<>());
        for (int i = 0; i < numEpisodes; i++) {
            FeedItem item = new FeedItem(0, "Episode " + i, "guid-" + System.nanoTime(), null,
                    new Date(1_000_000L * (i + 1)), FeedItem.UNPLAYED, feed);
            FeedMedia media = new FeedMedia(item, "url-" + System.nanoTime(), 2, "audio/mp3");
            media.setDuration(600_000);
            item.setMedia(media);
            feed.getItems().add(item);
        }
        PodDBAdapter adapter = PodDBAdapter.getInstance();
        adapter.open();
        adapter.setCompleteFeed(feed);
        adapter.close();
        return feed;
    }

    private static class CountingListener implements PlaylistChangeDispatcher.Listener {
        int playlistChanges = 0;
        int summaryChanges = 0;
        boolean wantsSummaries = true;

        @Override
        public void onPlaylistsChanged() {
            playlistChanges++;
        }

        @Override
        public void onSummariesChanged() {
            summaryChanges++;
        }

        @Override
        public boolean wantsSummaries() {
            return wantsSummaries;
        }
    }
}
