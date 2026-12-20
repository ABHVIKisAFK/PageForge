package com.pageforge.capture;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

public class OcrKeepAliveService extends Service {
    public static final String ACTION_STOP = "com.pageforge.capture.action.STOP_OCR_KEEPALIVE";
    private static final String CHANNEL = "pageforge_ocr";
    private static final int NOTIFICATION_ID = 7302;

    @Override public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                CHANNEL, "PageForge OCR", NotificationManager.IMPORTANCE_LOW);
            channel.setDescription("Keeps document OCR running while PageForge is in the background.");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            getSharedPreferences("pageforge", MODE_PRIVATE).edit()
                .putBoolean("ocr_stop_requested", true)
                .putString("ocr_status", "Stop requested from notification. Finishing the current request…").apply();
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                Notification stopping = new Notification.Builder(this, CHANNEL)
                    .setSmallIcon(android.R.drawable.stat_sys_upload)
                    .setContentTitle("Stopping PageForge OCR")
                    .setContentText("Completed pages are being saved.")
                    .setOngoing(true)
                    .build();
                manager.notify(NOTIFICATION_ID, stopping);
            }
            return START_STICKY;
        }
        if (intent == null && getSharedPreferences("pageforge", MODE_PRIVATE).getBoolean("ocr_background_running", false)) {
            getSharedPreferences("pageforge", MODE_PRIVATE).edit()
                .putBoolean("ocr_background_running", false)
                .putBoolean("ocr_interrupted", true)
                .putString("ocr_status", "Android stopped the previous OCR process. Completed pages are saved. Reopen OCR and tap Extract text to resume.")
                .apply();
            stopSelf();
            return START_STICKY;
        }
        Intent stop = new Intent(this, OcrKeepAliveService.class).setAction(ACTION_STOP);
        PendingIntent stopIntent = PendingIntent.getService(
            this, 7303, stop, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        Notification notification = builder
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("PageForge is processing your document")
            .setContentText("OCR continues while you use other apps. Completed pages are saved.")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Stop OCR", stopIntent)
            .build();
        startForeground(NOTIFICATION_ID, notification);
        return START_NOT_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
