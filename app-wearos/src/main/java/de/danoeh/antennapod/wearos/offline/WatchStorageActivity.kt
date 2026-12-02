package de.danoeh.antennapod.wearos.offline

import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.LinearProgressIndicator
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScrollIndicator
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.dynamicColorScheme
import de.danoeh.antennapod.ui.common.R as CommonR
import de.danoeh.antennapod.wearos.R

/** How much the watch holds, what did not fit, and "Sync now". */
class WatchStorageActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WatchStore.load(this)
        setContent {
            MaterialTheme(colorScheme = dynamicColorScheme(this) ?: MaterialTheme.colorScheme) {
                WatchStorageScreen(
                    onSyncNow = { WatchSyncWorker.syncNow(this) },
                    onOpenPlayer = { startActivity(Intent(this, WatchPlayerActivity::class.java)) }
                )
            }
        }
    }
}

@Composable
private fun WatchStorageScreen(onSyncNow: () -> Unit, onOpenPlayer: () -> Unit) {
    val context = LocalContext.current
    val snapshot by WatchStore.snapshot.collectAsState()
    val playing by WatchStore.playing.collectAsState()
    val used = snapshot.usedBytes()
    val limit = snapshot.manifest.limitBytes
    val scrollState = rememberScalingLazyListState()
    Box(modifier = Modifier.fillMaxSize()) {
        ScalingLazyColumn(modifier = Modifier.fillMaxWidth(), state = scrollState) {
            item {
                ListHeader(modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.watch_storage_title))
                }
            }
            item {
                Text(
                    stringResource(
                        CommonR.string.watch_storage_used,
                        Formatter.formatShortFileSize(context, used),
                        Formatter.formatShortFileSize(context, limit)
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (limit > 0) {
                item {
                    LinearProgressIndicator(
                        progress = { (used.toFloat() / limit).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
            }
            item {
                val count = snapshot.held.size
                Text(
                    if (snapshot.lastSync > 0) {
                        pluralStringResource(
                            R.plurals.watch_storage_summary,
                            count,
                            count,
                            DateUtils.getRelativeTimeSpanString(
                                snapshot.lastSync,
                                System.currentTimeMillis(),
                                DateUtils.MINUTE_IN_MILLIS
                            )
                        )
                    } else {
                        stringResource(R.string.watch_storage_never_synced)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            snapshot.manifest.playlists.filter { it.didNotFit > 0 }.forEach { playlist ->
                item {
                    Text(
                        pluralStringResource(
                            R.plurals.watch_did_not_fit,
                            playlist.didNotFit,
                            playlist.name,
                            playlist.didNotFit
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    )
                }
            }
            if (playing >= 0) {
                item {
                    FilledTonalButton(
                        onClick = onOpenPlayer,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.watch_now_playing_on_watch)) }
                    )
                }
            }
            item {
                Button(
                    onClick = onSyncNow,
                    modifier = Modifier.fillMaxWidth(),
                    icon = {
                        Icon(
                            painterResource(R.drawable.ic_watch),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    },
                    label = { Text(stringResource(CommonR.string.pref_watch_sync_now_title)) },
                    secondaryLabel = { Text(stringResource(R.string.watch_sync_now_summary)) }
                )
            }
        }
        ScrollIndicator(state = scrollState, modifier = Modifier.align(Alignment.CenterEnd))
    }
}
