package de.danoeh.antennapod.wearos.offline

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.danoeh.antennapod.ui.common.R as CommonR
import de.danoeh.antennapod.wearos.R
import de.danoeh.antennapod.wearos.composable.ListItem

/** Upstream's episode downloads cannot be played on the watch yet, so Castlist hides them. */
const val SHOW_UPSTREAM_DOWNLOADS = false

/** Home screen entries for playlists on the watch, shown only once the phone has turned them on. */
@Composable
fun WatchMenuItems() {
    val context = LocalContext.current
    remember { WatchStore.load(context.applicationContext) }
    val snapshot by WatchStore.snapshot.collectAsState()
    val playing by WatchStore.playing.collectAsState()
    if (!snapshot.enabled && playing < 0) {
        return
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        if (playing >= 0) {
            ListItem(
                text = stringResource(R.string.watch_now_playing_on_watch),
                iconRes = R.drawable.ic_watch,
                onClick = { context.startActivity(Intent(context, WatchPlayerActivity::class.java)) }
            )
        }
        if (snapshot.enabled) {
            ListItem(
                text = stringResource(R.string.watch_storage_title),
                iconRes = R.drawable.ic_watch,
                onClick = { context.startActivity(Intent(context, WatchStorageActivity::class.java)) }
            )
        }
    }
}

