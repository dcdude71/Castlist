package de.danoeh.antennapod.wearos.offline

import android.content.Context
import androidx.core.content.ContextCompat
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import de.danoeh.antennapod.net.sync.wearinterface.CastlistWearSync

/** Hooks for [de.danoeh.antennapod.wearos.sync.WearDataListenerService] (playlists played on the watch). */
object WatchSyncListener {
    fun handleMessage(context: Context, path: String): Boolean {
        if (!path.startsWith(CastlistWearSync.PREFIX)) {
            return false
        }
        CastlistWearSync.parseId(path, CastlistWearSync.UNAVAILABLE_PREFIX)?.let { WatchSyncWorker.onUnavailable(it) }
        if (path == CastlistWearSync.UNCHANGED) {
            WatchSyncWorker.onManifestUnchanged()
        }
        return true
    }

    fun handleData(context: Context, events: DataEventBuffer) {
        for (event in events) {
            if (event.type != DataEvent.TYPE_CHANGED || event.dataItem.uri.path != CastlistWearSync.MANIFEST) {
                continue
            }
            val json = DataMapItem.fromDataItem(event.dataItem).dataMap.getString(CastlistWearSync.KEY_JSON)
            onManifest(context.applicationContext, CastlistWearSync.Manifest.fromJson(json))
        }
    }

    private fun onManifest(context: Context, manifest: CastlistWearSync.Manifest) {
        WatchStore.setManifest(context, manifest)
        WatchSyncWorker.schedule(context, manifest.enabled)
        if (!manifest.enabled) {
            stopPlayer(context)
            WatchStore.publishState(context)
            return
        }
        val snapshot = WatchStore.snapshot.value
        if (manifest.syncNowToken != 0L && manifest.syncNowToken != snapshot.handledSyncNowToken) {
            WatchStore.markSyncNowHandled(context, manifest.syncNowToken)
            WatchSyncWorker.syncNow(context)
        }
    }

    private fun stopPlayer(context: Context) {
        if (WatchStore.playingId < 0) {
            return
        }
        // MediaController must be built and used on the main thread.
        ContextCompat.getMainExecutor(context).execute { stopOnMainThread(context) }
    }

    private fun stopOnMainThread(context: Context) {
        val future = WatchPlayback.connect(context)
        future.addListener({
            try {
                future.get().run {
                    stop()
                    clearMediaItems()
                    release()
                }
            } catch (e: Exception) {
                android.util.Log.w("WatchSyncListener", "Could not stop the player", e)
            }
        }, ContextCompat.getMainExecutor(context))
    }
}
