package de.danoeh.antennapod.wearos.offline

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

/** Starts playlists on the watch's own player. */
object WatchPlayback {
    /** The playlist being played on the watch, shown in the player. */
    var playlistName = ""
        private set

    fun connect(context: Context): ListenableFuture<MediaController> {
        val token = SessionToken(context, ComponentName(context, WatchPlaybackService::class.java))
        return MediaController.Builder(context, token).buildAsync()
    }

    /** Plays the playlist's episodes on the watch, from [startEpisodeId] (or the first), and opens the player. */
    fun start(context: Context, playlistId: Long, name: String, startEpisodeId: Long? = null) {
        val appContext = context.applicationContext
        val snapshot = WatchStore.load(appContext)
        val episodes = snapshot.playableEpisodes(playlistId)
        if (episodes.isEmpty()) {
            return
        }
        val index = episodes.indexOfFirst { it.id == startEpisodeId }.coerceAtLeast(0)
        val items = episodes.map { MediaItem.Builder().setMediaId(it.id.toString()).build() }
        val startPosition = snapshot.startPosition(episodes[index].id)
        playlistName = name
        val future = connect(appContext)
        future.addListener({
            val controller = try {
                future.get()
            } catch (e: Exception) {
                return@addListener
            }
            controller.setMediaItems(items, index, startPosition)
            controller.prepare()
            controller.play()
            // Let the commands reach the session before letting go.
            Handler(Looper.getMainLooper()).postDelayed({ controller.release() }, 5_000)
        }, ContextCompat.getMainExecutor(appContext))
        context.startActivity(
            Intent(context, WatchPlayerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
    }
}
