package de.danoeh.antennapod.storage.database;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.TimeUnit;

import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.playlist.Playlist;
import de.danoeh.antennapod.model.playlist.PlaylistRule;

public final class PlaylistEngine {

    public interface EpisodeSource {
        @NonNull
        List<FeedItem> getNewest(long feedId, int limit);

        @NonNull
        List<FeedItem> getOldestUnplayed(long feedId, int limit);
    }

    private PlaylistEngine() {
    }

    @NonNull
    public static List<FeedItem> computeEpisodes(@NonNull List<PlaylistRule> rules, @NonNull EpisodeSource source) {
        return computeEpisodes(rules, Playlist.EpisodeOrder.BY_PODCAST, source);
    }

    @NonNull
    public static List<FeedItem> computeEpisodes(@NonNull List<PlaylistRule> rules,
                                                 @NonNull Playlist.EpisodeOrder order,
                                                 @NonNull EpisodeSource source) {
        List<PlaylistRule> sortedRules = new ArrayList<>(rules);
        Collections.sort(sortedRules, (a, b) -> {
            if (a.getPriority() != b.getPriority()) {
                return Integer.compare(a.getPriority(), b.getPriority());
            }
            if (a.getPosition() != b.getPosition()) {
                return Integer.compare(a.getPosition(), b.getPosition());
            }
            return Long.compare(a.getId(), b.getId());
        });

        List<FeedItem> result = new ArrayList<>();
        Set<Long> seenIds = new HashSet<>();
        int priorityStart = 0;
        for (int i = 0; i < sortedRules.size(); i++) {
            PlaylistRule rule = sortedRules.get(i);
            List<FeedItem> picks = pick(rule, source);
            if (order != Playlist.EpisodeOrder.BY_PODCAST) {
                sortByDate(picks, order == Playlist.EpisodeOrder.NEWEST_FIRST);
            }
            for (FeedItem item : picks) {
                if (seenIds.add(item.getId())) {
                    result.add(item);
                }
            }
            boolean lastOfPriority = i == sortedRules.size() - 1
                    || sortedRules.get(i + 1).getPriority() != rule.getPriority();
            if (lastOfPriority) {
                if (order != Playlist.EpisodeOrder.BY_PODCAST) {
                    sortByDay(result.subList(priorityStart, result.size()),
                            order == Playlist.EpisodeOrder.NEWEST_FIRST);
                }
                priorityStart = result.size();
            }
        }
        return result;
    }

    private static void sortByDay(@NonNull List<FeedItem> episodes, boolean newestFirst) {
        Collections.sort(episodes, (a, b) -> newestFirst
                ? Long.compare(pubDay(b), pubDay(a)) : Long.compare(pubDay(a), pubDay(b)));
    }

    private static long pubDay(FeedItem item) {
        long millis = pubDateMillis(item);
        return TimeUnit.MILLISECONDS.toDays(millis + TimeZone.getDefault().getOffset(millis));
    }

    @NonNull
    static List<FeedItem> pick(@NonNull PlaylistRule rule, @NonNull EpisodeSource source) {
        List<FeedItem> picks = new ArrayList<>();
        if (rule.getPickFrom() == PlaylistRule.PickFrom.MOST_RECENT
                && rule.getEpisodeCount() != PlaylistRule.ALL_EPISODES) {
            for (FeedItem item : source.getNewest(rule.getFeedId(), rule.getEpisodeCount())) {
                if (!item.isPlayed()) {
                    picks.add(item);
                }
            }
        } else {
            int limit = rule.getEpisodeCount() == PlaylistRule.ALL_EPISODES
                    ? Integer.MAX_VALUE : rule.getEpisodeCount();
            picks.addAll(source.getOldestUnplayed(rule.getFeedId(), limit));
        }

        sortByDate(picks, rule.getPlayOrder() == PlaylistRule.PlayOrder.NEWEST_FIRST);
        return picks;
    }

    private static void sortByDate(@NonNull List<FeedItem> episodes, boolean newestFirst) {
        Collections.sort(episodes, (a, b) -> newestFirst
                ? Long.compare(pubDateMillis(b), pubDateMillis(a))
                : Long.compare(pubDateMillis(a), pubDateMillis(b)));
    }

    private static long pubDateMillis(FeedItem item) {
        return item.getPubDate() != null ? item.getPubDate().getTime() : 0;
    }
}
