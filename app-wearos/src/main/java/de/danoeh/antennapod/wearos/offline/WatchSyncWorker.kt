package de.danoeh.antennapod.wearos.offline

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import de.danoeh.antennapod.net.sync.wearinterface.CastlistWearSync
import de.danoeh.antennapod.ui.common.R as CommonR
import de.danoeh.antennapod.wearos.R
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Copies the playlists' episodes to the watch: from the feed over the watch's Wi-Fi first (if allowed), else from
 * the phone over the Wearable connection. Runs while charging, or once on request.
 */
@SuppressLint("UsableSpace") // A rough guard; the files are the watch's own, not cache.
class WatchSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        WatchStore.load(context)
        try {
            setForeground(foregroundInfo(context.getString(R.string.watch_syncing)))
        } catch (e: Exception) {
            Log.w(TAG, "Could not run in the foreground", e)
        }
        val phone = withContext(Dispatchers.IO) { phoneNodeId(context) }
        if (phone != null) {
            val asked = System.currentTimeMillis()
            try {
                Wearable.getMessageClient(context).sendMessage(
                    phone,
                    CastlistWearSync.requestPath(WatchStore.snapshot.value.manifest.createdAt),
                    null
                ).await()
                withTimeoutOrNull(30.seconds) {
                    combine(WatchStore.snapshot, manifestUnchangedAt) { snapshot, unchangedAt ->
                        snapshot.manifest.createdAt >= asked - 5_000 || unchangedAt >= asked
                    }.first { it }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Phone did not answer", e)
            }
        }
        val snapshot = WatchStore.snapshot.value
        if (!snapshot.enabled) {
            return Result.success()
        }
        val missing = snapshot.manifest.episodes.filter { it.id !in snapshot.held }
        Log.d(TAG, "Sync: ${missing.size} episodes to copy, phone ${phone != null}")
        missing.forEachIndexed { index, episode ->
            if (isStopped) {
                return Result.retry()
            }
            if (WatchStore.snapshot.value.manifest.findEpisode(episode.id) == null) {
                return@forEachIndexed
            }
            if (context.filesDir.usableSpace < episode.sizeBytes + MIN_FREE_BYTES) {
                Log.w(TAG, "Not enough space for ${episode.id}")
                return@forEachIndexed
            }
            updateProgress(context, index + 1, missing.size)
            // Wi-Fi first: much faster and steadier than the phone link, which mostly runs over Bluetooth.
            val wifi = snapshot.manifest.wifiDownload && !episode.needsLogin && episode.url.isNotEmpty()
            var done = wifi && withContext(Dispatchers.IO) { downloadOverWifi(context, episode) }
            if (!done && phone != null && episode.onPhone) {
                done = copyFromPhone(context, phone, episode)
            }
            if (done) {
                WatchStore.markHeld(context, episode.id)
            }
        }
        WatchStore.markSynced(context)
        withContext(Dispatchers.IO) { WatchStore.publishState(context) }
        return Result.success()
    }

    private suspend fun copyFromPhone(context: Context, phone: String, episode: CastlistWearSync.Episode): Boolean {
        val client = Wearable.getChannelClient(context)
        val result = CompletableDeferred<Boolean>()
        val partial = WatchStore.partialFile(context, episode.id)
        partial.delete()
        val path = CastlistWearSync.FILE_PREFIX + episode.id
        val callback = object : ChannelClient.ChannelCallback() {
            override fun onChannelOpened(channel: ChannelClient.Channel) {
                if (channel.path != path) {
                    return
                }
                client.receiveFile(channel, Uri.fromFile(partial), false)
                    .addOnFailureListener { result.complete(false) }
            }

            override fun onInputClosed(channel: ChannelClient.Channel, closeReason: Int, appErrorCode: Int) {
                if (channel.path != path) {
                    return
                }
                result.complete(closeReason == CLOSE_REASON_NORMAL)
                client.close(channel)
            }

            override fun onChannelClosed(channel: ChannelClient.Channel, closeReason: Int, appErrorCode: Int) {
                if (channel.path == path && closeReason != CLOSE_REASON_NORMAL) {
                    result.complete(false)
                }
            }
        }
        unavailable[episode.id] = result
        client.registerChannelCallback(callback).await()
        try {
            Wearable.getMessageClient(context).sendMessage(phone, CastlistWearSync.WANT_PREFIX + episode.id, null)
                .await()
            // About 50 KB/s over Bluetooth, plus a margin.
            val timeout = (episode.sizeBytes / 50_000).seconds + 2.minutes
            val ok = withTimeoutOrNull(timeout) { result.await() } == true
            return ok && finish(context, episode, partial)
        } catch (e: Exception) {
            Log.e(TAG, "Copy from phone failed for ${episode.id}", e)
            return false
        } finally {
            unavailable.remove(episode.id)
            client.unregisterChannelCallback(callback)
        }
    }

    private fun finish(context: Context, episode: CastlistWearSync.Episode, partial: File): Boolean {
        if (!partial.exists() || partial.length() == 0L) {
            partial.delete()
            return false
        }
        val target = WatchStore.episodeFile(context, episode.id)
        target.delete()
        val ok = partial.renameTo(target)
        Log.d(TAG, "Copied ${episode.id}: ${target.length()} bytes, ok $ok")
        return ok
    }

    private suspend fun downloadOverWifi(context: Context, episode: CastlistWearSync.Episode): Boolean {
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        var callback: ConnectivityManager.NetworkCallback? = null
        val network = withTimeoutOrNull(30.seconds) {
            suspendCancellableCoroutine<Network> { continuation ->
                val networkCallback = object : ConnectivityManager.NetworkCallback() {
                    override fun onAvailable(network: Network) {
                        if (continuation.isActive) {
                            continuation.resume(network)
                        }
                    }
                }
                callback = networkCallback
                connectivity.requestNetwork(request, networkCallback)
            }
        }
        try {
            if (network == null) {
                Log.d(TAG, "No Wi-Fi for ${episode.id}")
                return false
            }
            val partial = WatchStore.partialFile(context, episode.id)
            var url = URL(episode.url)
            repeat(MAX_REDIRECTS) {
                val connection = network.openConnection(url) as HttpURLConnection
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 30_000
                connection.readTimeout = 60_000
                connection.setRequestProperty("User-Agent", "Castlist")
                try {
                    val code = connection.responseCode
                    if (code in 300..399) {
                        val location = connection.getHeaderField("Location") ?: return false
                        url = URL(url, location)
                        return@repeat
                    }
                    if (code !in 200..299) {
                        Log.w(TAG, "Download of ${episode.id} failed: HTTP $code")
                        return false
                    }
                    connection.inputStream.use { input ->
                        partial.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
                    }
                    return finish(context, episode, partial)
                } finally {
                    connection.disconnect()
                }
            }
            return false
        } catch (e: Exception) {
            Log.e(TAG, "Download of ${episode.id} failed", e)
            WatchStore.partialFile(context, episode.id).delete()
            return false
        } finally {
            callback?.let { connectivity.unregisterNetworkCallback(it) }
        }
    }

    private suspend fun updateProgress(context: Context, current: Int, total: Int) {
        try {
            setForeground(foregroundInfo(context.getString(R.string.watch_syncing_episode, current, total)))
        } catch (e: Exception) {
            Log.w(TAG, "Could not update the notification", e)
        }
    }

    private fun foregroundInfo(text: String): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    applicationContext.getString(R.string.watch_sync_channel),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_watch)
            .setContentTitle(applicationContext.getString(R.string.watch_syncing))
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        private const val TAG = "WatchSyncWorker"
        private const val CHANNEL_ID = "castlist_watch_sync"
        private const val NOTIFICATION_ID = 4711
        private const val MIN_FREE_BYTES = 300L * 1024 * 1024
        private const val MAX_REDIRECTS = 6
        private const val PERIODIC = "castlist_watch_sync_charging"
        private const val ONCE = "castlist_watch_sync_now"

        private val unavailable = ConcurrentHashMap<Long, CompletableDeferred<Boolean>>()
        private val manifestUnchangedAt = MutableStateFlow(0L)

        fun onManifestUnchanged() {
            manifestUnchangedAt.value = System.currentTimeMillis()
        }

        /** The phone has no file for this episode. */
        fun onUnavailable(id: Long) {
            unavailable[id]?.complete(false)
        }

        suspend fun phoneNodeId(context: Context): String? = try {
            Wearable.getNodeClient(context).connectedNodes.await().firstOrNull { it.isNearby }?.id
                ?: Wearable.getNodeClient(context).connectedNodes.await().firstOrNull()?.id
        } catch (e: Exception) {
            null
        }

        /** Syncs about every hour while the watch charges. */
        fun schedule(context: Context, enabled: Boolean) {
            val workManager = WorkManager.getInstance(context)
            if (!enabled) {
                workManager.cancelUniqueWork(PERIODIC)
                workManager.cancelUniqueWork(ONCE)
                return
            }
            val request = PeriodicWorkRequestBuilder<WatchSyncWorker>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiresCharging(true).build())
                .build()
            workManager.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun syncNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<WatchSyncWorker>()
                .setInputData(workDataOf("manual" to true))
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(ONCE, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
