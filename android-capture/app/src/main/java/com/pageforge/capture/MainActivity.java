package com.pageforge.capture;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int REQUEST_OVERLAY = 4201;
    private static final int REQUEST_NOTIFICATIONS = 4202;
    private CheckBox authorizationCheck;
    private TextView statusText;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = dp(20);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("PageForge Capture");
        title.setTextSize(26);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        content.addView(title, matchWrap());

        TextView explanation = new TextView(this);
        explanation.setText(
                "Enable the floating PageForge pill, then switch to a document you own or are "
                + "authorised to reproduce. Tap Extract on the pill to request Android screen "
                + "capture permission and begin sampling at 1.5-second intervals. Tap Stop on "
                + "the pill whenever you are finished. Scroll manually between pages."
        );
        explanation.setTextSize(16);
        explanation.setPadding(0, dp(14), 0, dp(18));
        content.addView(explanation, matchWrap());

        authorizationCheck = new CheckBox(this);
        authorizationCheck.setText(
                "I own this document or have permission to capture and reproduce it."
        );
        authorizationCheck.setTextSize(15);
        content.addView(authorizationCheck, matchWrap());

        Button enableButton = new Button(this);
        enableButton.setText("Enable floating pill");
        enableButton.setOnClickListener(view -> enablePill());
        LinearLayout.LayoutParams buttonParams = matchWrap();
        buttonParams.topMargin = dp(22);
        content.addView(enableButton, buttonParams);

        statusText = new TextView(this);
        statusText.setText(
                "The pill does not start capture automatically. You must tap Extract each time. "
                + "Images are saved to Pictures/PageForge/Captures."
        );
        statusText.setTextSize(14);
        statusText.setPadding(0, dp(18), 0, 0);
        content.addView(statusText, matchWrap());

        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        setContentView(scroll);
    }

    private void enablePill() {
        if (!authorizationCheck.isChecked()) {
            Toast.makeText(this,
                    "Confirm that you have permission to reproduce this document.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        getSharedPreferences("pageforge", MODE_PRIVATE)
                .edit().putBoolean("authorized_use_confirmed", true).apply();

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQUEST_NOTIFICATIONS
            );
            statusText.setText("Grant notification permission, then tap Enable floating pill again.");
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            Intent overlayIntent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
            );
            startActivityForResult(overlayIntent, REQUEST_OVERLAY);
            statusText.setText("Allow PageForge to display over other apps, then return here.");
            return;
        }
        startPillService();
    }

    private void startPillService() {
        Intent service = new Intent(this, PillService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(service);
        } else {
            startService(service);
        }
        statusText.setText("Floating pill enabled. Tap Extract on it when your authorised document is open.");
        Toast.makeText(this, "PageForge pill enabled", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Settings.canDrawOverlays(this)
                && getSharedPreferences("pageforge", MODE_PRIVATE)
                .getBoolean("authorized_use_confirmed", false)) {
            // Do not auto-start capture. The user can explicitly enable the pill again.
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_OVERLAY) {
            if (Settings.canDrawOverlays(this)) {
                startPillService();
            } else {
                statusText.setText("Overlay permission was not granted.");
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_NOTIFICATIONS) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                enablePill();
            } else {
                statusText.setText("Notification permission is needed for the capture status and Stop notification.");
            }
        }
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
