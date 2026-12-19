package de.danoeh.antennapod.playback.service;

import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
public class PlaybackDiagnosticsTest {
    private Context context;
    private File logFile;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        logFile = new File(context.getExternalFilesDir(null), "playback-log.txt");
        logFile.delete();
    }

    @Test
    public void writesNothingByDefault() throws Exception {
        PlaybackDiagnostics.log(context, "Episode 1 ended");
        PlaybackDiagnostics.flush();
        assertFalse(logFile.exists());
    }

    @Test
    public void writesWhenTurnedOn() throws Exception {
        context.getSharedPreferences(context.getPackageName() + "_preferences", Context.MODE_PRIVATE).edit()
                .putBoolean(PlaybackDiagnostics.PREF_PLAYBACK_LOG, true).commit();
        PlaybackDiagnostics.log(context, "Episode 1 ended");
        PlaybackDiagnostics.flush();
        assertTrue(new String(Files.readAllBytes(logFile.toPath()), StandardCharsets.UTF_8)
                .contains("Episode 1 ended"));
    }
}
