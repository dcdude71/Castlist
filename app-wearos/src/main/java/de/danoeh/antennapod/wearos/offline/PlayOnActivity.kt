package de.danoeh.antennapod.wearos.offline

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.dynamicColorScheme
import de.danoeh.antennapod.net.sync.wearinterface.CastlistWearPlaylists
import de.danoeh.antennapod.net.sync.wearinterface.CastlistWearSync
import de.danoeh.antennapod.ui.common.PlaylistTime
import de.danoeh.antennapod.ui.common.R as CommonR
import de.danoeh.antennapod.wearos.R
import de.danoeh.antennapod.wearos.sync.WearMessageSender
import kotlinx.coroutines.launch

/** Asks where to play a synced playlist: on the phone or on the watch. */
class PlayOnActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val playlistId = intent.getLongExtra(EXTRA_PLAYLIST_ID, WatchStore.ALL_SYNCED)
        val name = intent.getStringExtra(EXTRA_NAME) ?: ""
        WatchStore.load(this)
        setContent {
            MaterialTheme(colorScheme = dynamicColorScheme(this) ?: MaterialTheme.colorScheme) {
                PlayOnScreen(
                    playlistId = playlistId,
                    name = name,
                    onPhone = {
                        lifecycleScope.launch {
                            WearMessageSender.send(this@PlayOnActivity,
                                CastlistWearPlaylists.playPlaylistPath(playlistId))
                        }
                        Toast.makeText(this, getString(CommonR.string.playlist_now_playing, name),
                            Toast.LENGTH_SHORT).show()
                        finish()
                    },
                    onWatch = {
                        WatchPlayback.start(this, playlistId, name)
                        finish()
                    },
                    onChoose = {
                        startActivity(WatchEpisodesActivity.intent(this, playlistId, name))
                    }
                )
            }
        }
    }

    companion object {
        private const val EXTRA_PLAYLIST_ID = "playlistId"
        private const val EXTRA_NAME = "name"

        fun intent(context: Context, playlistId: Long, name: String): Intent =
            Intent(context, PlayOnActivity::class.java)
                .putExtra(EXTRA_PLAYLIST_ID, playlistId)
                .putExtra(EXTRA_NAME, name)
    }
}

@Composable
private fun PlayOnScreen(
    playlistId: Long,
    name: String,
    onPhone: () -> Unit,
    onWatch: () -> Unit,
    onChoose: () -> Unit
) {
    val context = LocalContext.current
    val snapshot by WatchStore.snapshot.collectAsState()
    val episodes = snapshot.playableEpisodes(playlistId)
    // "All synced" exists only on the watch.
    val phoneOption = playlistId != WatchStore.ALL_SYNCED
    var phoneReachable by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) {
        phoneReachable = WatchSyncWorker.phoneNodeId(context) != null
    }
    val scrollState = rememberScalingLazyListState()
    Box(modifier = Modifier.fillMaxSize()) {
        ScalingLazyColumn(modifier = Modifier.fillMaxWidth(), state = scrollState) {
            item {
                ListHeader(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.watch_play_on, name),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
            if (phoneOption) {
                item {
                    FilledTonalButton(
                        onClick = onPhone,
                        enabled = phoneReachable == true,
                        modifier = Modifier.fillMaxWidth(),
                        icon = {
                            Icon(
                                painterResource(CommonR.drawable.ic_phone_black),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.watch_play_on_phone)) },
                        secondaryLabel = {
                            Text(
                                stringResource(
                                    if (phoneReachable == false) {
                                        R.string.watch_phone_not_reachable
                                    } else {
                                        R.string.watch_phone_connected
                                    }
                                )
                            )
                        }
                    )
                }
            }
            item {
                Button(
                    onClick = onWatch,
                    enabled = episodes.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                    icon = {
                        Icon(
                            painterResource(R.drawable.ic_watch),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    label = { Text(stringResource(R.string.watch_play_on_watch)) },
                    secondaryLabel = { Text(episodesSummary(context, episodes), maxLines = 1) }
                )
            }
            if (episodes.isNotEmpty()) {
                item {
                    FilledTonalButton(
                        onClick = onChoose,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.watch_choose_episode)) }
                    )
                }
            }
        }
        ScrollIndicator(state = scrollState, modifier = Modifier.align(Alignment.CenterEnd))
    }
}

fun episodesSummary(
    context: Context,
    episodes: List<CastlistWearSync.Episode>
): String {
    if (episodes.isEmpty()) {
        return context.getString(R.string.watch_nothing_on_watch)
    }
    val count = context.resources.getQuantityString(CommonR.plurals.playlist_num_episodes, episodes.size,
        episodes.size)
    val left = episodes.sumOf { (it.durationMillis - WatchStore.snapshot.value.startPosition(it.id)).coerceAtLeast(0) }
    return if (left > 0) {
        context.getString(CommonR.string.playlist_summary, count, PlaylistTime.format(context, left))
    } else {
        count
    }
}
