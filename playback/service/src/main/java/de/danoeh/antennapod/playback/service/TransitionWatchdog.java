package de.danoeh.antennapod.playback.service;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.session.MediaSession;

/**
 * Sometimes the next episode is loaded but does not start, without an error: the player gives up audio focus
 * and does not ask for it again until the user presses pause and play. Do the same here.
 */
final class TransitionWatchdog implements Player.Listener {
    private static final long CHECK_DELAY_MS = 5000;
    private static final long RETRY_DELAY_MS = 2000;
    private static final int MAX_NUDGES = 2;
    private static final int MAX_RETRIES = 2;

    private final Context context;
    private final Player player;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable check = this::check;
    private boolean active = false;
    private int nudges = 0;
    private int retries = 0;
    private boolean waitingForFocus = false;
    @Nullable
    private NextEpisodeWakeLock wakeLock = null;
    @Nullable
    private NextEpisodeWakeLock retryWakeLock = null;

    TransitionWatchdog(@NonNull Context context, @NonNull Player player) {
        this.context = context;
        this.player = player;
        player.addListener(this);
    }

    void start() {
        cancel();
        active = true;
        nudges = 0;
        retries = 0;
        handler.postDelayed(check, CHECK_DELAY_MS);
    }

    void cancel() {
        active = false;
        waitingForFocus = false;
        handler.removeCallbacksAndMessages(null);
        releaseWakeLock();
        releaseRetryWakeLock();
    }

    void release() {
        cancel();
        player.removeListener(this);
    }

    boolean handleError(@NonNull PlaybackException error) {
        PlaybackDiagnostics.log(context, "Player error " + error.getErrorCodeName()
                + " on media " + (player.getCurrentMediaItem() != null
                ? player.getCurrentMediaItem().mediaId : "none")
                + " at " + player.getCurrentPosition() + " ms", error);
        if (!active || retries >= MAX_RETRIES) {
            cancel();
            return false;
        }
        retries++;
        releaseRetryWakeLock();
        retryWakeLock = NextEpisodeWakeLock.acquire(context);
        handler.postDelayed(() -> {
            releaseRetryWakeLock();
            if (!active || player.getPlaybackState() != Player.STATE_IDLE) {
                return;
            }
            PlaybackDiagnostics.log(context, "Retrying next episode, attempt " + retries);
            player.prepare();
            player.play();
        }, RETRY_DELAY_MS);
        return true;
    }

    void onCommand(@NonNull String command, @Nullable MediaSession session) {
        if (!active) {
            return;
        }
        MediaSession.ControllerInfo controller = session != null ? session.getControllerForCurrentRequest() : null;
        PlaybackDiagnostics.log(context, "Command " + command + " while starting next episode, from "
                + (controller != null ? controller.getPackageName() : "the app itself"));
    }

    @Override
    public void onIsPlayingChanged(boolean isPlaying) {
        if (isPlaying && active) {
            PlaybackDiagnostics.log(context, "Next episode playing");
            cancel();
        }
    }

    @Override
    public void onPlaybackStateChanged(int playbackState) {
        if (active) {
            PlaybackDiagnostics.log(context, "State " + stateName(playbackState) + " while starting next episode");
        }
    }

    @Override
    public void onPlayWhenReadyChanged(boolean playWhenReady, int reason) {
        if (active) {
            PlaybackDiagnostics.log(context, (playWhenReady ? "Play" : "Paused")
                    + " while starting next episode, reason " + reason);
        }
    }

    @Override
    public void onPlaybackSuppressionReasonChanged(int playbackSuppressionReason) {
        if (!active) {
            return;
        }
        PlaybackDiagnostics.log(context, "Suppression reason " + playbackSuppressionReason
                + " while starting next episode");
        if (waitingForFocus && playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
            waitingForFocus = false;
            releaseWakeLock();
            wakeLock = NextEpisodeWakeLock.acquire(context);
            handler.postDelayed(check, CHECK_DELAY_MS);
        }
    }

    private void check() {
        releaseWakeLock();
        if (!active) {
            return;
        }
        if (player.isPlaying()) {
            cancel();
            return;
        }
        String state = "state " + stateName(player.getPlaybackState())
                + ", playWhenReady " + player.getPlayWhenReady()
                + ", suppression " + player.getPlaybackSuppressionReason();
        if (!player.getPlayWhenReady()) {
            PlaybackDiagnostics.log(context, "Next episode paused by request, not retrying (" + state + ")");
            cancel();
            return;
        }
        if (player.getPlaybackSuppressionReason() != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
            // Another app has audio focus for now (call, navigation), playback resumes when it is done
            PlaybackDiagnostics.log(context, "Next episode waiting for audio focus (" + state + ")");
            waitingForFocus = true;
            return;
        }
        if (nudges >= MAX_NUDGES) {
            PlaybackDiagnostics.log(context, "Next episode still not playing, giving up (" + state + ")");
            cancel();
            return;
        }
        nudges++;
        PlaybackDiagnostics.log(context, "Next episode not playing, nudge " + nudges + " (" + state + ")");
        wakeLock = NextEpisodeWakeLock.acquire(context);
        if (player.getPlaybackState() == Player.STATE_IDLE) {
            player.prepare();
        }
        // Toggling makes the player request audio focus again
        player.setPlayWhenReady(false);
        player.setPlayWhenReady(true);
        handler.postDelayed(check, CHECK_DELAY_MS);
    }

    private void releaseWakeLock() {
        if (wakeLock != null) {
            wakeLock.release();
            wakeLock = null;
        }
    }

    private void releaseRetryWakeLock() {
        if (retryWakeLock != null) {
            retryWakeLock.release();
            retryWakeLock = null;
        }
    }

    @NonNull
    private static String stateName(int playbackState) {
        switch (playbackState) {
            case Player.STATE_IDLE:
                return "idle";
            case Player.STATE_BUFFERING:
                return "buffering";
            case Player.STATE_READY:
                return "ready";
            case Player.STATE_ENDED:
                return "ended";
            default:
                return String.valueOf(playbackState);
        }
    }
}
