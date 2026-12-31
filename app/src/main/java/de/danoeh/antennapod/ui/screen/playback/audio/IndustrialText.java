package de.danoeh.antennapod.ui.screen.playback.audio;

import android.graphics.Typeface;
import android.text.Editable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.FontRes;
import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;
import androidx.core.content.res.ResourcesCompat;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import de.danoeh.antennapod.R;

final class IndustrialText {
    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZÆŒØŁĐÞªº";
    private static final Set<Integer> MARKS = new HashSet<>(Arrays.asList(0x300, 0x301, 0x302, 0x303, 0x304,
            0x306, 0x307, 0x308, 0x30A, 0x30B, 0x30C, 0x326, 0x327, 0x328));
    private static final int[] TITLE_SIZES_SP = {27, 23, 20};
    private static final int TITLE_LINES = 2;
    private static final int LONG_TITLE_LINES = 3;

    private IndustrialText() {
    }

    @VisibleForTesting
    static boolean canEngrave(@NonNull CharSequence text) {
        String letters = Normalizer.normalize(text.toString().toUpperCase(Locale.ROOT), Normalizer.Form.NFD);
        for (int i = 0; i < letters.length(); ) {
            int c = letters.codePointAt(i);
            i += Character.charCount(c);
            boolean mark = Character.getType(c) == Character.NON_SPACING_MARK && c < 0xFE00;
            if (mark && !MARKS.contains(c) || Character.isLetter(c) && LETTERS.indexOf(c) < 0) {
                return false;
            }
        }
        return true;
    }

    static void engraveAll(@NonNull View view) {
        if (view instanceof TextView) {
            engrave((TextView) view, R.font.industrial_regular, Typeface.DEFAULT);
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                engraveAll(group.getChildAt(i));
            }
        }
    }

    static void engrave(@NonNull TextView view, @FontRes int font, @NonNull Typeface fallback) {
        Typeface engraved = ResourcesCompat.getFont(view.getContext(), font);
        onTextChanged(view, () -> {
            Typeface wanted = canEngrave(view.getText()) ? engraved : fallback;
            if (view.getTypeface() != wanted) {
                view.setTypeface(wanted);
            }
        });
    }

    static void fitTitle(@NonNull TextView view) {
        Runnable fit = () -> fitTitleToWidth(view);
        onTextChanged(view, fit);
        view.addOnLayoutChangeListener((v, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            if (right - left != oldRight - oldLeft) {
                view.post(fit);
            }
        });
    }

    private static void fitTitleToWidth(TextView view) {
        int width = view.getWidth() - view.getPaddingLeft() - view.getPaddingRight();
        if (width <= 0) {
            return;
        }
        TextPaint paint = new TextPaint(view.getPaint());
        int size = 0;
        int lines = Integer.MAX_VALUE;
        for (int candidate : TITLE_SIZES_SP) {
            size = candidate;
            paint.setTextSize(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size,
                    view.getResources().getDisplayMetrics()));
            lines = new StaticLayout(view.getText(), paint, width, Layout.Alignment.ALIGN_CENTER, 1, 0, true)
                    .getLineCount();
            if (lines <= TITLE_LINES) {
                break;
            }
        }
        view.setMaxLines(lines <= TITLE_LINES ? TITLE_LINES : LONG_TITLE_LINES);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, size);
    }

    private static void onTextChanged(TextView view, Runnable action) {
        action.run();
        view.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                action.run();
            }
        });
    }
}
