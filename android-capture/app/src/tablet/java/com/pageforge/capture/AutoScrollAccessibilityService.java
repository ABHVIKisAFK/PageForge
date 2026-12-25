package com.pageforge.capture;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.util.Log;

/** Tablet-only horizontal page-turn gesture loop. */
public class AutoScrollAccessibilityService extends AccessibilityService {
    private static final String TAG = "PageForgeTabletScroll";
    private static final long SWIPE_MS = 420L;
    private static final long NEXT_PAGE_MS = 2000L;
    private static volatile AutoScrollAccessibilityService instance;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean running;
    private boolean inGesture;

    private final Runnable swipe = this::dispatchHorizontalSwipe;

    @Override public void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        Log.i(TAG, "Tablet horizontal auto-scroll connected");
    }

    public static boolean startAutoScroll() {
        AutoScrollAccessibilityService s = instance;
        if (s == null) return false;
        s.handler.removeCallbacks(s.swipe);
        s.running = true;
        s.inGesture = false;
        s.handler.postDelayed(s.swipe, 500L);
        return true;
    }

    public static void onPageCaptured() {
        // The tablet gesture loop is timer-driven; capture completion does not advance it.
    }

    public static void stopAutoScroll() {
        AutoScrollAccessibilityService s = instance;
        if (s == null) return;
        s.running = false;
        s.inGesture = false;
        s.handler.removeCallbacks(s.swipe);
    }

    @SuppressWarnings("deprecation")
    private void dispatchHorizontalSwipe() {
        if (!running || inGesture) return;
        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) { retry(); return; }
        DisplayMetrics dm = new DisplayMetrics();
        wm.getDefaultDisplay().getRealMetrics(dm);

        // Tablet page-turn: traverse most of the available width at a stable
        // vertical midpoint, independent of portrait/landscape orientation.
        float y = dm.heightPixels * 0.52f;
        Path path = new Path();
        path.moveTo(dm.widthPixels * 0.90f, y);
        path.lineTo(dm.widthPixels * 0.10f, y);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, SWIPE_MS))
                .build();
        inGesture = true;
        boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription description) {
                inGesture = false;
                Log.i(TAG, "Tablet horizontal page-turn completed");
                handler.postDelayed(() -> {
                    if (running) {
                        CaptureService.requestPageCapture();
                        handler.postDelayed(swipe, NEXT_PAGE_MS);
                    }
                }, 350L);
            }
            @Override public void onCancelled(GestureDescription description) {
                inGesture = false;
                Log.w(TAG, "Tablet horizontal gesture cancelled");
                retry();
            }
        }, handler);
        if (!accepted) { inGesture = false; retry(); }
    }

    private void retry() {
        if (running) handler.postDelayed(swipe, 700L);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { stopAutoScroll(); }
    @Override public boolean onUnbind(android.content.Intent intent) {
        stopAutoScroll();
        if (instance == this) instance = null;
        return super.onUnbind(intent);
    }
    @Override public void onDestroy() {
        stopAutoScroll();
        if (instance == this) instance = null;
        super.onDestroy();
    }
}
