package de.danoeh.antennapod.ui.screen.playback.audio;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.ui.common.ThemeUtils;

public class IndustrialSeekBar extends ChapterSeekBar {
    private static final int INTERVALS = 48;
    private static final int INTERVALS_PER_LONG_LINE = 6;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float dp = getResources().getDisplayMetrics().density;
    @Nullable
    private float[] chapterStarts;

    public IndustrialSeekBar(Context context) {
        super(context);
    }

    public IndustrialSeekBar(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public IndustrialSeekBar(Context context, AttributeSet attrs, int defStyle) {
        super(context, attrs, defStyle);
    }

    @Override
    public void setDividerPos(@Nullable float[] dividerPos) {
        chapterStarts = dividerPos;
        super.setDividerPos(dividerPos);
    }

    @Override
    protected synchronized void onDraw(Canvas canvas) {
        float left = getPaddingLeft();
        float width = getWidth() - getPaddingLeft() - getPaddingRight();
        float base = getHeight() / 2f + 5 * dp;

        paint.setColor(ThemeUtils.getColorFromAttr(getContext(), android.R.attr.textColorSecondary));
        for (int i = 0; i <= INTERVALS; i++) {
            boolean isLong = i % INTERVALS_PER_LONG_LINE == 0;
            paint.setStrokeWidth((isLong ? 1.6f : 1.1f) * dp);
            float x = left + width * i / INTERVALS;
            canvas.drawLine(x, base, x, base - (isLong ? 10 : 5.5f) * dp, paint);
        }

        if (chapterStarts != null) {
            paint.setColor(ThemeUtils.getColorFromAttr(getContext(), android.R.attr.textColorPrimary));
            for (float start : chapterStarts) {
                if (start > 0 && start < 1) {
                    drawTriangle(canvas, left + width * start, base - 14 * dp, 4, -6);
                }
            }
        }

        paint.setColor(ContextCompat.getColor(getContext(), R.color.industrial_marker));
        paint.setStrokeWidth(2 * dp);
        float x = left + width * getProgress() / getMax();
        canvas.drawLine(x, base + dp, x, base - 12 * dp, paint);
        drawTriangle(canvas, x, base + dp, isPressed() ? 8 : 6, isPressed() ? 12 : 10);
    }

    private void drawTriangle(Canvas canvas, float x, float tip, float halfWidth, float height) {
        path.reset();
        path.moveTo(x, tip);
        path.lineTo(x + halfWidth * dp, tip + height * dp);
        path.lineTo(x - halfWidth * dp, tip + height * dp);
        path.close();
        canvas.drawPath(path, paint);
    }
}
