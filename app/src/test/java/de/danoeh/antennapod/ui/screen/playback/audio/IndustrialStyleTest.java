package de.danoeh.antennapod.ui.screen.playback.audio;

import android.app.Activity;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.res.ResourcesCompat;
import androidx.preference.PreferenceManager;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.databinding.CoverFragmentBinding;
import de.danoeh.antennapod.ui.common.ThemeUtils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application.class, qualifiers = "w443dp-h994dp-390dpi")
public class IndustrialStyleTest {
    private static final String TITLE = "L'intégrale - Les photos de l'été du 21 août 2026";
    private static final int[] BUTTONS = {R.id.butRev, R.id.butPlay, R.id.butFF, R.id.butPlaybackSpeed,
        R.id.butSleepTimer, R.id.butSkip, R.id.butShownotes};

    private Activity activity;

    @Before
    public void setUp() {
        startActivity(R.style.Theme_AntennaPod_Light);
        PreferenceManager.getDefaultSharedPreferences(activity).edit()
                .putString(PlayerStyle.PREF_PLAYER_STYLE, PlayerStyle.STYLE_INDUSTRIAL).commit();
    }

    private void startActivity(int theme) {
        ActivityController<AppCompatActivity> controller = Robolectric.buildActivity(AppCompatActivity.class);
        activity = controller.get();
        activity.setTheme(theme);
        controller.setup();
    }

    @Test
    public void testLatinTextIsEngraved() {
        assertTrue(IndustrialText.canEngrave(TITLE));
        assertTrue(IndustrialText.canEngrave("Où est-il ? «Œuvre» Łódź Çeşme Straße №1 🎧"));
        assertTrue(IndustrialText.canEngrave("00:46:52"));
    }

    @Test
    public void testOtherAlphabetsKeepNormalFont() {
        assertFalse(IndustrialText.canEngrave("写真の話"));
        assertFalse(IndustrialText.canEngrave("Подкаст 12"));
        assertFalse(IndustrialText.canEngrave("Photo フォト"));
        assertFalse(IndustrialText.canEngrave("Người Việt"));
    }

    @Test
    public void testFontFollowsText() {
        TextView view = new TextView(activity);
        IndustrialText.engrave(view, R.font.industrial_regular, Typeface.DEFAULT);
        view.setText(TITLE);
        assertEquals(ResourcesCompat.getFont(activity, R.font.industrial_regular), view.getTypeface());
        view.setText("Подкаст");
        assertEquals(Typeface.DEFAULT, view.getTypeface());
    }

    @Test
    public void testLongTitleGetsSmaller() {
        CoverFragmentBinding binding = createCover(TITLE);
        layout(binding.getRoot(), 1080, 1200);
        final float normal = binding.txtvEpisodeTitle.getTextSize();
        binding.txtvEpisodeTitle.setText(TITLE + " " + TITLE + " " + TITLE);
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertTrue(binding.txtvEpisodeTitle.getTextSize() < normal);
        assertEquals(3, binding.txtvEpisodeTitle.getMaxLines());
    }

    @Test
    public void testColoursFollowTheme() {
        int silver = createCover(TITLE).txtvEpisodeTitle.getCurrentTextColor();
        startActivity(R.style.Theme_AntennaPod_Dark);
        assertNotEquals(silver, createCover(TITLE).txtvEpisodeTitle.getCurrentTextColor());
    }

    @Test
    public void testButtonsFitOnClosedPhone() {
        assertButtonsVisible(createPlayer(false), 1080, 2150, "closed-silver");
        startActivity(R.style.Theme_AntennaPod_Dark);
        assertButtonsVisible(createPlayer(false), 1080, 2150, "closed-black");
    }

    @Test
    @Config(qualifiers = "w320dp-h568dp-320dpi")
    public void testButtonsFitOnSmallPhone() {
        assertButtonsVisible(createPlayer(false), 640, 976, "small");
    }

    @Test
    @Config(qualifiers = "w851dp-h882dp-390dpi")
    public void testButtonsFitOnOpenFold() {
        assertButtonsVisible(createPlayer(true), 2076, 1880, "open-silver");
        startActivity(R.style.Theme_AntennaPod_Dark);
        assertButtonsVisible(createPlayer(true), 2076, 1880, "open-black");
    }

    @Test
    public void testSilverFadesIntoBottomBar() {
        View root = createPlayer(false);
        layout(root, 1080, 2150);
        Bitmap bitmap = Bitmap.createBitmap(1080, 2150, Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        int bar = ThemeUtils.getColorFromAttr(activity, R.attr.colorSurfaceContainer);
        int bottom = bitmap.getPixel(5, 2149);
        assertEquals(Color.red(bar), Color.red(bottom), 2);
        assertEquals(Color.green(bar), Color.green(bottom), 2);
        assertEquals(Color.blue(bar), Color.blue(bottom), 2);
        assertTrue(Color.red(bitmap.getPixel(5, 1700)) < Color.red(bottom) - 20);
    }

    private View createPlayer(boolean wide) {
        LayoutInflater inflater = PlayerStyle.wrapInflater(LayoutInflater.from(activity));
        View root = inflater.inflate(PlayerStyle.getPlayerLayout(PlayerStyle.STYLE_INDUSTRIAL), null);
        IndustrialStyle.setupPlayer(root);
        IndustrialSeekBar seekBar = root.findViewById(R.id.sbPosition);
        seekBar.setDividerPos(new float[] {0, 0.09f, 0.34f, 0.61f, 0.88f});
        seekBar.setProgress(205);
        View pager = root.findViewById(R.id.pager);
        ViewGroup parent = (ViewGroup) pager.getParent();
        parent.removeView(pager);
        View cover = createCover(TITLE).getRoot();
        cover.setId(R.id.pager);
        parent.addView(cover, 0, pager.getLayoutParams());
        if (wide) {
            root.findViewById(R.id.descriptionPane).setVisibility(View.VISIBLE);
            root.findViewById(R.id.shownotesButtonContainer).setVisibility(View.GONE);
        }
        return root;
    }

    private CoverFragmentBinding createCover(String title) {
        CoverFragmentBinding binding = CoverFragmentBinding.inflate(
                PlayerStyle.wrapInflater(LayoutInflater.from(activity)));
        PlayerStyle.styleCover(binding);
        binding.txtvEpisodeTitle.setText(title);
        binding.txtvPodcastTitle.setText("Street Stories\u00A0・\u00A0Aug\u00A021");
        TextView playlist = binding.getRoot().findViewById(R.id.playlistLine);
        playlist.setText("Morning · 2 h 10 min left");
        playlist.setVisibility(View.VISIBLE);
        binding.chapterButton.setVisibility(View.VISIBLE);
        Bitmap art = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888);
        art.eraseColor(0xFFE8B45A);
        binding.imgvCover.setImageBitmap(art);
        return binding;
    }

    private void layout(View view, int width, int height) {
        activity.setContentView(view, new ViewGroup.LayoutParams(width, height));
        for (int i = 0; i < 3; i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertEquals(width, view.getWidth());
        assertEquals(height, view.getHeight());
    }

    private void assertButtonsVisible(View root, int width, int height, String name) {
        layout(root, width, height);
        root.draw(new Canvas(Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)));
        for (int id : BUTTONS) {
            View button = root.findViewById(id);
            if (button.isShown() || id != R.id.butShownotes) {
                Rect rect = new Rect(0, 0, button.getWidth(), button.getHeight());
                ((ViewGroup) root).offsetDescendantRectToMyCoords(button, rect);
                assertTrue(name + rect, rect.top >= 0 && rect.bottom <= height
                        && rect.left >= 0 && rect.right <= width && rect.width() > 0);
            }
        }
    }
}
