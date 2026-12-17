package com.pageforge.capture;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;

public class ProjectionPermissionActivity extends Activity {
    private static final int REQUEST_CAPTURE = 4301;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!getSharedPreferences("pageforge", MODE_PRIVATE)
                .getBoolean("authorized_use_confirmed", false)) {
            Toast.makeText(this, "Enable the pill from PageForge and confirm document permission first.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        MediaProjectionManager manager =
                (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        if (manager == null) {
            Toast.makeText(this, "Android screen capture is unavailable.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        startActivityForResult(manager.createScreenCaptureIntent(), REQUEST_CAPTURE);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_CAPTURE) {
            finish();
            return;
        }
        if (resultCode != RESULT_OK || data == null) {
            Toast.makeText(this, "Screen capture permission was declined.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        Intent service = new Intent(this, CaptureService.class);
        service.putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode);
        service.putExtra(CaptureService.EXTRA_RESULT_DATA, data);
        service.putExtra(CaptureService.EXTRA_INTERVAL_MS, 1500L);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(service);
        } else {
            startService(service);
        }
        // Return to the app that was visible before the permission flow (for example, the document viewer).
        moveTaskToBack(true);
        finish();
    }
}
