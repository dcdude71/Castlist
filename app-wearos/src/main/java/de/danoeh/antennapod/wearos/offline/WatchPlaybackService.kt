package de.danoeh.antennapod.wearos.offline

import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** Castlist: plays episodes copied to the watch, through the watch's own headphones. */
@OptIn(UnstableApi::class)
class WatchPlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private lateinit var player: ExoPlayer
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var currentId = -1L

    private val saveTask = object : Runnable {
        override fun run() {
            savePosition(publish = false)
            handler.postDelayed(this, SAVE_INTERVAL_MILLIS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        val snapshot = WatchStore.load(this)
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSuppressPlaybackOnUnsuitableOutput(true)
            .setSeekBackIncrementMs(snapshot.manifest.rewindSeconds.coerceAtLeast(1) * 1000L)
            .build()
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val previous = currentId
                if (previous >= 0 && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    WatchStore.recordProgress(this@WatchPlaybackService, previous, 0, true)
                } else if (previous >= 0) {
                    WatchStore.recordProgress(
                        this@WatchPlaybackService,
                        previous,
                        lastPosition,
                        false
                    )
                }
                onCurrentChanged()
                publishSoon()
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED && currentId >= 0) {
                    val finished = currentId
                    currentId = -1
                    WatchStore.playingId = -1
                    WatchStore.recordProgress(this@WatchPlaybackService, finished, 0, true)
                    publishSoon()
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                handler.removeCallbacks(saveTask)
                if (isPlaying) {
                    handler.postDelayed(saveTask, SAVE_INTERVAL_MILLIS)
                } else {
                    savePosition(publish = true)
                }
            }
        })
        val forwarding = object : ForwardingPlayer(player) {
            override fun seekForward() {
                val target = currentPosition + skipForwardMillis()
                seekTo(if (duration != C.TIME_UNSET) target.coerceAtMost(duration) else target)
            }

            override fun getSeekForwardIncrement(): Long = skipForwardMillis()
        }
        val openPlayer = PendingIntent.getActivity(
            this,
            0,
            Intent(this, WatchPlayerActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        session = MediaSession.Builder(this, forwarding)
            .setSessionActivity(openPlayer)
            .setCallback(object : MediaSession.Callback {
                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>
                ): ListenableFuture<MutableList<MediaItem>> =
                    Futures.immediateFuture(mediaItems.mapNotNull { resolve(it.mediaId) }.toMutableList())
            })
            .build()
    }

    private var lastPosition = 0L

    private fun onCurrentChanged() {
        val id = player.currentMediaItem?.mediaId?.toLongOrNull() ?: -1
        currentId = id
        WatchStore.playingId = id
        val episode = WatchStore.snapshot.value.manifest.findEpisode(id)
        if (episode != null && episode.speed > 0) {
            player.setPlaybackSpeed(episode.speed)
        }
        scope.launch { WatchStore.deletePlayedFiles(this@WatchPlaybackService) }
    }

    private fun skipForwardMillis(): Long {
        val seconds = WatchStore.snapshot.value.manifest.findEpisode(currentId)?.skipForwardSeconds ?: 0
        return (if (seconds > 0) seconds else DEFAULT_SKIP_FORWARD_SECONDS) * 1000L
    }

    private fun savePosition(publish: Boolean) {
        val id = currentId
        if (id < 0 || player.playbackState == Player.STATE_ENDED) {
            return
        }
        lastPosition = player.currentPosition
        WatchStore.recordProgress(this, id, lastPosition, false)
        if (publish) {
            publishSoon()
        }
    }

    private fun publishSoon() {
        scope.launch { WatchStore.publishState(this@WatchPlaybackService) }
    }

    private fun resolve(mediaId: String): MediaItem? {
        val id = mediaId.toLongOrNull() ?: return null
        val episode = WatchStore.snapshot.value.manifest.findEpisode(id) ?: return null
        val file = WatchStore.episodeFile(this, id)
        if (!file.exists()) {
            return null
        }
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(Uri.fromFile(file))
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(episode.title)
                    .setArtist(episode.podcast)
                    .setDurationMs(episode.durationMillis.takeIf { it > 0 })
                    .build()
            )
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(saveTask)
        savePosition(publish = true)
        WatchStore.playingId = -1
        session?.run {
            player.release()
            release()
        }
        session = null
        WatchStore.deletePlayedFiles(this)
        super.onDestroy()
        scope.cancel()
    }

    companion object {
        private const val SAVE_INTERVAL_MILLIS = 15_000L
        private const val DEFAULT_SKIP_FORWARD_SECONDS = 30
    }
}
