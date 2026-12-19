package de.danoeh.antennapod.net.sync.wearinterface;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

@RunWith(RobolectricTestRunner.class)
public class CastlistWearSyncManifestTest {

    @Test
    public void sameContentAtAnotherTimeIsUnchanged() {
        assertEquals(manifest(1_000, 60_000).contentKey(), manifest(2_000, 60_000).contentKey());
    }

    @Test
    public void newEpisodePositionIsAChange() {
        assertNotEquals(manifest(1_000, 60_000).contentKey(), manifest(1_000, 90_000).contentKey());
    }

    @Test
    public void turningSyncOffIsAChange() {
        CastlistWearSync.Manifest off = manifest(1_000, 60_000);
        off.enabled = false;
        assertNotEquals(manifest(1_000, 60_000).contentKey(), off.contentKey());
    }

    private static CastlistWearSync.Manifest manifest(long createdAt, long position) {
        CastlistWearSync.Manifest manifest = new CastlistWearSync.Manifest();
        manifest.enabled = true;
        manifest.createdAt = createdAt;
        CastlistWearSync.Episode episode = new CastlistWearSync.Episode();
        episode.id = 7;
        episode.title = "Episode 7";
        episode.positionMillis = position;
        manifest.episodes.add(episode);
        CastlistWearSync.PlaylistEntry playlist = new CastlistWearSync.PlaylistEntry();
        playlist.id = 3;
        playlist.name = "Morning";
        playlist.episodeIds.add(7L);
        manifest.playlists.add(playlist);
        return manifest;
    }
}
