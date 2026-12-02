package de.danoeh.antennapod;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import de.danoeh.antennapod.storage.preferences.WatchSyncPreferences;

/** Sends the playlists to the watch after a settings change or "Sync now" on the phone. */
public class CastlistWatchSyncReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!WatchSyncPreferences.ACTION_PUSH.equals(intent.getAction())) {
            return;
        }
        boolean syncNow = intent.getBooleanExtra(WatchSyncPreferences.EXTRA_SYNC_NOW, false);
        Context appContext = context.getApplicationContext();
        PendingResult result = goAsync();
        new Thread(() -> {
            try {
                CastlistWatchSync.publishManifest(appContext, syncNow);
            } finally {
                result.finish();
            }
        }, "CastlistWatchSyncPush").start();
    }
}
