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

    private static final int BG = Color.rgb(255, 248, 242);
    private static final int SURFACE = Color.rgb(255, 255, 255);
    private static final int SURFACE_ALT = Color.rgb(250, 239, 229);
    private static final int TEXT = Color.rgb(48, 37, 29);
    private static final int MUTED = Color.rgb(126, 108, 94);
    private static final int ACCENT = Color.rgb(230, 103, 37);

    private CheckBox authorizationCheck;
    private TextView statusText;
    private TextView statusDot;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackground(gradient(new int[]{Color.rgb(255, 249, 244), Color.rgb(255, 241, 229), Color.rgb(255, 248, 242)}));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int side = dp(22);
        content.setPadding(side, dp(24), side, dp(30));

        TextView eyebrow = text("PAGEFORGE  /  YOUR DOCUMENT SPACE", 11, ACCENT, true);
        eyebrow.setLetterSpacing(0.09f);
        content.addView(eyebrow, matchWrap());
        TextView title = text("Your pages,\norganised.", 29, TEXT, true);
        title.setLetterSpacing(-0.025f);
        LinearLayout.LayoutParams titleParams = matchWrap();
        titleParams.topMargin = dp(9);
        content.addView(title, titleParams);
        TextView subtitle = text("Capture a document from a viewer, or split a PDF already on your device into clean page images.", 14, MUTED, false);
        subtitle.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams subtitleParams = matchWrap();
        subtitleParams.topMargin = dp(7);
        subtitleParams.bottomMargin = dp(22);
        content.addView(subtitle, subtitleParams);

        LinearLayout stepsCard = card();
        TextView howTitle = text("A SIMPLE FLOW", 11, ACCENT, true);
        howTitle.setLetterSpacing(0.08f);
        stepsCard.addView(howTitle, matchWrap());
        addStep(stepsCard, "01", "Capture from a viewer", "Use the floating controls and automatic scrolling for a viewer you can access normally. If it does not report scroll events, PageForge pauses instead of guessing that the document ended.");
        addStep(stepsCard, "02", "Convert a local PDF", "Render every page directly into ordered PNG or JPEG images without scrolling another app.");
        addStep(stepsCard, "03", "Keep both workflows independent", "A viewer capture issue never blocks the local PDF converter.");
        LinearLayout.LayoutParams stepsParams = matchWrap();
        stepsParams.bottomMargin = dp(18);
        content.addView(stepsCard, stepsParams);

        LinearLayout permissionCard = card();
        TextView permissionTitle = text("BEFORE YOU START", 11, ACCENT, true);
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

        LinearLayout converterCard = card();
        TextView converterTitle = text("PDF SNAP-PAGE CONVERTER", 11, ACCENT, true);
        converterTitle.setLetterSpacing(0.08f);
        converterCard.addView(converterTitle, matchWrap());
        TextView converterDescription = text(
                "Already have the PDF? Render every page directly into PNG or JPEG, choose resolution and quality, and optionally rebuild a visual PDF.",
                13, MUTED, false);
        converterDescription.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams converterDescriptionParams = matchWrap();
        converterDescriptionParams.topMargin = dp(8);
        converterCard.addView(converterDescription, converterDescriptionParams);
        Button converterButton = new Button(this);
        converterButton.setText("Convert an existing PDF  →");
        converterButton.setAllCaps(false);
        converterButton.setTextSize(14);
        converterButton.setTextColor(Color.WHITE);
        converterButton.setTypeface(font(true));
        converterButton.setBackground(gradientRound(new int[]{Color.rgb(255, 158, 75), Color.rgb(224, 83, 27)}, dp(16)));
        converterButton.setElevation(0);
        LinearLayout.LayoutParams converterButtonParams = matchWrap();
        converterButtonParams.topMargin = dp(13);
        converterButtonParams.height = dp(52);
        converterCard.addView(converterButton, converterButtonParams);
        converterButton.setOnClickListener(view ->
                startActivity(new Intent(this, PdfSnapPageActivity.class)));
        LinearLayout.LayoutParams converterCardParams = matchWrap();
        converterCardParams.bottomMargin = dp(18);
        content.addView(converterCard, converterCardParams);

        Button filesButton = new Button(this);
        filesButton.setText("Saved files  →");
        filesButton.setAllCaps(false);
        filesButton.setTextSize(15);
        filesButton.setTextColor(Color.rgb(177, 77, 29));
        filesButton.setTypeface(font(true));
        filesButton.setPadding(dp(18), dp(7), dp(18), dp(7));
        filesButton.setBackground(gradientRound(new int[]{Color.rgb(255, 239, 226), Color.rgb(255, 226, 203)}, dp(16)));
        filesButton.setElevation(0);
        filesButton.setOnClickListener(view ->
                startActivity(new Intent(this, SavedFilesActivity.class)));
        LinearLayout.LayoutParams filesParams = matchWrap();
        filesParams.topMargin = dp(12);
        filesParams.height = dp(54);
        content.addView(filesButton, filesParams);

        Button scrollPermissionButton = new Button(this);
        scrollPermissionButton.setText("Set up automatic scrolling  →");
        scrollPermissionButton.setAllCaps(false);
        scrollPermissionButton.setTextSize(14);
        scrollPermissionButton.setTextColor(TEXT);
        scrollPermissionButton.setTypeface(font(true));
        scrollPermissionButton.setBackground(gradientRound(new int[]{Color.WHITE, Color.rgb(250, 244, 238)}, dp(16)));
        scrollPermissionButton.setElevation(0);
        scrollPermissionButton.setOnClickListener(view -> {
            setStatus("In Accessibility settings, enable PageForge Auto Scroll. It sends ordinary scroll gestures and checks for Android scroll events.");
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
        enableButton.setTextColor(Color.WHITE);
        enableButton.setTypeface(font(true));
        enableButton.setLetterSpacing(0.01f);
        enableButton.setPadding(dp(18), dp(7), dp(18), dp(7));
        enableButton.setBackground(gradientRound(new int[]{Color.rgb(255, 158, 75), Color.rgb(224, 83, 27)}, dp(17)));
        enableButton.setElevation(0);
        enableButton.setOnClickListener(view -> enablePill());
        LinearLayout.LayoutParams buttonParams = matchWrap();
        buttonParams.height = dp(56);
        content.addView(enableButton, buttonParams);

        LinearLayout statusCard = new LinearLayout(this);
        statusCard.setGravity(Gravity.CENTER_VERTICAL);
        statusCard.setOrientation(LinearLayout.HORIZONTAL);
        statusCard.setPadding(dp(15), dp(14), dp(15), dp(14));
        statusCard.setBackground(gradientRound(new int[]{Color.WHITE, Color.rgb(255, 250, 246)}, dp(16)));
        LinearLayout.LayoutParams statusParams = matchWrap();
        statusParams.topMargin = dp(18);
        content.addView(statusCard, statusParams);

        statusDot = text("●", 12, ACCENT, true);
        statusCard.addView(statusDot, new LinearLayout.LayoutParams(dp(20), -2));
        statusText = text("Choose PDF conversion for a local file, or enable the capture controls for a viewer.", 13, MUTED, false);
        statusText.setLineSpacing(dp(3), 1f);
        statusCard.addView(statusText, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView footer = text(
                "Your captured pages are saved in Pictures/PageForge/Captures. Finished PDFs go to Documents/PageForge.",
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
        GradientDrawable surface = gradientRound(new int[]{Color.WHITE, Color.rgb(255, 252, 249)}, dp(18));
        surface.setStroke(dp(1), Color.rgb(245, 232, 220));
        view.setBackground(surface);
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
            Typeface face = Typeface.createFromAsset(getAssets(), "fonts/hubhead.otf");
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
