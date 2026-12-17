package com.pageforge.capture;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Sends user-authorised scroll gestures to the currently foreground document app.
 * It does not inspect window contents or read text.
 */
public class AutoScrollAccessibilityService extends AccessibilityService {
    private static final String TAG = "PageForgeAutoScroll";
    private static volatile AutoScrollAccessibilityService instance;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean scrolling;
    private final Runnable scrollRunnable = this::dispatchDownSwipe;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        Log.i(TAG, "Accessibility scroll service connected.");
    }

    public static boolean startAutoScroll() {
        AutoScrollAccessibilityService service = instance;
        if (service == null) return false;
        service.handler.removeCallbacks(service.scrollRunnable);
        service.scrolling = true;
        service.handler.postDelayed(service.scrollRunnable, 1800);
        return true;
    }

    public static void stopAutoScroll() {
        AutoScrollAccessibilityService service = instance;
        if (service == null) return;
        service.scrolling = false;
        service.handler.removeCallbacks(service.scrollRunnable);
    }

    private void dispatchDownSwipe() {
        if (!scrolling) return;

        DisplayMetrics metrics = new DisplayMetrics();
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) {
            scheduleRetry();
            return;
        }
        wm.getDefaultDisplay().getRealMetrics(metrics);
        float x = metrics.widthPixels * 0.5f;
        float startY = metrics.heightPixels * 0.78f;
        float endY = metrics.heightPixels * 0.32f;

        Path path = new Path();
        path.moveTo(x, startY);
        path.lineTo(x, endY);

        GestureDescription.StrokeDescription stroke =
                new GestureDescription.StrokeDescription(path, 0, 450);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(stroke)
                .build();

        boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription description) {
                Log.i(TAG, "Scroll gesture completed.");
                if (scrolling) handler.postDelayed(scrollRunnable, 1400);
            }

            @Override
            public void onCancelled(GestureDescription description) {
                Log.w(TAG, "Scroll gesture cancelled; retrying shortly.");
                scheduleRetry();
            }
        }, handler);

        Log.i(TAG, "dispatchGesture accepted=" + accepted + ", display=" + metrics.widthPixels + "x" + metrics.heightPixels
                + ", from=(" + x + "," + startY + ") to=(" + x + "," + endY + ")");
        if (!accepted) {
            Log.w(TAG, "Android did not accept the scroll gesture.");
            scheduleRetry();
        }
    }

    private void scheduleRetry() {
        if (scrolling) handler.postDelayed(scrollRunnable, 1800);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Intentionally do not inspect accessibility event contents.
    }

    @Override
    public void onInterrupt() {
        scrolling = false;
        handler.removeCallbacks(scrollRunnable);
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        scrolling = false;
        handler.removeCallbacks(scrollRunnable);
        if (instance == this) instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        scrolling = false;
        handler.removeCallbacks(scrollRunnable);
        if (instance == this) instance = null;
        super.onDestroy();
    }
}
