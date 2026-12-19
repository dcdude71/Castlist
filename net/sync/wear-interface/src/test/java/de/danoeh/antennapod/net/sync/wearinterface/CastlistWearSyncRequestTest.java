package de.danoeh.antennapod.net.sync.wearinterface;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CastlistWearSyncRequestTest {
    private static final String KEY = "manifest-a";
    private static final long PUBLISHED_AT = 5_000;

    @Test
    public void requestCarriesTheWatchManifestTime() {
        assertEquals(Long.valueOf(PUBLISHED_AT),
                CastlistWearSync.parseRequest(CastlistWearSync.requestPath(PUBLISHED_AT)));
    }

    @Test
    public void requestFromAnOlderWatchSaysNothing() {
        assertEquals(Long.valueOf(CastlistWearSync.WATCH_DID_NOT_SAY),
                CastlistWearSync.parseRequest(CastlistWearSync.REQUEST));
    }

    @Test
    public void otherPathsAreNotRequests() {
        assertNull(CastlistWearSync.parseRequest(CastlistWearSync.WANT_PREFIX + 7));
    }

    @Test
    public void unchangedContentIsNotPublishedAgain() {
        assertFalse(CastlistWearSync.needsPublish(KEY, KEY, PUBLISHED_AT, CastlistWearSync.NOT_A_REQUEST));
    }

    @Test
    public void watchHoldingTheLastManifestNeedsNothing() {
        assertFalse(CastlistWearSync.needsPublish(KEY, KEY, PUBLISHED_AT, PUBLISHED_AT));
    }

    @Test
    public void resetOrNewWatchGetsTheManifestAgain() {
        assertTrue(CastlistWearSync.needsPublish(KEY, KEY, PUBLISHED_AT, 0));
    }

    @Test
    public void olderWatchAlwaysGetsTheManifest() {
        assertTrue(CastlistWearSync.needsPublish(KEY, KEY, PUBLISHED_AT, CastlistWearSync.WATCH_DID_NOT_SAY));
    }

    @Test
    public void changedContentIsPublished() {
        assertTrue(CastlistWearSync.needsPublish("manifest-b", KEY, PUBLISHED_AT, PUBLISHED_AT));
    }
}
