package de.danoeh.antennapod.ui.screen.playlist;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import org.greenrobot.eventbus.EventBus;
import org.greenrobot.eventbus.Subscribe;
import org.greenrobot.eventbus.ThreadMode;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.actionbutton.ItemActionButton;
import de.danoeh.antennapod.actionbutton.PlayActionButton;
import de.danoeh.antennapod.actionbutton.StreamActionButton;
import de.danoeh.antennapod.event.PlayerStatusEvent;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.playback.service.PlaybackServiceInterface;
import de.danoeh.antennapod.storage.database.PlaylistSession;
import de.danoeh.antennapod.storage.database.PlaylistCatalog;
import de.danoeh.antennapod.storage.preferences.PlaybackPreferences;
import de.danoeh.antennapod.ui.appstartintent.PlaylistPlayStarter;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.disposables.Disposable;
import io.reactivex.rxjava3.schedulers.Schedulers;

public class PlaylistPlayActivity extends Activity {
    private static final String TAG = "PlaylistPlayActivity";
    private static final int MISSING = 0;
    private static final int EMPTY = 1;
    private static final int READY = 2;
    private static final int EMPTY_ALL = 3;

    private static final long MAX_WAIT_MS = 10000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Disposable disposable;
    private long startedMediaId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        long requestedId = getIntent().getLongExtra(PlaylistPlayStarter.EXTRA_PLAYLIST_ID,
                PlaylistSession.NO_PLAYLIST);
        final FeedItem[] first = new FeedItem[1];
        disposable = Single.fromCallable(() -> {
            if (requestedId != PlaylistPlayStarter.ALL_PLAYLISTS
                    && PlaylistCatalog.getInstance().getPlaylist(requestedId) == null) {
                return MISSING;
            }
            first[0] = PlaylistSession.begin(this, requestedId);
            if (first[0] != null) {
                return READY;
            }
            return requestedId == PlaylistPlayStarter.ALL_PLAYLISTS ? EMPTY_ALL : EMPTY;
        })
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(result -> {
                    if (result == READY) {
                        ItemActionButton button = first[0].getMedia().isDownloaded()
                                ? new PlayActionButton(first[0]) : new StreamActionButton(first[0]);
                        button.onClick(this);
                        waitForPlayback(first[0].getMedia().getId());
                        return;
                    } else {
                        int message = R.string.playlist_episodes_empty_title;
                        if (result == MISSING) {
                            message = R.string.playlist_no_longer_exists;
                        } else if (result == EMPTY_ALL) {
                            message = R.string.playlists_nothing_to_play;
                        }
                        Toast.makeText(getApplicationContext(), message, Toast.LENGTH_SHORT).show();
                    }
                    finish();
                }, error -> {
                    Log.e(TAG, Log.getStackTraceString(error));
                    finish();
                });
    }

    private void waitForPlayback(long mediaId) {
        startedMediaId = mediaId;
        EventBus.getDefault().register(this);
        handler.postDelayed(this::finish, MAX_WAIT_MS);
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    public void onPlayerStatusChanged(PlayerStatusEvent event) {
        if (PlaybackServiceInterface.isPlaying
                && PlaybackPreferences.getCurrentlyPlayingFeedMediaId() == startedMediaId) {
            finish();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        EventBus.getDefault().unregister(this);
        if (disposable != null) {
            disposable.dispose();
        }
    }
}
