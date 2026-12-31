package de.danoeh.antennapod.ui.screen.playback.audio;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

final class IndustrialDrawables {
    static final int FRAME_WIDTH_DP = 8;
    static final int SHADOW_DP = 8;

    private IndustrialDrawables() {
    }

    private abstract static class Part extends Drawable {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final boolean dark;
        final float density;

        Part(boolean dark, float density) {
            this.dark = dark;
            this.density = density;
        }

        void fill(@ColorInt int silver, @ColorInt int black) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(dark ? black : silver);
        }

        void fill(float top, float bottom, @ColorInt int[] silver, @ColorInt int[] black) {
            int[] colors = dark ? black : silver;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.BLACK);
            paint.setShader(new LinearGradient(0, top, 0, bottom, colors, null, Shader.TileMode.CLAMP));
        }

        void circle(Canvas canvas, float x, float y, float radius, @ColorInt int[] silver, @ColorInt int[] black) {
            fill(y - radius, y + radius, silver, black);
            canvas.drawCircle(x, y, radius, paint);
        }

        void ring(Canvas canvas, float x, float y, float radius, float width,
                  @ColorInt int[] silver, @ColorInt int[] black) {
            fill(y - radius, y + radius, silver, black);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(width * density);
            canvas.drawCircle(x, y, radius, paint);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    static final class Body extends Part {
        private static final float DEFAULT_FADE_START = 0.8f;

        @ColorInt
        private final int bottomColor;
        private float fadeStart = DEFAULT_FADE_START;

        Body(boolean dark, float density, @ColorInt int bottomColor) {
            super(dark, density);
            this.bottomColor = bottomColor;
        }

        void setFadeStart(float fadeStart) {
            float limited = Math.max(0.3f, Math.min(0.95f, fadeStart));
            if (limited != this.fadeStart) {
                this.fadeStart = limited;
                invalidateSelf();
            }
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            fill(getBounds().top, getBounds().bottom, new int[]{0xFFF1F2F4, 0xFFC3C7CC},
                    new int[]{0xFF38383B, 0xFF1B1B1D});
            if (!dark) {
                paint.setShader(new LinearGradient(0, getBounds().top, 0, getBounds().bottom,
                        new int[]{0xFFF1F2F4, 0xFFCDD0D5, 0xFFD6D9DD, bottomColor},
                        new float[]{0, fadeStart - 0.04f, fadeStart + (1 - fadeStart) * 0.45f, 1},
                        Shader.TileMode.CLAMP));
            }
            canvas.drawRect(getBounds(), paint);
        }
    }

    static final class FlushButton extends Part {
        private final boolean onFade;

        FlushButton(boolean dark, float density, boolean onFade) {
            super(dark, density);
            this.onFade = onFade;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            float x = getBounds().exactCenterX();
            float y = getBounds().exactCenterY();
            float radius = Math.min(getBounds().width(), getBounds().height()) / 2f - density;
            if (onFade && !dark) {
                drawDish(canvas, x, y, radius);
                return;
            }
            fill(0x1AFFFFFF, 0x30000000);
            canvas.drawCircle(x, y, radius, paint);
            ring(canvas, x, y, radius, 1.6f, new int[]{0xFF767B81, 0xFFFFFFFF}, new int[]{0xFF050506, 0xFF77777B});
            ring(canvas, x, y, radius - 1.6f * density, 1, new int[]{0xFFEEF0F2, 0xFFA9AEB4},
                    new int[]{0xFF3E3E41, 0xFF1A1A1B});
        }

        private void drawDish(Canvas canvas, float x, float y, float radius) {
            int[] dish = {0xFFC3C7CD, 0xFFDFE2E6, 0xFFF6F7F9};
            int[] rim = {0xFF6F747A, 0xFFA4A9AF, 0xFFCFD3D8};
            int[] innerRim = {0xFFA9AEB4, 0xFFFFFFFF};
            circle(canvas, x, y, radius, dish, dish);
            ring(canvas, x, y, radius, 1.6f, rim, rim);
            ring(canvas, x, y, radius - 1.6f * density, 1, innerRim, innerRim);
        }
    }

    static final class ShutterButton extends Part {
        ShutterButton(boolean dark, float density) {
            super(dark, density);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            float x = getBounds().exactCenterX();
            float half = Math.min(getBounds().width(), getBounds().height()) / 2f;
            float radius = half - SHADOW_DP * density * 0.75f;
            float y = getBounds().exactCenterY() - density;
            final float bowl = radius * 0.83f;
            final float cap = radius * 0.52f;

            float shadow = half - 2 * density;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.BLACK);
            paint.setShader(new RadialGradient(x + 2 * density, y + 3 * density, shadow,
                    new int[]{dark ? 0xA0000000 : 0x70101820, dark ? 0x80000000 : 0x58101820, 0},
                    new float[]{0, 0.84f, 1}, Shader.TileMode.CLAMP));
            canvas.drawCircle(x + 2 * density, y + 3 * density, shadow, paint);

            circle(canvas, x, y, radius, new int[]{0xFFF1F2F4, 0xFFB9BDC3}, new int[]{0xFF38383B, 0xFF161617});
            ring(canvas, x, y, radius - 0.5f * density, 1.2f, new int[]{0xFFFFFFFF, 0xFF8F949A},
                    new int[]{0xFFA5A5A9, 0xFF6A6A6E});
            circle(canvas, x, y, bowl, new int[]{0xFF83888E, 0xFFFDFDFE}, new int[]{0xFF0B0B0C, 0xFF454548});
            paint.setShader(new RadialGradient(x, y, bowl,
                    new int[]{dark ? 0x66000000 : 0x40000000, 0, 0, dark ? 0x59000000 : 0x26000000},
                    new float[]{0.63f, 0.82f, 0.88f, 1}, Shader.TileMode.CLAMP));
            canvas.drawCircle(x, y, bowl, paint);
            ring(canvas, x, y, bowl, 0.8f, new int[]{0xFF74797F, 0xFFFFFFFF}, new int[]{0xFF000000, 0xFF5C5C60});
            fill(0xFF4C5055, 0xFF050505);
            canvas.drawCircle(x, y, cap + 1.2f * density, paint);
            circle(canvas, x, y, cap, new int[]{0xFFD9DCE0, 0xFFB0B5BB}, new int[]{0xFFC9CCD0, 0xFF9DA1A7});
            ring(canvas, x, y, cap - 0.8f * density, 0.8f, new int[]{0x99FFFFFF, 0x99777777},
                    new int[]{0x99FFFFFF, 0x99777777});
        }
    }

    static final class CoverFrame extends Part {
        CoverFrame(boolean dark, float density) {
            super(dark, density);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            RectF rect = new RectF(getBounds());
            rect.inset(SHADOW_DP * density, SHADOW_DP * density);
            fill(0x0C101820, 0x18000000);
            for (int i = 0; i < SHADOW_DP; i++) {
                RectF shadow = new RectF(rect);
                shadow.inset((i / 2f - 3) * density, (i / 2f - 3) * density);
                shadow.offset(2 * density, 4 * density);
                canvas.drawRoundRect(shadow, 20 * density, 20 * density, paint);
            }
            fill(rect.top, rect.bottom, new int[]{0xFFFFFFFF, 0xFFB4B9BF}, new int[]{0xFF5A5A5E, 0xFF242426});
            canvas.drawRoundRect(rect, 20 * density, 20 * density, paint);
            float edge = (FRAME_WIDTH_DP - 1.5f) * density;
            rect.inset(edge, edge);
            fill(0xFF6E7379, 0xFF0C0C0D);
            canvas.drawRoundRect(rect, 14 * density, 14 * density, paint);
        }
    }

    static final class NotesWindow extends Part {
        NotesWindow(boolean dark, float density) {
            super(dark, density);
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            RectF rect = new RectF(getBounds());
            fill(rect.top, rect.bottom, new int[]{0xFF83888E, 0xFFFDFDFE}, new int[]{0xFF0B0B0C, 0xFF454548});
            canvas.drawRoundRect(rect, 16 * density, 16 * density, paint);
            rect.inset(2 * density, 2 * density);
            fill(0xFF6E7379, 0xFF0C0C0D);
            canvas.drawRoundRect(rect, 14 * density, 14 * density, paint);
            rect.inset(density, density);
            fill(0xFFFBFBFA, 0xFF121213);
            canvas.drawRoundRect(rect, 13 * density, 13 * density, paint);
        }
    }
}
