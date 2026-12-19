package de.danoeh.antennapod.wearos.offline

import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.FilledIconButton
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.FilledTonalIconButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.dynamicColorScheme
import de.danoeh.antennapod.ui.common.R as CommonR
import de.danoeh.antennapod.wearos.R
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest

/** Now playing on the watch. The crown or bezel changes the volume. */
class WatchPlayerActivity : ComponentActivity() {
    private var controller by mutableStateOf<MediaController?>(null)

    override fun onStart() {
        super.onStart()
        val future = WatchPlayback.connect(this)
        future.addListener({
            controller = try {
                future.get()
            } catch (e: Exception) {
                null
            }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onStop() {
        controller?.release()
        controller = null
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = dynamicColorScheme(this) ?: MaterialTheme.colorScheme) {
                WatchPlayerScreen(controller)
            }
        }
    }
}

private data class PlayerUi(
    val title: String = "",
    val podcast: String = "",
    val isPlaying: Boolean = false,
    val progress: Float = 0f,
    val remaining: Int = 0,
    val needsHeadphones: Boolean = false
)

private fun readPlayerUi(controller: MediaController): PlayerUi {
    val metadata = controller.mediaMetadata
    val duration = controller.duration
    return PlayerUi(
        title = metadata.title?.toString() ?: "",
        podcast = metadata.artist?.toString() ?: "",
        isPlaying = controller.isPlaying || (controller.playWhenReady &&
            controller.playbackState == Player.STATE_BUFFERING),
        progress = if (duration > 0) controller.currentPosition.toFloat() / duration else 0f,
        remaining = (controller.mediaItemCount - controller.currentMediaItemIndex - 1).coerceAtLeast(0),
        needsHeadphones = controller.playbackSuppressionReason ==
            Player.PLAYBACK_SUPPRESSION_REASON_UNSUITABLE_AUDIO_OUTPUT
    )
}

@Composable
private fun WatchPlayerScreen(controller: MediaController?) {
    val context = LocalContext.current
    var ui by remember { mutableStateOf(PlayerUi()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(controller, lifecycleOwner) {
        if (controller == null) {
            return@LaunchedEffect
        }
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            val playing = MutableStateFlow(controller.isPlaying)
            ui = readPlayerUi(controller)
            val listener = object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    ui = readPlayerUi(controller)
                    playing.value = controller.isPlaying
                }
            }
            controller.addListener(listener)
            try {
                playing.collectLatest { isPlaying ->
                    while (isPlaying) {
                        delay(1.seconds)
                        ui = readPlayerUi(controller)
                    }
                }
            } finally {
                controller.removeListener(listener)
            }
        }
    }
    val audioManager = remember { context.getSystemService(AudioManager::class.java) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onRotaryScrollEvent { event ->
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    if (event.verticalScrollPixels > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                    AudioManager.FLAG_SHOW_UI
                )
                true
            }
            .focusRequester(focusRequester)
            .focusable()
    ) {
        CircularProgressIndicator(
            progress = { ui.progress },
            modifier = Modifier.fillMaxSize().padding(2.dp),
            strokeWidth = 4.dp
        )
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(R.drawable.ic_watch),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    stringResource(R.string.watch_on_watch),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            Text(
                ui.podcast,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                ui.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalIconButton(onClick = { controller?.seekBack() }, enabled = controller != null) {
                    Icon(
                        painterResource(CommonR.drawable.ic_fast_rewind),
                        contentDescription = stringResource(CommonR.string.rewind_label)
                    )
                }
                Box(modifier = Modifier.width(8.dp))
                FilledIconButton(
                    onClick = {
                        controller?.let { if (it.isPlaying) it.pause() else it.play() }
                    },
                    enabled = controller != null,
                    modifier = Modifier.size(64.dp)
                ) {
                    Icon(
                        painterResource(if (ui.isPlaying) CommonR.drawable.ic_pause else CommonR.drawable.ic_play_48dp),
                        contentDescription = stringResource(
                            if (ui.isPlaying) CommonR.string.pause_label else CommonR.string.play_label
                        ),
                        modifier = Modifier.size(32.dp)
                    )
                }
                Box(modifier = Modifier.width(8.dp))
                FilledTonalIconButton(onClick = { controller?.seekForward() }, enabled = controller != null) {
                    Icon(
                        painterResource(CommonR.drawable.ic_fast_forward),
                        contentDescription = stringResource(CommonR.string.fast_forward_label)
                    )
                }
            }
            if (ui.needsHeadphones) {
                FilledTonalButton(
                    onClick = { context.startActivity(headphonesIntent()) },
                    modifier = Modifier.padding(top = 6.dp),
                    label = {
                        Text(
                            stringResource(R.string.watch_connect_headphones),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1
                        )
                    }
                )
            } else if (ui.remaining > 0) {
                Text(
                    pluralStringResource(
                        R.plurals.watch_more_on_watch,
                        ui.remaining,
                        WatchPlayback.playlistName,
                        ui.remaining
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}

/** The watch's Bluetooth screen, closing once headphones connect (as recommended for Wear OS media apps). */
private fun headphonesIntent() = Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
    .addFlags(Intent.FLAG_ACTIVITY_NO_HISTORY)
    .putExtra("EXTRA_CONNECTION_ONLY", true)
    .putExtra("EXTRA_CLOSE_ON_CONNECT", true)
    .putExtra("android.bluetooth.devicepicker.extra.FILTER_TYPE", 1)
