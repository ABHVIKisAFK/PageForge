package com.abhvik.scribd2text;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    private static final int OVERLAY_REQUEST = 4102;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(28, 36, 28, 28);
        root.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("Scribd2Text floating controls");
        title.setTextSize(22);
        root.addView(title);
        TextView info = new TextView(this);
        info.setPadding(0, 18, 0, 22);
        info.setText("Start the local Termux bridge first:\\n\\npython -m scribd2text.web\\n\\nKeep it running, open your document in Scribd, switch to full-screen, then enable the overlay below. The floating pill provides Extract and Stop. Page turns use an automatic left swipe; no button calibration is needed.");
        root.addView(info);
        Button start = new Button(this);
        start.setText("Enable floating controls");
        root.addView(start);
        Button termux = new Button(this);
        termux.setText("Open Termux");
        root.addView(termux);
        start.setOnClickListener(v -> enableOverlay());
        termux.setOnClickListener(v -> {
            Intent launch = getPackageManager().getLaunchIntentForPackage("com.termux");
            if (launch != null) startActivity(launch);
        });
        setContentView(root);
        if (Settings.canDrawOverlays(this)) startOverlayService();
    }

    private void enableOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivityForResult(intent, OVERLAY_REQUEST);
        } else startOverlayService();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == OVERLAY_REQUEST && Settings.canDrawOverlays(this)) startOverlayService();
    }

    private void startOverlayService() {
        Intent service = new Intent(this, FloatingOverlayService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(service); else startService(service);
        finish();
    }
}
