package com.pageforge.capture;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

public class PillService extends Service {
    public static final String ACTION_CAPTURE_STARTED = "com.pageforge.capture.CAPTURE_STARTED";
    public static final String ACTION_CAPTURE_STOPPED = "com.pageforge.capture.CAPTURE_STOPPED";
    private static final String CHANNEL_ID = "pageforge_pill";
    private static final int NOTIFICATION_ID = 7414;
    private WindowManager windowManager;
    private View pill;
    private TextView actionButton;
    private boolean capturing;

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        startForeground(NOTIFICATION_ID, buildNotification());
        if (Settings.canDrawOverlays(this)) {
            showPill();
        } else {
            stopSelf();
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_CAPTURE_STARTED.equals(intent.getAction())) {
            capturing = true;
            updatePill();
        } else if (intent != null && ACTION_CAPTURE_STOPPED.equals(intent.getAction())) {
            capturing = false;
            updatePill();
        }
        return START_STICKY;
    }

    private void showPill() {
        if (pill != null) return;
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.HORIZONTAL);
        container.setGravity(Gravity.CENTER_VERTICAL);
        container.setPadding(dp(14), dp(9), dp(10), dp(9));
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.rgb(28, 31, 38));
        background.setCornerRadius(dp(28));
        background.setStroke(dp(1), Color.rgb(92, 99, 112));
        container.setBackground(background);
        container.setElevation(dp(8));

        TextView label = new TextView(this);
        label.setText("PageForge");
        label.setTextColor(Color.WHITE);
        label.setTextSize(14);
        label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        container.addView(label);

        actionButton = new TextView(this);
        actionButton.setTextColor(Color.WHITE);
        actionButton.setTextSize(13);
        actionButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        actionButton.setPadding(dp(12), dp(7), dp(12), dp(7));
        GradientDrawable actionBg = new GradientDrawable();
        actionBg.setColor(Color.rgb(55, 115, 220));
        actionBg.setCornerRadius(dp(18));
        actionButton.setBackground(actionBg);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-2, -2);
        actionParams.leftMargin = dp(10);
        container.addView(actionButton, actionParams);
        actionButton.setOnClickListener(v -> onPillAction());

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_SECURE,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.END;
        params.x = dp(14);
        params.y = dp(100);
        container.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float touchX, touchY;
            @Override public boolean onTouch(View view, MotionEvent event) {
                if (event.getAction() == MotionEvent.ACTION_DOWN) {
                    startX = params.x;
                    startY = params.y;
                    touchX = event.getRawX();
                    touchY = event.getRawY();
                    return true;
                }
                if (event.getAction() == MotionEvent.ACTION_MOVE) {
                    params.x = startX - (int) (event.getRawX() - touchX);
                    params.y = startY + (int) (event.getRawY() - touchY);
                    windowManager.updateViewLayout(container, params);
                    return true;
                }
                return event.getAction() == MotionEvent.ACTION_UP;
            }
        });
        pill = container;
        try {
            windowManager.addView(pill, params);
            updatePill();
        } catch (Exception error) {
            Toast.makeText(this, "Could not display the PageForge pill.", Toast.LENGTH_LONG).show();
            stopSelf();
        }
    }

    private void onPillAction() {
        if (capturing) {
            Intent stop = new Intent(this, CaptureService.class);
            stop.setAction(CaptureService.ACTION_STOP);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(stop);
            } else {
                startService(stop);
            }
        } else {
            Intent permission = new Intent(this, ProjectionPermissionActivity.class);
            permission.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(permission);
        }
    }

    private void updatePill() {
        if (actionButton != null) {
            actionButton.setText(capturing ? "Stop" : "Extract");
            actionButton.setContentDescription(capturing
                    ? "Stop PageForge capture" : "Start PageForge capture");
        }
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) manager.notify(NOTIFICATION_ID, buildNotification());
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "PageForge floating control", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pending = PendingIntent.getActivity(this, 7415, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return builder.setSmallIcon(android.R.drawable.ic_menu_view)
                .setContentTitle("PageForge floating pill is enabled")
                .setContentText("Tap Extract on the floating pill to start capture.")
                .setContentIntent(pending)
                .setOngoing(true)
                .build();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onDestroy() {
        if (pill != null && windowManager != null) {
            windowManager.removeView(pill);
            pill = null;
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
