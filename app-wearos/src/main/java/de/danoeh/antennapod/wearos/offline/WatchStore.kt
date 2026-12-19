package de.danoeh.antennapod.wearos.offline

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import de.danoeh.antennapod.net.sync.wearinterface.CastlistWearSync
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/**
 * Castlist: what the watch holds for playlists played on the watch. The phone's manifest (which episodes, in which
 * playlists), the episode files and the positions played here, all kept in the app's files.
 */
object WatchStore {
    private const val TAG = "WatchStore"
    private const val KEEP_PROGRESS_MILLIS = 30L * 24 * 60 * 60 * 1000

    data class Snapshot(
        val manifest: CastlistWearSync.Manifest = CastlistWearSync.Manifest(),
        val held: Set<Long> = emptySet(),
        val progress: Map<Long, CastlistWearSync.Progress> = emptyMap(),
        val lastSync: Long = 0,
        val handledSyncNowToken: Long = 0,
        /** Actual file sizes, known once copied. */
        val heldBytes: Map<Long, Long> = emptyMap()
    ) {
        val enabled: Boolean get() = manifest.enabled

        fun isPlayed(id: Long): Boolean = progress[id]?.played == true

        /** Episodes of a playlist that are on the watch and not played yet, in playlist order. */
        fun playableEpisodes(playlistId: Long): List<CastlistWearSync.Episode> {
            val ids = if (playlistId == ALL_SYNCED) {
                manifest.playlists.flatMap { it.episodeIds }.distinct()
            } else {
                manifest.playlists.firstOrNull { it.id == playlistId }?.episodeIds ?: emptyList()
            }
            return ids.filter { it in held && !isPlayed(it) }.mapNotNull { manifest.findEpisode(it) }
        }

        fun syncedPlaylists(): List<CastlistWearSync.PlaylistEntry> = manifest.playlists

        /** Where to start: the newer of the phone's and the watch's position. */
        fun startPosition(id: Long): Long {
            val episode = manifest.findEpisode(id) ?: return 0
            val local = progress[id]
            val position = if (local != null && local.time > episode.positionTime) {
                local.positionMillis
            } else {
                episode.positionMillis
            }
            return if (episode.durationMillis > 0 && position >= episode.durationMillis - 5_000) 0 else position
        }

        fun usedBytes(): Long = held.sumOf { heldBytes[it] ?: manifest.findEpisode(it)?.sizeBytes ?: 0 }
    }

    /** The watch-only "All synced" row; not the phone's "All playlists" (-1). */
    const val ALL_SYNCED = -2L

    private val _snapshot = MutableStateFlow(Snapshot())
    val snapshot: StateFlow<Snapshot> = _snapshot
    private var loaded = false

    private val _playing = MutableStateFlow(-1L)

    /** The episode being played on the watch (-1: none), never deleted under the player. */
    val playing: StateFlow<Long> = _playing
    var playingId: Long
        get() = _playing.value
        set(value) {
            _playing.value = value
        }

    private fun dir(context: Context) = File(context.filesDir, "castlist-sync").apply { mkdirs() }

    private fun episodesDir(context: Context) = File(dir(context), "episodes").apply { mkdirs() }

    fun episodeFile(context: Context, id: Long) = File(episodesDir(context), id.toString())

    fun partialFile(context: Context, id: Long) = File(episodesDir(context), "$id.part")

    @Synchronized
    fun load(context: Context): Snapshot {
        if (loaded) {
            return _snapshot.value
        }
        loaded = true
        val manifestFile = File(dir(context), "manifest.json")
        val manifest = if (manifestFile.exists()) {
            CastlistWearSync.Manifest.fromJson(manifestFile.readText())
        } else {
            CastlistWearSync.Manifest()
        }
        val stateFile = File(dir(context), "state.json")
        val state = if (stateFile.exists()) {
            CastlistWearSync.State.fromJson(stateFile.readText())
        } else {
            CastlistWearSync.State()
        }
        val handled = try {
            if (stateFile.exists()) JSONObject(stateFile.readText()).optLong("handledSyncNow") else 0
        } catch (e: Exception) {
            0
        }
        val held = state.held.filter { episodeFile(context, it).exists() }.toSet()
        _snapshot.value = Snapshot(
            manifest,
            held,
            state.progress.associateBy { it.id },
            state.lastSync,
            handled,
            held.associateWith { episodeFile(context, it).length() }
        )
        return _snapshot.value
    }

    @Synchronized
    private fun save(context: Context, snapshot: Snapshot) {
        val manifestChanged = snapshot.manifest !== _snapshot.value.manifest
        _snapshot.value = snapshot
        if (manifestChanged) {
            File(dir(context), "manifest.json").writeText(snapshot.manifest.toJson())
        }
        val json = JSONObject(toState(snapshot).toJson())
        json.put("handledSyncNow", snapshot.handledSyncNowToken)
        File(dir(context), "state.json").writeText(json.toString())
    }

    private fun toState(snapshot: Snapshot) = CastlistWearSync.State().apply {
        held.addAll(snapshot.held)
        progress.addAll(snapshot.progress.values)
        usedBytes = snapshot.usedBytes()
        lastSync = snapshot.lastSync
        updatedAt = System.currentTimeMillis()
    }

    /** A new manifest from the phone: deletes what it no longer lists (everything when turned off). */
    @Synchronized
    fun setManifest(context: Context, manifest: CastlistWearSync.Manifest) {
        val current = load(context)
        if (manifest.createdAt != 0L && manifest.createdAt < current.manifest.createdAt) {
            return
        }
        val keep = if (manifest.enabled) manifest.episodes.map { it.id }.toSet() else emptySet()
        // Turned off: everything goes, the player is stopped (see WatchSyncListener).
        val held = current.held.filter { it in keep || (manifest.enabled && it == playingId) }.toMutableSet()
        episodesDir(context).listFiles()?.forEach { file ->
            val partial = file.name.endsWith(".part")
            val id = file.name.removeSuffix(".part").toLongOrNull()
            if (id == null || (partial && id !in keep) || (!partial && id !in held)) {
                file.delete()
            }
        }
        val now = System.currentTimeMillis()
        val progress = if (manifest.enabled) {
            current.progress.filterValues { now - it.time < KEEP_PROGRESS_MILLIS }
        } else {
            emptyMap()
        }
        save(context, current.copy(manifest = manifest, held = held, progress = progress))
        Log.d(TAG, "Manifest: enabled ${manifest.enabled}, ${manifest.episodes.size} episodes, ${held.size} held")
    }

    @Synchronized
    fun markHeld(context: Context, id: Long) {
        val current = load(context)
        save(
            context,
            current.copy(held = current.held + id, heldBytes = current.heldBytes + (id to episodeFile(context, id).length()))
        )
    }

    @Synchronized
    fun markSyncNowHandled(context: Context, token: Long) {
        val current = load(context)
        save(context, current.copy(handledSyncNowToken = token))
    }

    @Synchronized
    fun markSynced(context: Context) {
        val current = load(context)
        save(context, current.copy(lastSync = System.currentTimeMillis()))
    }

    /** Saves a position (or played) locally; the phone hears about it with the next [publishState]. */
    @Synchronized
    fun recordProgress(context: Context, id: Long, positionMillis: Long, played: Boolean) {
        val current = load(context)
        val entry = CastlistWearSync.Progress().apply {
            this.id = id
            this.positionMillis = positionMillis
            this.played = played
            time = System.currentTimeMillis()
        }
        var held = current.held
        if (played && id != playingId) {
            episodeFile(context, id).delete()
            held = held - id
        }
        save(context, current.copy(progress = current.progress + (id to entry), held = held))
    }

    /** Deletes the files of played episodes once the player has moved on. */
    @Synchronized
    fun deletePlayedFiles(context: Context) {
        val current = load(context)
        val played = current.held.filter { current.isPlayed(it) && it != playingId }
        if (played.isEmpty()) {
            return
        }
        played.forEach { episodeFile(context, it).delete() }
        save(context, current.copy(held = current.held - played.toSet()))
    }

    /** Publishes the watch's state as a data item; it reaches the phone whenever they are connected. */
    fun publishState(context: Context) {
        val request = PutDataMapRequest.create(CastlistWearSync.STATE)
        request.dataMap.putString(CastlistWearSync.KEY_JSON, toState(load(context)).toJson())
        request.setUrgent()
        try {
            com.google.android.gms.tasks.Tasks.await(
                Wearable.getDataClient(context).putDataItem(request.asPutDataRequest()),
                30,
                TimeUnit.SECONDS
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to publish state", e)
        }
    }
}
