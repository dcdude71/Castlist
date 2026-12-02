package de.danoeh.antennapod;

import androidx.annotation.NonNull;

import com.google.android.gms.wearable.DataEvent;
import com.google.android.gms.wearable.DataEventBuffer;
import com.google.android.gms.wearable.WearableListenerService;

/** Applies what was played on the watch when its report arrives (playlists on the watch). */
public class CastlistWatchSyncService extends WearableListenerService {
    @Override
    public void onDataChanged(@NonNull DataEventBuffer dataEvents) {
        for (DataEvent event : dataEvents) {
            if (event.getType() == DataEvent.TYPE_CHANGED) {
                CastlistWatchSync.applyState(getApplicationContext(), event.getDataItem().freeze());
            }
        }
    }
}
