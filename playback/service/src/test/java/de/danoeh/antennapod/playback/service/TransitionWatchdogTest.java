package de.danoeh.antennapod.playback.service;

import android.content.Context;
import android.os.Looper;
import android.os.PowerManager;

import androidx.annotation.NonNull;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.SimpleBasePlayer;
import androidx.media3.common.util.UnstableApi;

import com.google.common.collect.ImmutableList;
import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowLooper;
import org.robolectric.shadows.ShadowPowerManager;

import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@UnstableApi
@RunWith(RobolectricTestRunner.class)
public class TransitionWatchdogTest {
    private TestPlayer player;
    private TransitionWatchdog watchdog;

    @Before
    public void setUp() {
        Context context = RuntimeEnvironment.getApplication();
        player = new TestPlayer();
        watchdog = new TransitionWatchdog(context, player);
    }

    @After
    public void tearDown() {
        watchdog.release();
    }

    @Test
    public void nextEpisodePlayingInTimeIsLeftAlone() {
        startingNextEpisode(Player.STATE_BUFFERING);
        advance(2);
        player.change(state -> state.setPlaybackState(Player.STATE_READY));
        advance(20);

        assertEquals(0, player.nudges);
        assertEquals(0, player.prepares);
    }

    @Test
    public void stuckNextEpisodeIsNudgedTwiceThenLeft() {
        startingNextEpisode(Player.STATE_IDLE);

        advance(5);
        assertEquals(1, player.nudges);
        assertEquals(1, player.prepares);
        assertTrue(player.playWhenReady());

        advance(5);
        assertEquals(2, player.nudges);

        advance(30);
        assertEquals(2, player.nudges);
        assertFalse(wakeLockHeld());
    }

    @Test
    public void pauseDuringTheSwitchIsRespected() {
        startingNextEpisode(Player.STATE_BUFFERING);
        player.change(state -> state.setPlayWhenReady(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST));

        advance(30);

        assertEquals(0, player.nudges);
        assertFalse(player.playWhenReady());
    }

    @Test
    public void callDuringTheSwitchWaitsWithoutCheckingThenChecksOnce() {
        startingNextEpisode(Player.STATE_BUFFERING);
        player.change(state -> state.setPlaybackSuppressionReason(
                Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS));

        advance(5);
        assertFalse(wakeLockHeld());
        assertEquals(Duration.ZERO, ShadowLooper.shadowMainLooper().getNextScheduledTaskTime());
        advance(600);
        assertEquals(0, player.nudges);

        player.change(state -> state.setPlaybackSuppressionReason(Player.PLAYBACK_SUPPRESSION_REASON_NONE));
        assertTrue(wakeLockHeld());
        advance(5);

        assertEquals(1, player.nudges);
    }

    @Test
    public void callEndingAndEpisodePlayingNeedsNoNudge() {
        startingNextEpisode(Player.STATE_READY);
        player.change(state -> state.setPlaybackSuppressionReason(
                Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS));
        advance(60);

        player.change(state -> state.setPlaybackSuppressionReason(Player.PLAYBACK_SUPPRESSION_REASON_NONE));
        advance(30);

        assertEquals(0, player.nudges);
    }

    @Test
    public void errorDuringTheSwitchIsRetriedTwice() {
        startingNextEpisode(Player.STATE_BUFFERING);
        player.change(state -> state.setPlaybackState(Player.STATE_IDLE));

        assertTrue(watchdog.handleError(error()));
        advance(2);
        assertEquals(1, player.prepares);

        player.change(state -> state.setPlaybackState(Player.STATE_IDLE));
        assertTrue(watchdog.handleError(error()));
        advance(2);
        assertEquals(2, player.prepares);

        player.change(state -> state.setPlaybackState(Player.STATE_IDLE));
        assertFalse(watchdog.handleError(error()));
        advance(30);
        assertEquals(2, player.prepares);
    }

    @Test
    public void skipDuringARetryReleasesTheWakeLock() {
        startingNextEpisode(Player.STATE_IDLE);
        assertTrue(watchdog.handleError(error()));
        assertTrue(wakeLockHeld());

        watchdog.cancel();

        assertFalse(wakeLockHeld());
        advance(30);
        assertEquals(0, player.prepares);
    }

    @Test
    public void errorOutsideASwitchIsNotHandled() {
        assertFalse(watchdog.handleError(error()));
    }

    @Test
    public void cancelledSwitchIsNotChecked() {
        startingNextEpisode(Player.STATE_IDLE);
        watchdog.cancel();

        advance(30);

        assertEquals(0, player.nudges);
        assertFalse(wakeLockHeld());
    }

    private void startingNextEpisode(int playbackState) {
        player.change(state -> state
                .setPlayWhenReady(true, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                .setPlaybackState(playbackState));
        watchdog.start();
    }

    private static void advance(int seconds) {
        ShadowLooper.idleMainLooper(seconds, TimeUnit.SECONDS);
    }

    private static boolean wakeLockHeld() {
        PowerManager.WakeLock wakeLock = ShadowPowerManager.getLatestWakeLock();
        return wakeLock != null && wakeLock.isHeld();
    }

    @NonNull
    private static PlaybackException error() {
        return new PlaybackException("Test", null, PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND);
    }

    private static final class TestPlayer extends SimpleBasePlayer {
        int nudges = 0;
        int prepares = 0;
        private State state = new State.Builder()
                .setAvailableCommands(new Commands.Builder().addAllCommands().build())
                .setPlaylist(ImmutableList.of(new MediaItemData.Builder("episode")
                        .setMediaItem(MediaItem.fromUri("https://example.com/episode.mp3")).build()))
                .build();

        TestPlayer() {
            super(Looper.getMainLooper());
        }

        void change(@NonNull UnaryOperator<State.Builder> update) {
            state = update.apply(state.buildUpon()).build();
            invalidateState();
            ShadowLooper.idleMainLooper();
        }

        boolean playWhenReady() {
            return state.playWhenReady;
        }

        @NonNull
        @Override
        protected State getState() {
            return state;
        }

        @NonNull
        @Override
        protected ListenableFuture<?> handleSetPlayWhenReady(boolean playWhenReady) {
            if (!playWhenReady) {
                nudges++;
            }
            state = state.buildUpon()
                    .setPlayWhenReady(playWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                    .build();
            return Futures.immediateVoidFuture();
        }

        @NonNull
        @Override
        protected ListenableFuture<?> handlePrepare() {
            prepares++;
            state = state.buildUpon().setPlaybackState(Player.STATE_BUFFERING).build();
            return Futures.immediateVoidFuture();
        }
    }
}
