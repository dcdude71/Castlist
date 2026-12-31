package de.danoeh.antennapod.ui.screen.playlist;

import android.app.Activity;
import android.app.Application;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ListView;

import androidx.appcompat.app.AlertDialog;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.model.feed.FeedItem;
import de.danoeh.antennapod.model.playlist.Playlist;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(application = Application.class, qualifiers = "w411dp-h914dp-420dpi")
public class AddToPlaylistDialogTest {
    private static final int WIDTH = 900;
    private static final int MAX_HEIGHT = 1700;

    @Test
    public void testButtonsVisibleWithFewPlaylists() {
        assertButtonsVisible(showDialog(2));
    }

    @Test
    public void testButtonsVisibleWithManyPlaylists() {
        assertButtonsVisible(showDialog(40));
    }

    @Test
    public void testChecksMatchPlaylists() {
        ListView list = showDialog(3).getListView();
        assertFalse(list.isItemChecked(0));
        assertTrue(list.isItemChecked(1));
        assertFalse(list.isItemChecked(2));
        assertEquals("Playlist 0", list.getItemAtPosition(0));
        assertFalse("The hint must not be selectable", list.getAdapter().isEnabled(3));
    }

    private static AlertDialog showDialog(int count) {
        Activity activity = Robolectric.buildActivity(Activity.class).get();
        activity.setTheme(R.style.Theme_AntennaPod_Light);
        List<Playlist> playlists = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Playlist playlist = new Playlist("Playlist " + i);
            playlist.setId(i + 1);
            playlists.add(playlist);
        }
        AlertDialog dialog = AddToPlaylistDialog.createChoices(activity,
                Collections.singletonList(new FeedItem()), playlists, Collections.singleton(2L));
        dialog.create();
        View panel = dialog.findViewById(androidx.appcompat.R.id.parentPanel);
        panel.measure(View.MeasureSpec.makeMeasureSpec(WIDTH, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(MAX_HEIGHT, View.MeasureSpec.AT_MOST));
        panel.layout(0, 0, panel.getMeasuredWidth(), panel.getMeasuredHeight());
        return dialog;
    }

    private static void assertButtonsVisible(AlertDialog dialog) {
        ViewGroup panel = dialog.findViewById(androidx.appcompat.R.id.parentPanel);
        for (int which : new int[] {AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE,
                AlertDialog.BUTTON_NEUTRAL}) {
            Button button = dialog.getButton(which);
            Rect bounds = new Rect(0, 0, button.getWidth(), button.getHeight());
            panel.offsetDescendantRectToMyCoords(button, bounds);
            assertTrue("Button has no height: " + button.getText(), button.getHeight() > 0);
            assertTrue("Button cut off: " + button.getText() + " " + bounds + " in " + panel.getHeight(),
                    bounds.bottom <= panel.getHeight());
        }
    }
}
