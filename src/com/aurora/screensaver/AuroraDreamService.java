package com.aurora.screensaver;

import android.service.dreams.DreamService;

/**
 * Daydream / system screen saver entry point.
 *
 * Once installed, the app appears in Settings -> Display -> Screen saver
 * (on devices that expose the AOSP Daydream picker) as "Aurora Screensaver".
 */
public class AuroraDreamService extends DreamService {

    private ScreensaverView screensaverView;

    @Override
    public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(false);

        screensaverView = new ScreensaverView(this, false);
        setContentView(screensaverView);
    }

    @Override
    public void onDreamingStarted() {
        super.onDreamingStarted();
        if (screensaverView != null) {
            screensaverView.refreshLayout();
            screensaverView.startScreen();
        }
    }

    @Override
    public void onDreamingStopped() {
        if (screensaverView != null) {
            screensaverView.stopScreen();
        }
        super.onDreamingStopped();
    }

    @Override
    public void onDetachedFromWindow() {
        if (screensaverView != null) {
            screensaverView.release();
            screensaverView = null;
        }
        super.onDetachedFromWindow();
    }
}
