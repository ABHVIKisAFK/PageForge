package com.pageforge.capture;

import android.accessibilityservice.AccessibilityService;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

/**
 * Sends user-authorised scroll gestures to the foreground document app.
 * Uses scroll events only to detect movement/settling; it never reads window content.
 */
public class AutoScrollAccessibilityService extends AccessibilityService {
    private static final String TAG = "PageForgeAutoScroll";
    private static final String STATUS_CHANNEL = "pageforge_scroll_status";
    private static final int STATUS_NOTIFICATION_ID = 7417;
    private static final long SWIPE_DURATION_MS = 300;
    private static final long SETTLE_MS = 350;
    // Leave time for the settled page to be captured before the next swipe.
    private static final long NEXT_FLICK_GAP_MS = 2000;
    private static volatile AutoScrollAccessibilityService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean scrolling;
    private boolean gestureInFlight;
    private boolean checkingScroll;
    private boolean scrollEventSeen;
    private long lastScrollEventAt;
    private int consecutiveNoScrolls;

    private final Runnable scrollRunnable = this::dispatchOrientedSwipe;
    private final Runnable settleRunnable = this::finishSwipeCycle;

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
        service.handler.removeCallbacks(service.settleRunnable);
        service.scrolling = true;
        service.gestureInFlight = false;
        service.checkingScroll = false;
        service.consecutiveNoScrolls = 0;
        service.handler.postDelayed(service.scrollRunnable, 500);
        return true;
    }

    /** Capture completion never controls the automatic horizontal scroll loop. */
    public static void onPageCaptured() {
        // Intentionally empty: the swipe loop runs on its own timer.
    }

    public static void stopAutoScroll() {
        AutoScrollAccessibilityService service = instance;
        if (service == null) return;
        service.scrolling = false;
        service.gestureInFlight = false;
        service.checkingScroll = false;
        service.handler.removeCallbacks(service.scrollRunnable);
        service.handler.removeCallbacks(service.settleRunnable);
    }

    @SuppressWarnings("deprecation")
    private void dispatchOrientedSwipe() {
        if (!scrolling || gestureInFlight) return;

        WindowManager wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        if (wm == null) {
            scheduleRetry();
            return;
        }

        Display display = wm.getDefaultDisplay();
        DisplayMetrics metrics = new DisplayMetrics();
        display.getRealMetrics(metrics);

        int rotation = display.getRotation();

        // Keep the gesture horizontal on the screen in both portrait and
        // landscape, on phones and tablets. A right-to-left swipe advances
        // horizontally paginated document viewers.
        float startX = metrics.widthPixels * 0.82f;
        float endX = metrics.widthPixels * 0.18f;
        float centerY = metrics.heightPixels * 0.5f;
        Path path = new Path();
        path.moveTo(startX, centerY);
        path.lineTo(endX, centerY);

        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, SWIPE_DURATION_MS))
                .build();

        scrollEventSeen = false;
        checkingScroll = true;
        gestureInFlight = true;
        boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription description) {
                gestureInFlight = false;
                Log.i(TAG, "Horizontal right-to-left swipe completed.");
                handler.postDelayed(settleRunnable, SETTLE_MS);
            }

            @Override
            public void onCancelled(GestureDescription description) {
                gestureInFlight = false;
                Log.w(TAG, "Horizontal swipe cancelled; retrying.");
                scheduleRetry();
            }
        }, handler);

        Log.i(TAG, "dispatchGesture accepted=" + accepted
                + ", axis=horizontal-right-to-left, intervalMs=" + NEXT_FLICK_GAP_MS);
        if (!accepted) {
            gestureInFlight = false;
            scheduleRetry();
        }
    }

    private void finishSwipeCycle() {
        if (!scrolling || gestureInFlight) return;
        checkingScroll = false;
        // Ask for exactly one frame after the swipe has completed and the page has settled.
        // The next swipe remains on its own timer and never waits for capture completion.
        CaptureService.requestPageCapture();
        handler.postDelayed(scrollRunnable, NEXT_FLICK_GAP_MS);
    }

    private void scheduleRetry() {
        if (scrolling) handler.postDelayed(scrollRunnable, SETTLE_MS);
    }

    private void notifyUnsupportedViewer() {
        NotificationManager manager =
                (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    STATUS_CHANNEL, "PageForge scroll status", NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("Reports when automatic scrolling cannot verify viewer movement.");
            manager.createNotificationChannel(channel);
        }
        Intent openApp = new Intent(this, MainActivity.class);
        PendingIntent pending = PendingIntent.getActivity(
                this, 7417, openApp,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, STATUS_CHANNEL)
                : new Notification.Builder(this);
        builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("PageForge auto-scroll paused")
                .setContentText("This viewer did not report scroll events. The document end is unknown; scroll manually or use PDF snap-page.")
                .setStyle(new Notification.BigTextStyle().bigText(
                        "This viewer did not report Android TYPE_VIEW_SCROLLED events. PageForge cannot tell whether the document ended, so automatic scrolling was paused. Continue manually or use the PDF snap-page converter."))
                .setContentIntent(pending)
                .setAutoCancel(true);
        try {
            manager.notify(STATUS_NOTIFICATION_ID, builder.build());
        } catch (SecurityException denied) {
            Log.w(TAG, "Notification permission unavailable for unsupported-viewer status.", denied);
        }
    }

    private String directionForRotation(int rotation) {
        switch (rotation) {
            case SurfaceRotation.ROTATION_180:
            case SurfaceRotation.ROTATION_270:
                return "right";
            case SurfaceRotation.ROTATION_0:
            case SurfaceRotation.ROTATION_90:
            default:
                return "left";
        }
    }

    private static final class SurfaceRotation {
        static final int ROTATION_0 = 0;
        static final int ROTATION_90 = 1;
        static final int ROTATION_180 = 2;
        static final int ROTATION_270 = 3;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event != null && event.getEventType() == AccessibilityEvent.TYPE_VIEW_SCROLLED
                && scrolling && checkingScroll) {
            scrollEventSeen = true;
            lastScrollEventAt = SystemClock.uptimeMillis();
        }
    }

    @Override
    public void onInterrupt() {
        stopAutoScroll();
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        stopAutoScroll();
        if (instance == this) instance = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        stopAutoScroll();
        if (instance == this) instance = null;
        super.onDestroy();
    }
}