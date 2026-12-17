package com.abhvik.scribd2text;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class FloatingOverlayService extends Service {
    private static final String BASE = "http://127.0.0.1:8765";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private WindowManager wm;
    private View pill;
    private View panel;
    private View calibrationLayer;
    private TextView pillText;
    private volatile String jobId;
    private boolean calibrating = false;
    private String lastMismatchProfile = "";
    private final Runnable profileCheck = new Runnable() {
        @Override public void run() {
            if (!calibrating && jobId == null) checkCalibrationProfile();
            handler.postDelayed(this, 1800);
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        createNotification();
        showPill();
        handler.postDelayed(profileCheck, 1800);
    }

    private void createNotification() {
        String channel = "scribd2text_overlay";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel c = new NotificationChannel(channel, "Scribd2Text overlay", NotificationManager.IMPORTANCE_LOW);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);
        }
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent pending = PendingIntent.getActivity(this, 1, open,
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, channel) : new Notification.Builder(this);
        builder.setContentTitle("Scribd2Text is ready")
                .setContentText("Floating capture controls are active")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setContentIntent(pending).setOngoing(true);
        startForeground(41, builder.build());
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); return d;
    }

    private WindowManager.LayoutParams params(int width, int height, int flags) {
        return new WindowManager.LayoutParams(width, height,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags, PixelFormat.TRANSLUCENT);
    }

    private void showPill() {
        if (pill != null) return;
        TextView b = new TextView(this);
        pillText = b;
        b.setText("S2T"); b.setTextColor(Color.WHITE); b.setTextSize(14); b.setGravity(Gravity.CENTER);
        b.setPadding(18, 12, 18, 12); b.setBackground(shape(Color.rgb(35, 45, 72), 48));
        b.setElevation(12);
        WindowManager.LayoutParams lp = params(WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        lp.gravity = Gravity.TOP | Gravity.END; lp.x = 18; lp.y = 180;
        b.setOnTouchListener(new View.OnTouchListener() {
            private int sx, sy; private float downX, downY; private boolean moved;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    sx = lp.x; sy = lp.y; downX = e.getRawX(); downY = e.getRawY(); moved = false; return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    int dx = (int)(downX - e.getRawX()); int dy = (int)(e.getRawY() - downY);
                    if (Math.abs(dx) + Math.abs(dy) > 8) moved = true;
                    lp.x = Math.max(0, sx + dx); lp.y = Math.max(0, sy + dy); wm.updateViewLayout(pill, lp); return true;
                }
                if (e.getAction() == MotionEvent.ACTION_UP) { if (!moved) openPanel(); return true; }
                return false;
            }
        });
        pill = b; wm.addView(pill, lp);
    }

    private void openPanel() {
        if (panel != null) { wm.removeView(panel); panel = null; return; }
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(12, 10, 12, 10);
        box.setBackground(shape(Color.rgb(22, 29, 46), 24));
        addAction(box, "Extract current document", this::startCapture);
        addAction(box, "Stop capture", this::stopCapture);
        addAction(box, "Hide controls", () -> { if (panel != null) { wm.removeView(panel); panel = null; } });
        WindowManager.LayoutParams lp = params(WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        lp.gravity = Gravity.TOP | Gravity.END; lp.x = 18; lp.y = 245;
        panel = box; wm.addView(panel, lp);
    }

    private void addAction(LinearLayout parent, String label, Runnable action) {
        Button b = new Button(this); b.setText(label); b.setAllCaps(false);
        parent.addView(b); b.setOnClickListener(v -> { if (panel != null) { wm.removeView(panel); panel = null; } action.run(); });
    }

    private void removeCalibrationLayer() {
        if (calibrationLayer != null) { try { wm.removeView(calibrationLayer); } catch (Exception ignored) {} calibrationLayer = null; }
        calibrating = false;
    }

    private void startCapture() {
        new Thread(() -> {
            try {
                JSONObject result = post("/phone/start-current", new JSONObject().put("lang", "eng"));
                jobId = result.getString("job_id");
                handler.post(() -> { pillText.setText("Stop"); toast("Capture started"); });
                pollJob();
            } catch (Exception e) {
                String message = e.getMessage() == null ? "Bridge unavailable" : e.getMessage();
                handler.post(() -> toast(message));
            }
        }).start();
    }

    private void stopCapture() {
        String current = jobId;
        if (current == null) { toast("No capture is running"); return; }
        new Thread(() -> {
            try {
                post("/phone/stop/" + current, new JSONObject());
                handler.post(() -> toast("Stop requested. Saving captured pages..."));
            } catch (Exception e) { handler.post(() -> toast("Stop failed: " + e.getMessage())); }
        }).start();
    }

    private void pollJob() {
        while (jobId != null) {
            String current = jobId;
            try {
                JSONObject state = get("/phone/status/" + current);
                String status = state.optString("status");
                if ("stopping".equals(status)) handler.post(() -> pillText.setText("..."));
                if ("complete".equals(status) || "error".equals(status)) {
                    jobId = null;
                    handler.post(() -> { pillText.setText("S2T"); toast("complete".equals(status) ? "Capture finished. Check Termux output folder." : "Capture failed: " + state.optString("error")); });
                    return;
                }
                Thread.sleep(900);
            } catch (Exception e) {
                handler.post(() -> toast("Capture status unavailable: " + e.getMessage()));
                return;
            }
        }
    }

    private void checkCalibrationProfile() {
        new Thread(() -> {
            try {
                JSONObject state = get("/phone/calibration-status");
                if (state.optBoolean("has_any_calibration") && !state.optBoolean("has_calibration")) {
                    String profile = state.optInt("width") + "x" + state.optInt("height");
                    if (!profile.equals(lastMismatchProfile)) {
                        lastMismatchProfile = profile;
                        handler.post(() -> { toast("Screen changed. Recalibrate the next-page button."); beginCalibration(); });
                    }
                }
            } catch (Exception ignored) { }
        }).start();
    }

    private JSONObject post(String path, JSONObject body) throws Exception { return request(path, "POST", body); }
    private JSONObject get(String path) throws Exception { return request(path, "GET", null); }
    private JSONObject request(String path, String method, JSONObject body) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(BASE + path).openConnection();
        c.setRequestMethod(method); c.setConnectTimeout(1800); c.setReadTimeout(2500);
        if (body != null) {
            c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream out = c.getOutputStream()) { out.write(body.toString().getBytes("UTF-8")); }
        }
        int code = c.getResponseCode();
        InputStream stream = code >= 400 ? c.getErrorStream() : c.getInputStream();
        StringBuilder text = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream))) {
            String line; while ((line = reader.readLine()) != null) text.append(line);
        }
        c.disconnect();
        JSONObject result = new JSONObject(text.toString());
        if (code >= 400) throw new Exception(result.optString("error", "Local bridge returned HTTP " + code));
        return result;
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    @Override public int onStartCommand(Intent intent, int flags, int startId) { showPill(); return START_STICKY; }
    @Override public void onDestroy() {
        handler.removeCallbacks(profileCheck);
        if (pill != null) wm.removeView(pill);
        if (panel != null) wm.removeView(panel);
        removeCalibrationLayer();
        super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
