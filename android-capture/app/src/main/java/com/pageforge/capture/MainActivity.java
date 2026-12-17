package com.pageforge.capture;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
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

    private static final int BG = Color.rgb(12, 17, 34);
    private static final int SURFACE = Color.rgb(24, 31, 55);
    private static final int SURFACE_ALT = Color.rgb(31, 42, 67);
    private static final int TEXT = Color.rgb(244, 247, 255);
    private static final int MUTED = Color.rgb(174, 187, 211);
    private static final int ACCENT = Color.rgb(133, 157, 255);

    private CheckBox authorizationCheck;
    private TextView statusText;
    private TextView statusDot;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(0);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackground(gradient(new int[]{Color.rgb(11, 17, 36), Color.rgb(25, 27, 61), Color.rgb(10, 48, 58)}));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int side = dp(22);
        content.setPadding(side, dp(28), side, dp(30));

        TextView title = text("PageForge", 30, TEXT, true);
        title.setGravity(Gravity.CENTER);
        title.setLetterSpacing(-0.025f);
        LinearLayout.LayoutParams titleParams = matchWrap();
        titleParams.bottomMargin = dp(28);
        content.addView(title, titleParams);
        TextView subtitle = text("A calmer way to collect and keep pages.", 14, MUTED, false);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subtitleParams = matchWrap();
        subtitleParams.topMargin = dp(-20);
        subtitleParams.bottomMargin = dp(25);
        content.addView(subtitle, subtitleParams);

        LinearLayout stepsCard = card();
        TextView howTitle = text("HOW IT WORKS", 11, MUTED, true);
        howTitle.setLetterSpacing(0.08f);
        stepsCard.addView(howTitle, matchWrap());
        addStep(stepsCard, "01", "Enable the extraction tool", "Keep the extraction controls available over your document.");
        addStep(stepsCard, "02", "Open your document", "Switch to a document you own or have permission to reproduce.");
        addStep(stepsCard, "03", "Extract automatically", "PageForge scrolls down and captures each settled view. Tap Stop to build your PDF.");
        LinearLayout.LayoutParams stepsParams = matchWrap();
        stepsParams.bottomMargin = dp(18);
        content.addView(stepsCard, stepsParams);

        LinearLayout permissionCard = card();
        TextView permissionTitle = text("PERMISSION CHECK", 11, MUTED, true);
        permissionTitle.setLetterSpacing(0.08f);
        permissionCard.addView(permissionTitle, matchWrap());

        authorizationCheck = new CheckBox(this);
        authorizationCheck.setText("I own this document or have permission to capture and reproduce it.");
        authorizationCheck.setTextColor(TEXT);
        authorizationCheck.setTextSize(14);
        authorizationCheck.setTypeface(font(false));
        authorizationCheck.setButtonTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{ACCENT, MUTED}));
        authorizationCheck.setPadding(0, dp(12), 0, dp(4));
        permissionCard.addView(authorizationCheck, matchWrap());

        LinearLayout.LayoutParams permissionParams = matchWrap();
        permissionParams.bottomMargin = dp(18);
        content.addView(permissionCard, permissionParams);

        Button filesButton = new Button(this);
        filesButton.setText("Saved files  →");
        filesButton.setAllCaps(false);
        filesButton.setTextSize(15);
        filesButton.setTextColor(TEXT);
        filesButton.setTypeface(font(true));
        filesButton.setPadding(dp(18), dp(7), dp(18), dp(7));
        filesButton.setBackground(gradientRound(new int[]{Color.rgb(48, 61, 98), Color.rgb(31, 62, 77)}, dp(18)));
        filesButton.setElevation(0);
        filesButton.setOnClickListener(view ->
                startActivity(new Intent(this, SavedFilesActivity.class)));
        LinearLayout.LayoutParams filesParams = matchWrap();
        filesParams.topMargin = dp(12);
        filesParams.height = dp(54);
        content.addView(filesButton, filesParams);

        Button scrollPermissionButton = new Button(this);
        scrollPermissionButton.setText("Enable automatic scrolling  →");
        scrollPermissionButton.setAllCaps(false);
        scrollPermissionButton.setTextSize(14);
        scrollPermissionButton.setTextColor(TEXT);
        scrollPermissionButton.setTypeface(font(true));
        scrollPermissionButton.setBackground(gradientRound(new int[]{Color.rgb(42, 54, 87), Color.rgb(28, 54, 69)}, dp(18)));
        scrollPermissionButton.setElevation(0);
        scrollPermissionButton.setOnClickListener(view -> {
            setStatus("In Accessibility settings, enable PageForge Auto Scroll. It only sends scroll gestures.");
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        });
        LinearLayout.LayoutParams scrollPermissionParams = matchWrap();
        scrollPermissionParams.height = dp(52);
        scrollPermissionParams.bottomMargin = dp(10);
        content.addView(scrollPermissionButton, scrollPermissionParams);

        Button enableButton = new Button(this);
        enableButton.setText("Enable extraction tool");
        enableButton.setAllCaps(false);
        enableButton.setTextSize(15);
        enableButton.setTextColor(Color.rgb(12, 15, 24));
        enableButton.setTypeface(font(true));
        enableButton.setLetterSpacing(0.01f);
        enableButton.setPadding(dp(18), dp(7), dp(18), dp(7));
        enableButton.setBackground(gradientRound(new int[]{Color.rgb(157, 174, 255), Color.rgb(91, 211, 198)}, dp(18)));
        enableButton.setElevation(0);
        enableButton.setOnClickListener(view -> enablePill());
        LinearLayout.LayoutParams buttonParams = matchWrap();
        buttonParams.height = dp(56);
        content.addView(enableButton, buttonParams);

        LinearLayout statusCard = new LinearLayout(this);
        statusCard.setGravity(Gravity.CENTER_VERTICAL);
        statusCard.setOrientation(LinearLayout.HORIZONTAL);
        statusCard.setPadding(dp(15), dp(14), dp(15), dp(14));
        statusCard.setBackground(gradientRound(new int[]{Color.rgb(35, 48, 77), Color.rgb(23, 49, 65)}, dp(16)));
        LinearLayout.LayoutParams statusParams = matchWrap();
        statusParams.topMargin = dp(18);
        content.addView(statusCard, statusParams);

        statusDot = text("●", 12, ACCENT, true);
        statusCard.addView(statusDot, new LinearLayout.LayoutParams(dp(20), -2));
        statusText = text("Ready when you are. Capture starts only after you tap Extract.", 13, MUTED, false);
        statusText.setLineSpacing(dp(3), 1f);
        statusCard.addView(statusText, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView footer = text(
                "Pages are saved in Pictures/PageForge/Captures. The finished PDF is saved in Documents/PageForge.",
                12, MUTED, false);
        footer.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams footerParams = matchWrap();
        footerParams.topMargin = dp(18);
        content.addView(footer, footerParams);

        scroll.addView(content);
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(page);
    }

    private void addStep(LinearLayout parent, String number, String heading, String detail) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setPadding(0, dp(17), 0, 0);

        TextView index = text(number, 12, ACCENT, true);
        index.setGravity(Gravity.TOP);
        row.addView(index, new LinearLayout.LayoutParams(dp(34), -2));

        LinearLayout copy = new LinearLayout(this);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.addView(text(heading, 15, TEXT, true), matchWrap());
        TextView description = text(detail, 13, MUTED, false);
        description.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams detailParams = matchWrap();
        detailParams.topMargin = dp(4);
        copy.addView(description, detailParams);
        row.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));
        parent.addView(row, matchWrap());
    }

    private LinearLayout card() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setPadding(dp(18), dp(18), dp(18), dp(18));
        view.setBackground(gradientRound(new int[]{Color.rgb(34, 43, 73), Color.rgb(25, 38, 62)}, dp(20)));
        return view;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(font(bold));
        return view;
    }

    private Typeface font(boolean bold) {
        try {
            Typeface face = Typeface.createFromAsset(getAssets(), "fonts/manrope_variable.ttf");
            return Typeface.create(face, bold ? Typeface.BOLD : Typeface.NORMAL);
        } catch (RuntimeException missingFont) {
            return Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL);
        }
    }
    private GradientDrawable gradient(int[] colors) {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
    }

    private GradientDrawable gradientRound(int[] colors, int radius) {
        GradientDrawable shape = gradient(colors);
        shape.setCornerRadius(radius);
        return shape;
    }

    private GradientDrawable roundRect(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radius);
        return shape;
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
            setStatus("Allow notifications, then tap Enable extraction tool again.");
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            Intent overlayIntent = new Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())
            );
            startActivityForResult(overlayIntent, REQUEST_OVERLAY);
            setStatus("Allow display over other apps, then return to PageForge.");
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
        setStatus("Extraction tool enabled. Open your document and tap Extract.");
        Toast.makeText(this, "PageForge extraction tool enabled", Toast.LENGTH_SHORT).show();
    }

    private void setStatus(String message) {
        if (statusText != null) statusText.setText(message);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_OVERLAY) {
            if (Settings.canDrawOverlays(this)) {
                startPillService();
            } else {
                setStatus("Overlay permission was not granted.");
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
                setStatus("Notification permission is needed for capture status and Stop controls.");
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
