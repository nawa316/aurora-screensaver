package com.aurora.screensaver;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

import java.util.Calendar;
import java.util.Locale;

/**
 * A small day/night sky arc: the sun moves from sunrise to sunset, the moon
 * from sunset to sunrise. Position is derived from the device clock and the
 * sunrise/sunset times returned by Open-Meteo.
 */
public final class CelestialView extends View {

    private static final int[] SUN_GLOW = {0x66FFC85C, 0x24FFB347, 0x00FFB347};
    private static final int[] MOON_GLOW = {0x668FA8FF, 0x248A9CFF, 0x008A9CFF};
    private static final float[] GLOW_STOPS = {0f, 0.55f, 1f};

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcRect = new RectF();
    private final Path moonPath = new Path();
    private final Path moonHole = new Path();
    private final Calendar calendar = Calendar.getInstance();
    private final float density;

    private int sunriseMinutes;
    private int sunsetMinutes;
    private boolean animating;

    public CelestialView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        SharedPreferences prefs = Prefs.get(context);
        sunriseMinutes = prefs.getInt(Prefs.KEY_SUNRISE, 6 * 60);
        sunsetMinutes = prefs.getInt(Prefs.KEY_SUNSET, 18 * 60);
    }

    public void setSunTimes(int sunriseMinutes, int sunsetMinutes) {
        if (sunriseMinutes < 0 || sunriseMinutes >= 1440
                || sunsetMinutes < 0 || sunsetMinutes >= 1440
                || sunriseMinutes == sunsetMinutes) {
            return;
        }
        this.sunriseMinutes = sunriseMinutes;
        this.sunsetMinutes = sunsetMinutes;
        invalidate();
    }

    public void startAnimation() {
        if (!animating) {
            animating = true;
            postInvalidateOnAnimation();
        }
    }

    public void stopAnimation() {
        animating = false;
    }

    @Override
    protected void onDetachedFromWindow() {
        animating = false;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        final int width = getWidth();
        final int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        long now = System.currentTimeMillis();
        calendar.setTimeInMillis(now);
        int minute = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE);

        boolean day = isDay(minute);
        float progress = day ? dayProgress(minute) : nightProgress(minute);

        float orbRadius = Math.max(4f, width * 0.045f);
        float captionSize = 8.5f * density;
        float labelSize = 10f * density;
        float labelHeight = labelSize * 1.9f;
        float captionHeight = captionSize * 2.1f;

        float baseline = height - labelHeight;
        float top = captionHeight + orbRadius * 2.9f;
        float radiusY = baseline - top;
        if (radiusY < orbRadius * 1.2f) {
            radiusY = Math.max(orbRadius, baseline - captionHeight - orbRadius);
            top = baseline - radiusY;
        }
        float radiusX = width / 2f - orbRadius * 2.9f;
        if (radiusX < orbRadius) {
            radiusX = Math.max(orbRadius, width / 2f - 2f);
        }

        float cx = width / 2f;
        float cy = baseline;

        if (!day) {
            drawStars(canvas, width, top, baseline, now);
        }

        arcRect.set(cx - radiusX, cy - radiusY, cx + radiusX, cy + radiusY);
        arcPaint.setStyle(Paint.Style.STROKE);
        arcPaint.setStrokeCap(Paint.Cap.ROUND);
        arcPaint.setStrokeWidth(1.2f * density);
        arcPaint.setColor(day ? 0x33FFD98A : 0x334F6BFF);
        canvas.drawArc(arcRect, 180f, 180f, false, arcPaint);

        arcPaint.setStrokeWidth(1.6f * density);
        arcPaint.setColor(day ? 0xCCFFC45C : 0xCC9FB6FF);
        canvas.drawArc(arcRect, 180f, 180f * progress, false, arcPaint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * density);
        paint.setColor(day ? 0x22FFD98A : 0x224F6BFF);
        canvas.drawLine(cx - radiusX, cy, cx + radiusX, cy, paint);

        double angle = Math.toRadians(180.0 + 180.0 * progress);
        float orbX = cx + (float) (Math.cos(angle) * radiusX);
        float orbY = cy + (float) (Math.sin(angle) * radiusY);

        float pulse = 1f + 0.07f * (float) Math.sin(now / 700.0);
        float glowRadius = orbRadius * 2.6f * pulse;
        glowPaint.setShader(new RadialGradient(orbX, orbY, glowRadius,
                day ? SUN_GLOW : MOON_GLOW, GLOW_STOPS, Shader.TileMode.CLAMP));
        canvas.drawCircle(orbX, orbY, glowRadius, glowPaint);
        glowPaint.setShader(null);

        if (day) {
            drawSun(canvas, orbX, orbY, orbRadius, now);
        } else {
            drawMoon(canvas, orbX, orbY, orbRadius);
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(day ? 0x66FFD98A : 0x668FA8FF);
        canvas.drawCircle(cx - radiusX, cy, 1.5f * density, paint);
        canvas.drawCircle(cx + radiusX, cy, 1.5f * density, paint);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(captionSize);
        textPaint.setColor(day ? 0xCCFFD98A : 0xCCBFD0FF);
        canvas.drawText(day ? "MATAHARI" : "BULAN", cx,
                captionSize + 1.0f * density, textPaint);

        textPaint.setTextSize(labelSize);
        textPaint.setColor(day ? 0x99FFD9A0 : 0x99BFD0FF);
        textPaint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(formatTime(day ? sunriseMinutes : sunsetMinutes),
                cx - radiusX, height - labelSize * 0.45f, textPaint);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(formatTime(day ? sunsetMinutes : sunriseMinutes),
                cx + radiusX, height - labelSize * 0.45f, textPaint);

        if (animating) {
            postInvalidateDelayed(50L);
        }
    }

    private void drawSun(Canvas canvas, float x, float y, float radius, long now) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFFD36B);
        canvas.drawCircle(x, y, radius, paint);
        paint.setColor(0xFFFFF1C4);
        canvas.drawCircle(x - radius * 0.28f, y - radius * 0.28f, radius * 0.55f, paint);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.3f * density);
        paint.setColor(0x99FFD36B);
        float rotation = now * 0.00004f;
        for (int i = 0; i < 8; i++) {
            double angle = rotation + i * Math.PI / 4.0;
            float inner = radius * 1.55f;
            float outer = radius * 2.15f;
            canvas.drawLine(
                    x + (float) Math.cos(angle) * inner,
                    y + (float) Math.sin(angle) * inner,
                    x + (float) Math.cos(angle) * outer,
                    y + (float) Math.sin(angle) * outer,
                    paint);
        }
    }

    private void drawMoon(Canvas canvas, float x, float y, float radius) {
        float r = radius * 1.05f;
        moonPath.reset();
        moonPath.addCircle(x, y, r, Path.Direction.CW);
        moonHole.reset();
        moonHole.addCircle(x + r * 0.52f, y - r * 0.34f, r * 0.92f, Path.Direction.CW);

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFE9F0FF);
        if (moonPath.op(moonHole, Path.Op.DIFFERENCE)) {
            canvas.drawPath(moonPath, paint);
        } else {
            canvas.drawCircle(x, y, r, paint);
        }
    }

    private void drawStars(Canvas canvas, int width, float top, float baseline, long now) {
        paint.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 16; i++) {
            float fx = ((i * 37 + 11) % 101) / 101f;
            float fy = ((i * 61 + 7) % 97) / 97f;
            float x = width * (0.10f + 0.80f * fx);
            float y = top + (baseline - top) * (0.10f + 0.80f * fy);
            float alpha = 0.18f + 0.32f
                    * (0.5f + 0.5f * (float) Math.sin(now / 900.0 + i * 1.7));
            paint.setColor(0xFFBFD4FF);
            paint.setAlpha((int) (alpha * 255f));
            canvas.drawCircle(x, y, Math.max(0.6f, density * 0.9f), paint);
        }
    }

    private boolean isDay(int minute) {
        if (sunriseMinutes < sunsetMinutes) {
            return minute >= sunriseMinutes && minute < sunsetMinutes;
        }
        return minute >= sunriseMinutes || minute < sunsetMinutes;
    }

    private float dayProgress(int minute) {
        int span = sunsetMinutes - sunriseMinutes;
        if (span <= 0) {
            span += 1440;
        }
        int elapsed = minute - sunriseMinutes;
        if (elapsed < 0) {
            elapsed += 1440;
        }
        return clamp(elapsed / (float) span);
    }

    private float nightProgress(int minute) {
        int span = sunriseMinutes - sunsetMinutes;
        if (span <= 0) {
            span += 1440;
        }
        int elapsed = minute - sunsetMinutes;
        if (elapsed < 0) {
            elapsed += 1440;
        }
        return clamp(elapsed / (float) span);
    }

    private static float clamp(float value) {
        if (value < 0f) {
            return 0f;
        }
        if (value > 1f) {
            return 1f;
        }
        return value;
    }

    private static String formatTime(int minutes) {
        return String.format(Locale.US, "%02d:%02d",
                (minutes / 60) % 24, minutes % 60);
    }
}
