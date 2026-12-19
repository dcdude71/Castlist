package de.danoeh.antennapod.ui.screen.playlist;

import android.content.Context;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.pm.ShortcutInfoCompat;
import androidx.core.content.pm.ShortcutManagerCompat;
import androidx.core.graphics.drawable.IconCompat;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.event.FeedItemEvent;
import de.danoeh.antennapod.event.FeedUpdateRunningEvent;
import de.danoeh.antennapod.event.PlaylistEvent;
import de.danoeh.antennapod.event.PlaylistTransitionEvent;
import de.danoeh.antennapod.model.playlist.Playlist;
import de.danoeh.antennapod.storage.database.PlaylistCatalog;
import de.danoeh.antennapod.storage.preferences.WatchSyncPreferences;
import de.danoeh.antennapod.ui.appstartintent.PlaylistPlayStarter;
import de.danoeh.antennapod.ui.widget.PlaylistWidget;
import io.reactivex.rxjava3.schedulers.Schedulers;

public final class PlaylistShortcuts {
    private static final String TAG = "PlaylistShortcuts";
    private static final String ID_PREFIX = "playlist_";
    private static final String ID_ALL_PLAYLISTS = "all_playlists";
    private static final int MAX_DYNAMIC_SHORTCUTS = 4;
    private static final long CHECK_DELAY_MS = 1000;
    private static boolean registered = false;

    private final Context context;
    private final PlaylistChangeDispatcher dispatcher;
    private final AtomicBoolean checkPending = new AtomicBoolean(false);

    private PlaylistShortcuts(@NonNull Context context) {
        this.context = context;
        this.dispatcher = new PlaylistChangeDispatcher(context, new PlaylistChangeDispatcher.Listener() {
            @Override
            public void onPlaylistsChanged() {
                update(context);
                onSummariesChanged();
            }

            @Override
            public void onSummariesChanged() {
                PlaylistWidget.refresh(context);
                if (WatchSyncPreferences.isEnabled(context)) {
                    WatchSyncPreferences.push(context, false);
                }
            }

            @Override
            public boolean wantsSummaries() {
                return PlaylistWidget.hasWidgets(context) || WatchSyncPreferences.isEnabled(context);
            }
        });
    }

    private void requestCheck() {
        if (checkPending.compareAndSet(false, true)) {
            Schedulers.io().scheduleDirect(() -> {
                checkPending.set(false);
                try {
                    dispatcher.check();
                } catch (RuntimeException e) {
                    Log.e(TAG, Log.getStackTraceString(e));
                }
            }, CHECK_DELAY_MS, TimeUnit.MILLISECONDS);
        }
    }

    public static synchronized void register(@NonNull Context context) {
        if (registered) {
            return;
        }
        registered = true;
        Context appContext = context.getApplicationContext();
        PlaylistShortcuts shortcuts = new PlaylistShortcuts(appContext);
        EventBus.getDefault().register(shortcuts);
        shortcuts.requestCheck();
    }

    static boolean pin(@NonNull Context context, @NonNull Playlist playlist) {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            return false;
        }
        return ShortcutManagerCompat.requestPinShortcut(context, build(context, playlist, 0), null);
    }

    static boolean pinAllPlaylists(@NonNull Context context) {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
            return false;
        }
        String label = context.getString(R.string.playlists_all);
        ShortcutInfoCompat shortcut = new ShortcutInfoCompat.Builder(context, ID_ALL_PLAYLISTS)
                .setShortLabel(label)
                .setLongLabel(label)
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_mix_playlist))
                .setIntent(PlaylistPlayStarter.getIntent(context, PlaylistPlayStarter.ALL_PLAYLISTS))
                .build();
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null);
    }

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    public void onPlaylistEvent(PlaylistEvent event) {
        requestCheck();
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onPlaylistTransition(PlaylistTransitionEvent event) {
        String message = event.nextPlaylistName == null ? context.getString(R.string.playlist_finished)
                : context.getString(R.string.playlist_now_playing, event.nextPlaylistName);
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
    }

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    public void onFeedItemEvent(FeedItemEvent event) {
        requestCheck();
    }

    @Subscribe(threadMode = ThreadMode.BACKGROUND)
    public void onFeedUpdateRunningEvent(FeedUpdateRunningEvent event) {
        if (!event.isFeedUpdateRunning) {
            requestCheck();
        }
    }

    private static void update(@NonNull Context context) {
        try {
            List<Playlist> playlists = PlaylistCatalog.getInstance().getPlaylists();
            List<ShortcutInfoCompat> shortcuts = new ArrayList<>();
            Set<String> ids = new HashSet<>();
            for (int i = 0; i < playlists.size(); i++) {
                ShortcutInfoCompat shortcut = build(context, playlists.get(i), i);
                shortcuts.add(shortcut);
                ids.add(shortcut.getId());
            }
            List<ShortcutInfoCompat> dynamic = shortcuts.subList(0, Math.min(MAX_DYNAMIC_SHORTCUTS, shortcuts.size()));
            ShortcutManagerCompat.setDynamicShortcuts(context, new ArrayList<>(dynamic));
            ShortcutManagerCompat.updateShortcuts(context, shortcuts);

            List<String> removed = new ArrayList<>();
            for (ShortcutInfoCompat pinned : ShortcutManagerCompat.getShortcuts(context,
                    ShortcutManagerCompat.FLAG_MATCH_PINNED)) {
                if (pinned.getId().startsWith(ID_PREFIX) && !ids.contains(pinned.getId())) {
                    removed.add(pinned.getId());
                }
            }
            if (!removed.isEmpty()) {
                ShortcutManagerCompat.disableShortcuts(context, removed,
                        context.getString(R.string.playlist_no_longer_exists));
            }
        } catch (RuntimeException e) {
            Log.e(TAG, Log.getStackTraceString(e));
        }
    }

    @NonNull
    private static ShortcutInfoCompat build(@NonNull Context context, @NonNull Playlist playlist, int rank) {
        return new ShortcutInfoCompat.Builder(context, ID_PREFIX + playlist.getId())
                .setShortLabel(playlist.getName())
                .setLongLabel(playlist.getName())
                .setIcon(IconCompat.createWithResource(context, R.drawable.ic_shortcut_mix_playlist))
                .setIntent(PlaylistPlayStarter.getIntent(context, playlist.getId()))
                .setRank(rank)
                .build();
    }
}
