package com.aurora.screensaver;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.view.View;

/** Dark gradient overlay so the clock and weather stay readable over photos. */
public final class ScrimView extends View {

    private final Paint bottomPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint topPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public ScrimView(Context context) {
        super(context);
        setWillNotDraw(false);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width <= 0 || height <= 0) {
            return;
        }

        // Diagonal scrim: darkest at the bottom-left where the clock sits.
        bottomPaint.setShader(new LinearGradient(
                0f, height,
                width * 0.82f, 0f,
                new int[]{0xE6000000, 0x9A000000, 0x2E000000, 0x00000000},
                new float[]{0f, 0.42f, 0.72f, 1f},
                Shader.TileMode.CLAMP));

        // Gentle vignette at the top for status/weather readability.
        topPaint.setShader(new LinearGradient(
                0f, 0f,
                0f, height * 0.30f,
                0x59000000, 0x00000000,
                Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawRect(0f, 0f, getWidth(), getHeight(), bottomPaint);
        canvas.drawRect(0f, 0f, getWidth(), getHeight() * 0.30f, topPaint);
    }
}
