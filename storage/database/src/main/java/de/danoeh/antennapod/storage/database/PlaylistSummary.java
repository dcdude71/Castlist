package de.danoeh.antennapod.storage.database;

import androidx.annotation.NonNull;

import java.util.Collections;
import java.util.Set;

public final class PlaylistSummary {
    private final int podcastCount;
    private final int episodeCount;
    private final long timeLeftMillis;
    private final Set<Long> feedIds;

    PlaylistSummary(int podcastCount, int episodeCount, long timeLeftMillis, @NonNull Set<Long> feedIds) {
        this.podcastCount = podcastCount;
        this.episodeCount = episodeCount;
        this.timeLeftMillis = timeLeftMillis;
        this.feedIds = Collections.unmodifiableSet(feedIds);
    }

    public int getPodcastCount() {
        return podcastCount;
    }

    public int getEpisodeCount() {
        return episodeCount;
    }

    public long getTimeLeftMillis() {
        return timeLeftMillis;
    }

    @NonNull
    public Set<Long> getFeedIds() {
        return feedIds;
    }
}
