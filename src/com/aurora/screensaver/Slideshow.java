package com.aurora.screensaver;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Cross-fading photo slideshow with a slow Ken Burns zoom.
 * Decoding happens off the main thread so the UI stays smooth.
 */
public final class Slideshow {

    public interface Listener {
        void onEmpty();

        void onStarted(int count);
    }

    private static final int FADE_MS = 1400;
    private static final long MIN_INTERVAL_MS = 3000L;

    private final Context context;
    private final ImageView first;
    private final ImageView second;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Random random = new Random();
    private final ArrayList<Uri> photos = new ArrayList<Uri>();

    private long intervalMs = 12000L;
    private int cursor;
    private boolean firstIsVisible = true;
    private boolean running;
    private int generation;
    private int targetWidth = 1080;
    private int targetHeight = 1920;
    private Animator currentAnimator;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            showNext();
        }
    };

    public Slideshow(Context context, ImageView first, ImageView second, Listener listener) {
        this.context = context;
        this.first = first;
        this.second = second;
        this.listener = listener;
    }

    public int size() {
        return photos.size();
    }

    public void setPhotos(List<Uri> list, long intervalMs) {
        photos.clear();
        if (list != null) {
            photos.addAll(list);
        }
        Collections.shuffle(photos, random);
        this.intervalMs = Math.max(MIN_INTERVAL_MS, intervalMs);
        cursor = 0;
    }

    public void start() {
        running = true;
        generation++;
        handler.removeCallbacks(tick);
        if (photos.isEmpty()) {
            listener.onEmpty();
            return;
        }
        listener.onStarted(photos.size());
        captureTargetSize();
        showNext();
    }

    public void stop() {
        running = false;
        generation++;
        handler.removeCallbacks(tick);
        if (currentAnimator != null) {
            currentAnimator.cancel();
            currentAnimator = null;
        }
    }

    public void release() {
        stop();
        io.shutdownNow();
    }

    private void captureTargetSize() {
        int width = first.getWidth();
        int height = first.getHeight();
        if (width <= 0 || height <= 0) {
            DisplayMetrics metrics = context.getResources().getDisplayMetrics();
            width = metrics.widthPixels;
            height = metrics.heightPixels;
        }
        targetWidth = Math.max(1, width);
        targetHeight = Math.max(1, height);
    }

    private void showNext() {
        if (!running || photos.isEmpty()) {
            return;
        }
        final int gen = generation;
        final Uri uri = photos.get(cursor % photos.size());
        cursor++;
        try {
            io.execute(new Runnable() {
                @Override
                public void run() {
                    final Bitmap bitmap =
                            PhotoStore.decode(context, uri, targetWidth, targetHeight);
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!running || gen != generation) {
                                if (bitmap != null && !bitmap.isRecycled()) {
                                    bitmap.recycle();
                                }
                                return;
                            }
                            if (bitmap == null) {
                                handler.postDelayed(tick, 900L);
                            } else {
                                display(bitmap);
                                handler.postDelayed(tick, intervalMs);
                            }
                        }
                    });
                }
            });
        } catch (Exception ignored) {
            // Executor already shut down (activity going away).
        }
    }

    private void display(Bitmap bitmap) {
        if (currentAnimator != null) {
            currentAnimator.cancel();
            currentAnimator = null;
        }

        final ImageView nextView = firstIsVisible ? second : first;
        nextView.setImageBitmap(bitmap);
        nextView.setAlpha(0f);
        nextView.setScaleX(1.06f);
        nextView.setScaleY(1.06f);
        nextView.setTranslationX(0f);
        nextView.setTranslationY(0f);
        nextView.bringToFront();

        float endScale = 1.12f + random.nextFloat() * 0.05f;
        float driftX = (random.nextFloat() - 0.5f) * 0.05f * nextView.getWidth();
        float driftY = (random.nextFloat() - 0.5f) * 0.05f * nextView.getHeight();

        ObjectAnimator fade = ObjectAnimator.ofFloat(nextView, "alpha", 0f, 1f);
        fade.setDuration(FADE_MS);
        fade.setInterpolator(new DecelerateInterpolator());

        ObjectAnimator scaleX = ObjectAnimator.ofFloat(nextView, "scaleX", 1.06f, endScale);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(nextView, "scaleY", 1.06f, endScale);
        ObjectAnimator moveX = ObjectAnimator.ofFloat(nextView, "translationX", 0f, driftX);
        ObjectAnimator moveY = ObjectAnimator.ofFloat(nextView, "translationY", 0f, driftY);

        long kenBurnsDuration = intervalMs + FADE_MS;
        scaleX.setDuration(kenBurnsDuration);
        scaleY.setDuration(kenBurnsDuration);
        moveX.setDuration(kenBurnsDuration);
        moveY.setDuration(kenBurnsDuration);

        AnimatorSet set = new AnimatorSet();
        set.playTogether(fade, scaleX, scaleY, moveX, moveY);
        set.start();
        currentAnimator = set;

        firstIsVisible = !firstIsVisible;
    }
}
