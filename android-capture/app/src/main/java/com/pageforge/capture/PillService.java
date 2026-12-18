package com.pageforge.capture;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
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
    public static final String ACTION_THEME_CHANGED = "com.pageforge.capture.THEME_CHANGED";
    private static final String CHANNEL_ID = "pageforge_pill";
    private static final int NOTIFICATION_ID = 7414;
    private WindowManager windowManager;
    private View pill;
    private TextView actionButton;
    private TextView brandLabel;
    private final BroadcastReceiver themeReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { refreshPillTheme(); }
    };
    private boolean capturing;

    @Override
    public void onCreate() {
        super.onCreate();
        createChannel();
        IntentFilter themeFilter = new IntentFilter(ACTION_THEME_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(themeReceiver, themeFilter, Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(themeReceiver, themeFilter);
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
        container.setPadding(dp(15), dp(9), dp(9), dp(9));
        boolean dark = PageForgeStyle.dark(this);
        container.setBackground(pillBackground());
        container.setElevation(dp(10));

        brandLabel = new TextView(this);
        brandLabel.setText("PAGEFORGE");
        brandLabel.setTextColor(Color.WHITE);
        brandLabel.setTextSize(PageForgeStyle.font(this,11));
        brandLabel.setLetterSpacing(0.08f);
        brandLabel.setTypeface(appFont(false));
        container.addView(brandLabel);

        actionButton = new TextView(this);
        actionButton.setTextColor(PageForgeStyle.dark(this) ? Color.rgb(255, 224, 202) : Color.rgb(166, 65, 23));
        actionButton.setTextSize(PageForgeStyle.font(this,13));
        actionButton.setTypeface(appFont(true));
        actionButton.setPadding(dp(16), dp(9), dp(16), dp(9));
        GradientDrawable actionBg = new GradientDrawable();
        actionBg.setColors(PageForgeStyle.dark(this)
                ? new int[]{Color.rgb(67, 48, 42), Color.rgb(48, 38, 35)}
                : new int[]{Color.rgb(255, 249, 242), Color.rgb(255, 226, 202)});
        actionBg.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        actionBg.setCornerRadius(dp(24));
        actionButton.setBackground(actionBg);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(-2, -2);
        actionParams.leftMargin = dp(12);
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


    private GradientDrawable pillBackground() {
        boolean dark = PageForgeStyle.dark(this);
        GradientDrawable background = new GradientDrawable();
        background.setColors(dark
                ? new int[]{Color.rgb(105, 55, 31), Color.rgb(55, 35, 30)}
                : new int[]{Color.rgb(244, 125, 48), Color.rgb(202, 73, 24)});
        background.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
        background.setCornerRadius(dp(30));
        background.setStroke(dp(1), dark ? Color.rgb(145, 91, 62) : Color.rgb(255, 190, 139));
        return background;
    }

    private void refreshPillTheme() {
        updatePill();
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
        if (pill instanceof LinearLayout) ((LinearLayout)pill).setBackground(pillBackground());
        if (actionButton != null) {
            actionButton.setTypeface(appFont(true));
            actionButton.setTextSize(PageForgeStyle.font(this,13));
            if (brandLabel != null) { brandLabel.setTypeface(appFont(false)); brandLabel.setTextSize(PageForgeStyle.font(this,11)); }
            actionButton.setText(capturing ? "Stop" : "Extract");
            actionButton.setContentDescription(capturing
                    ? "Stop PageForge capture" : "Start PageForge capture");
            GradientDrawable bg = new GradientDrawable();
            boolean dark = PageForgeStyle.dark(this);
            bg.setColors(dark
                    ? (capturing ? new int[]{Color.rgb(93, 55, 43), Color.rgb(65, 40, 35)} : new int[]{Color.rgb(67, 48, 42), Color.rgb(48, 38, 35)})
                    : (capturing ? new int[]{Color.rgb(255, 225, 207), Color.rgb(255, 205, 177)} : new int[]{Color.rgb(255, 249, 242), Color.rgb(255, 226, 202)}));
            bg.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
            bg.setCornerRadius(dp(24));
            actionButton.setBackground(bg);
            actionButton.setTextColor(PageForgeStyle.dark(this) ? Color.rgb(255, 224, 202) : Color.rgb(166, 65, 23));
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
                .setContentText(capturing ? "Capture is running. Tap Stop when finished."
                        : "Tap Extract on the floating pill to start capture.")
                .setContentIntent(pending)
                .setOngoing(true)
                .build();
    }

    private Typeface appFont(boolean bold) {
        return PageForgeStyle.typeface(this, bold ? Typeface.BOLD : Typeface.NORMAL);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onDestroy() {
        try { unregisterReceiver(themeReceiver); } catch (Exception ignored) {}
        if (pill != null && windowManager != null) {
            windowManager.removeView(pill);
            pill = null;
        }
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
