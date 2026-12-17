package com.pageforge.capture;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int REQUEST_CAPTURE = 4101;
    private static final int REQUEST_NOTIFICATIONS = 4102;
    private CheckBox authorizationCheck;
    private Spinner intervalSpinner;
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
                "Capture visible pages from a document you own or are authorised to reproduce. "
                + "Android will show its screen-sharing permission prompt before capture starts. "
                + "Keep the document app in front and scroll manually. PageForge samples the screen "
                + "at the interval you choose and saves distinct PNG images to Pictures/PageForge/Captures."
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

        TextView intervalLabel = new TextView(this);
        intervalLabel.setText("Capture interval");
        intervalLabel.setTextSize(16);
        intervalLabel.setPadding(0, dp(20), 0, dp(8));
        content.addView(intervalLabel, matchWrap());

        intervalSpinner = new Spinner(this);
        String[] intervals = {"1 second", "2 seconds", "3 seconds", "5 seconds"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this, android.R.layout.simple_spinner_item, intervals
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        intervalSpinner.setAdapter(adapter);
        intervalSpinner.setSelection(1);
        content.addView(intervalSpinner, matchWrap());

        Button startButton = new Button(this);
        startButton.setText("Start screen capture");
        startButton.setOnClickListener(view -> requestCapture());
        LinearLayout.LayoutParams buttonParams = matchWrap();
        buttonParams.topMargin = dp(22);
        content.addView(startButton, buttonParams);

        statusText = new TextView(this);
        statusText.setText(
                "When capture starts, switch to your document. Stop it from the persistent "
                + "PageForge notification. Captures are saved locally on this device."
        );
        statusText.setTextSize(14);
        statusText.setPadding(0, dp(18), 0, 0);
        content.addView(statusText, matchWrap());

        ScrollView scroll = new ScrollView(this);
        scroll.addView(content);
        setContentView(scroll);
    }

    private void requestCapture() {
        if (!authorizationCheck.isChecked()) {
            Toast.makeText(
                    this,
                    "Confirm that you have permission to reproduce this document.",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQUEST_NOTIFICATIONS
            );
            statusText.setText("Grant notification permission, then tap Start again.");
            return;
        }
        MediaProjectionManager manager =
                (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if (manager == null) {
            statusText.setText("Android screen capture is unavailable on this device.");
            return;
        }
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CAPTURE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_CAPTURE) {
            return;
        }
        if (resultCode != RESULT_OK || data == null) {
            statusText.setText("Screen capture was not started. Android permission was declined.");
            return;
        }
        int[] intervalValues = {1000, 2000, 3000, 5000};
        int selected = Math.max(0, intervalSpinner.getSelectedItemPosition());
        Intent service = new Intent(this, CaptureService.class);
        service.putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode);
        service.putExtra(CaptureService.EXTRA_RESULT_DATA, data);
        service.putExtra(CaptureService.EXTRA_INTERVAL_MS, intervalValues[selected]);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(service);
        } else {
            startService(service);
        }
        statusText.setText(
                "Capture is running. Switch to your document and scroll manually. "
                + "Use the PageForge notification's Stop action when finished."
        );
        Toast.makeText(this, "PageForge capture started", Toast.LENGTH_SHORT).show();
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_NOTIFICATIONS) {
            statusText.setText(
                    grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED
                    ? "Notification permission granted. Tap Start again."
                    : "Notification permission is needed to show the persistent Stop control."
            );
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
