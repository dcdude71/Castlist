package de.danoeh.antennapod.ui.screen.playback.audio;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.view.ContextThemeWrapper;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.graphics.ColorUtils;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.databinding.CoverFragmentBinding;
import de.danoeh.antennapod.ui.common.ThemeUtils;

final class IndustrialStyle {
    private static final int MAX_COVER_SIZE_DP = 300;
    static final int COVER_CORNER_RADIUS_DP = 12;
    private static final int MIN_COVER_SIZE_DP = 72;
    private static final int NOTES_MARGIN_DP = 12;
    private static final int NOTES_PADDING_DP = 8;
    private static final int PAUSED_SHADE = 0x59000000;

    private IndustrialStyle() {
    }

    @NonNull
    static Context wrap(@NonNull Context context) {
        return new ContextThemeWrapper(context, isDark(context)
                ? R.style.ThemeOverlay_Castlist_Industrial_Black : R.style.ThemeOverlay_Castlist_Industrial_Silver);
    }

    private static boolean isDark(Context context) {
        int background = ThemeUtils.getColorFromAttr(context, android.R.attr.colorBackground);
        return ColorUtils.calculateLuminance(background) < 0.5;
    }

    static void setupPlayer(@NonNull View root) {
        Context context = root.getContext();
        boolean dark = isDark(context);
        float density = context.getResources().getDisplayMetrics().density;
        setupBody((ViewGroup) root, dark, density);
        for (int id : new int[] {R.id.butRev, R.id.butFF}) {
            root.findViewById(id).setBackground(
                    pressable(context, new IndustrialDrawables.FlushButton(dark, density, false), 0));
        }
        for (int id : new int[] {R.id.butPlaybackSpeed, R.id.butSleepTimer, R.id.butSkip, R.id.butShownotes}) {
            root.findViewById(id).setBackground(
                    pressable(context, new IndustrialDrawables.FlushButton(dark, density, true), 0));
        }
        View play = root.findViewById(R.id.butPlay);
        int padding = play.getPaddingLeft();
        play.setBackground(pressable(context, new IndustrialDrawables.ShutterButton(dark, density),
                dp(context, IndustrialDrawables.SHADOW_DP)));
        play.setPadding(padding, padding - dp(context, 1), padding, padding + dp(context, 1));
        IndustrialText.engraveAll(root.findViewById(R.id.playtime_layout));
    }

    private static void setupBody(ViewGroup root, boolean dark, float density) {
        IndustrialDrawables.Body body = new IndustrialDrawables.Body(dark, density,
                ThemeUtils.getColorFromAttr(root.getContext(), R.attr.colorSurfaceContainer));
        root.setBackground(body);
        View play = root.findViewById(R.id.butPlay);
        root.findViewById(R.id.playtime_layout).addOnLayoutChangeListener((v, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> {
            if (root.getHeight() > 0) {
                Rect position = new Rect(0, 0, play.getWidth(), play.getHeight());
                root.offsetDescendantRectToMyCoords(play, position);
                body.setFadeStart(position.exactCenterY() / root.getHeight());
            }
        });
    }

    private static Drawable pressable(Context context, Drawable content, int inset) {
        GradientDrawable mask = new GradientDrawable();
        mask.setShape(GradientDrawable.OVAL);
        mask.setColor(Color.WHITE);
        return new RippleDrawable(ColorStateList.valueOf(ThemeUtils.getColorFromAttr(context,
                androidx.appcompat.R.attr.colorControlHighlight)), content, new InsetDrawable(mask, inset));
    }

    static void styleCover(@NonNull CoverFragmentBinding binding) {
        Context context = binding.getRoot().getContext();
        boolean dark = isDark(context);
        float density = context.getResources().getDisplayMetrics().density;
        binding.getRoot().setPadding(0, 0, 0, 0);
        styleArtwork(binding, dark, density);

        final int ink = ThemeUtils.getColorFromAttr(context, android.R.attr.textColorPrimary);
        ViewGroup textContainer = binding.coverFragmentTextContainer;
        textContainer.setPadding(dp(context, 20), 0, dp(context, 20), 0);
        textContainer.removeView(binding.txtvEpisodeTitle);
        textContainer.addView(binding.txtvEpisodeTitle, 0);

        TextView title = binding.txtvEpisodeTitle;
        IndustrialText.engrave(title, R.font.industrial_bold, Typeface.DEFAULT_BOLD);
        IndustrialText.fitTitle(title);
        title.setShadowLayer(0.01f, 0, density, dark ? 0x2EFFFFFF : 0xBFFFFFFF);
        ((LinearLayout.LayoutParams) title.getLayoutParams()).bottomMargin = 0;

        TextView podcast = binding.txtvPodcastTitle;
        podcast.setTextColor(ThemeUtils.getColorFromAttr(context, androidx.appcompat.R.attr.colorPrimary));
        podcast.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        IndustrialText.engrave(podcast, R.font.industrial_regular, Typeface.DEFAULT);

        TextView playlist = new TextView(context);
        playlist.setId(R.id.playlistLine);
        playlist.setGravity(Gravity.CENTER_HORIZONTAL);
        playlist.setTextColor(ThemeUtils.getColorFromAttr(context, android.R.attr.textColorSecondary));
        playlist.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        playlist.setSingleLine(true);
        playlist.setEllipsize(TextUtils.TruncateAt.END);
        playlist.setVisibility(View.GONE);
        IndustrialText.engrave(playlist, R.font.industrial_regular, Typeface.DEFAULT);
        textContainer.addView(playlist, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        binding.openDescription.setVisibility(View.GONE);
        binding.chapterButton.setBackground(null);
        binding.chaptersLabel.setTextColor(ink);
        binding.chaptersLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        IndustrialText.engrave(binding.chaptersLabel, R.font.industrial_regular, Typeface.DEFAULT);
        binding.butPrevChapter.setColorFilter(ink);
        binding.butNextChapter.setColorFilter(ink);
    }

    private static void styleArtwork(CoverFragmentBinding binding, boolean dark, float density) {
        Context context = binding.getRoot().getContext();
        ConstraintLayout.LayoutParams params = (ConstraintLayout.LayoutParams) binding.imgvCover.getLayoutParams();
        params.matchConstraintMaxWidth = dp(context, MAX_COVER_SIZE_DP);
        params.matchConstraintMaxHeight = dp(context, MAX_COVER_SIZE_DP);
        binding.imgvCover.setLayoutParams(params);
        int inset = dp(context, IndustrialDrawables.SHADOW_DP + IndustrialDrawables.FRAME_WIDTH_DP);
        binding.imgvCover.setBackground(new IndustrialDrawables.CoverFrame(dark, density));
        binding.imgvCover.setPadding(inset, inset, inset, inset);
        int minSize = dp(context, MIN_COVER_SIZE_DP);
        binding.imgvCover.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight,
                oldBottom) -> v.setAlpha(bottom - top < minSize ? 0 : 1));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(context, COVER_CORNER_RADIUS_DP));
        binding.imgvCover.setForeground(new RippleDrawable(ColorStateList.valueOf(ThemeUtils.getColorFromAttr(context,
                androidx.appcompat.R.attr.colorControlHighlight)), null, new InsetDrawable(mask, inset)));
    }

    static void updateCover(@NonNull CoverFragmentBinding binding, boolean playing) {
        if (playing) {
            binding.imgvCover.clearColorFilter();
        } else {
            binding.imgvCover.setColorFilter(PAUSED_SHADE);
        }
    }

    static void styleDescription(@NonNull View root) {
        Context context = root.getContext();
        float density = context.getResources().getDisplayMetrics().density;
        int margin = dp(context, NOTES_MARGIN_DP);
        int padding = margin + dp(context, NOTES_PADDING_DP);
        root.setBackground(new InsetDrawable(
                new IndustrialDrawables.NotesWindow(isDark(context), density), margin));
        root.setPadding(padding, padding, padding, padding);
        View notes = root.findViewById(R.id.webview);
        notes.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), 6 * density);
            }
        });
        notes.setClipToOutline(true);
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
