package de.danoeh.antennapod.wearos.offline

import android.content.Context
import de.danoeh.antennapod.net.sync.wearinterface.CastlistWearPlaylists
import de.danoeh.antennapod.net.sync.wearinterface.CastlistWearSync
import de.danoeh.antennapod.ui.common.R as CommonR
import de.danoeh.antennapod.wearos.R
import de.danoeh.antennapod.wearos.PlaylistListUiState

/**
 * Adds playlists on the watch to the Playlists screen: an "All synced" row, the number of episodes on the watch for
 * each synced playlist, and the synced playlists alone when the phone cannot be reached.
 */
object WatchPlaylistRows {
    fun isSynced(snapshot: WatchStore.Snapshot, playlistId: Long): Boolean = snapshot.enabled &&
        (playlistId == WatchStore.ALL_SYNCED || snapshot.syncedPlaylists().any { it.id == playlistId })

    fun withWatch(context: Context, uiState: PlaylistListUiState, snapshot: WatchStore.Snapshot): PlaylistListUiState {
        if (!snapshot.enabled || snapshot.syncedPlaylists().isEmpty()) {
            return uiState
        }
        val fromPhone = uiState.playlists
        val offline = fromPhone == null && uiState.isTimedOut
        if (fromPhone == null && !offline) {
            return uiState
        }
        val rows = fromPhone ?: snapshot.syncedPlaylists().map { playlist ->
            val episodes = snapshot.playableEpisodes(playlist.id)
            CastlistWearPlaylists.Entry(playlist.id, playlist.name, playlist.kind,
                episodes.size, timeLeft(snapshot, episodes))
        }
        val all = snapshot.playableEpisodes(WatchStore.ALL_SYNCED)
        val allRow = CastlistWearPlaylists.Entry(WatchStore.ALL_SYNCED,
            context.getString(R.string.watch_all_synced),
            CastlistWearPlaylists.KIND_ALL, all.size, timeLeft(snapshot, all))
        return uiState.copy(playlists = listOf(allRow) + rows, isTimedOut = false)
    }

    /** Episodes on the watch per synced playlist row, for the row's second line. */
    fun onWatchCounts(snapshot: WatchStore.Snapshot, playlistIds: List<Long>): Map<Long, Int> = playlistIds
        .filter { it >= 0 && isSynced(snapshot, it) }
        .associateWith { snapshot.playableEpisodes(it).size }

    private fun timeLeft(
        snapshot: WatchStore.Snapshot,
        episodes: List<CastlistWearSync.Episode>
    ): Long = episodes.sumOf { (it.durationMillis - snapshot.startPosition(it.id)).coerceAtLeast(0) }
}
