package de.danoeh.antennapod.wearos.offline

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.LinearProgressIndicator
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.dynamicColorScheme
import de.danoeh.antennapod.net.sync.wearinterface.CastlistWearSync
import de.danoeh.antennapod.ui.common.PlaylistTime
import de.danoeh.antennapod.ui.common.R as CommonR
import de.danoeh.antennapod.wearos.R

/** The episodes of a synced playlist that are on the watch; tapping one plays the playlist from there. */
class WatchEpisodesActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val playlistId = intent.getLongExtra(EXTRA_PLAYLIST_ID, WatchStore.ALL_SYNCED)
        val name = intent.getStringExtra(EXTRA_NAME) ?: ""
        WatchStore.load(this)
        setContent {
            MaterialTheme(colorScheme = dynamicColorScheme(this) ?: MaterialTheme.colorScheme) {
                WatchEpisodesScreen(playlistId, name) { episode ->
                    WatchPlayback.start(this, playlistId, name, episode.id)
                    finish()
                }
            }
        }
    }

    companion object {
        private const val EXTRA_PLAYLIST_ID = "playlistId"
        private const val EXTRA_NAME = "name"

        fun intent(context: Context, playlistId: Long, name: String): Intent =
            Intent(context, WatchEpisodesActivity::class.java)
                .putExtra(EXTRA_PLAYLIST_ID, playlistId)
                .putExtra(EXTRA_NAME, name)
    }
}

@Composable
private fun WatchEpisodesScreen(playlistId: Long, name: String, onPlay: (CastlistWearSync.Episode) -> Unit) {
    val context = LocalContext.current
    val snapshot by WatchStore.snapshot.collectAsState()
    val episodes = snapshot.playableEpisodes(playlistId)
    val scrollState = rememberScalingLazyListState()
    Box(modifier = Modifier.fillMaxSize()) {
        ScalingLazyColumn(modifier = Modifier.fillMaxWidth(), state = scrollState) {
            item {
                ListHeader(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.watch_episodes_on_watch, name),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
            if (episodes.isEmpty()) {
                item { Text(stringResource(R.string.watch_nothing_on_watch), textAlign = TextAlign.Center) }
            }
            items(episodes) { episode ->
                val position = snapshot.startPosition(episode.id)
                val left = (episode.durationMillis - position).coerceAtLeast(0)
                val detail = if (left > 0) {
                    episode.podcast + " · " + PlaylistTime.format(context, left)
                } else {
                    episode.podcast
                }
                FilledTonalButton(
                    onClick = { onPlay(episode) },
                    modifier = Modifier.fillMaxWidth(),
                    icon = {
                        Icon(
                            painterResource(CommonR.drawable.ic_play_24dp),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    label = { Text(episode.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    secondaryLabel = {
                        Column {
                            Text(detail, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (position > 0 && episode.durationMillis > 0) {
                                LinearProgressIndicator(
                                    progress = { position.toFloat() / episode.durationMillis },
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                                )
                            }
                        }
                    }
                )
            }
            if (episodes.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.watch_play_from_here_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        ScrollIndicator(state = scrollState, modifier = Modifier.align(Alignment.CenterEnd))
    }
}
