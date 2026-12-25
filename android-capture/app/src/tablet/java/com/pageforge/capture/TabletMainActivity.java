package com.pageforge.capture;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Dedicated large-screen workspace. Core tools and services are shared with mobile. */
public class TabletMainActivity extends Activity {
    private static final int ORANGE = Color.rgb(230, 103, 37);
    private static final int INK = Color.rgb(43, 34, 29);
    private static final int MUTED = Color.rgb(126, 111, 101);
    private static final int BACKGROUND = Color.rgb(255, 248, 242);
    private LinearLayout page;
    private LinearLayout cardsRow;
    private int cardsInRow;
    private int cardsPerRow = 1;
    private int selected = 0;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) selected = Math.max(0, Math.min(6, state.getInt("tablet_tab", 0)));
        getWindow().setStatusBarColor(BACKGROUND);
        getWindow().setNavigationBarColor(BACKGROUND);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        render();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("tablet_tab", selected);
        super.onSaveInstanceState(out);
    }

    private void render() {
        float density = getResources().getDisplayMetrics().density;
        int availableDp = Math.round(getResources().getDisplayMetrics().widthPixels / density) - 210 - 64;
        cardsPerRow = availableDp >= 620 ? 2 : 1;
        cardsRow = null;
        cardsInRow = 0;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(BACKGROUND);

        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setPadding(dp(18), dp(25), dp(18), dp(20));
        rail.setBackgroundColor(Color.WHITE);

        TextView brand = text("PageForge", 23, INK, true);
        brand.setPadding(dp(8), dp(8), dp(8), dp(4));
        rail.addView(brand);
        TextView edition = text("TABLET EDITION", 10, ORANGE, true);
        edition.setLetterSpacing(0.12f);
        edition.setPadding(dp(9), 0, 0, dp(28));
        rail.addView(edition);

        String[] labels = {"Home", "Capture", "OCR", "AI Reader", "Photos to PDF", "Viewer", "Settings"};
        for (int i = 0; i < labels.length; i++) {
            final int tab = i;
            LinearLayout item = new LinearLayout(this);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(13), dp(13), dp(12), dp(13));
            item.setBackground(round(selected == i ? Color.rgb(255, 239, 226) : Color.TRANSPARENT, 13));
            View marker = new View(this);
            marker.setBackground(round(selected == i ? ORANGE : Color.TRANSPARENT, 3));
            item.addView(marker, new LinearLayout.LayoutParams(dp(4), dp(22)));
            TextView label = text(labels[i], 14, selected == i ? ORANGE : MUTED, selected == i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.leftMargin = dp(11);
            item.addView(label, lp);
            item.setOnClickListener(v -> { selected = tab; render(); });
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
            ip.bottomMargin = dp(5);
            rail.addView(item, ip);
        }
        root.addView(rail, new LinearLayout.LayoutParams(dp(210), -1));

        ScrollView scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(34), dp(30), dp(34), dp(38));
        scroller.addView(page);
        root.addView(scroller, new LinearLayout.LayoutParams(0, -1, 1f));
        setContentView(root);

        TextView eyebrow = text("WORKSPACE  /  " + labels[selected].toUpperCase(), 11, ORANGE, true);
        eyebrow.setLetterSpacing(0.10f);
        page.addView(eyebrow);

        String[] titles = {"Your workspace", "Viewer capture", "OCR workspace",
                "AI Reader", "Photos to PDF", "Document library", "Preferences"};
        TextView heading = text(titles[selected], 32, INK, true);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = dp(9);
        page.addView(heading, hp);

        String[] intros = {
                "Your documents and tools, arranged for a larger screen.",
                "Capture pages from a document viewer using PageForge's existing capture controls.",
                "Recognise text from PDFs and images, then review and export the result.",
                "Import a PDF and ask questions about its contents.",
                "Combine selected images into a single PDF document.",
                "Find PDFs, extracted text and captured pages saved by PageForge.",
                "Manage the API providers used by PageForge on this device."
        };
        TextView intro = text(intros[selected], 15, MUTED, false);
        LinearLayout.LayoutParams introParams = new LinearLayout.LayoutParams(-1, -2);
        introParams.topMargin = dp(8);
        introParams.bottomMargin = dp(25);
        page.addView(intro, introParams);

        if (selected == 0) {
            addCard("OCR WORKSPACE", "Recognise text from PDFs and images, then reconstruct or export it.",
                    "Open OCR", OcrActivity.class);
            addCard("CAPTURE", "Open PageForge's capture controls and accessibility setup.",
                    "Open PageForge controls", MainActivity.class);
            addCard("AI READER", "Import a PDF and ask questions about the document.",
                    "Open AI Reader", AiReaderActivity.class);
            addCard("DOCUMENT LIBRARY", "Browse saved PDFs, extracted text and captured pages.",
                    "Open Viewer", SavedFilesActivity.class);
            addCard("PHOTOS TO PDF", "Combine selected images into a single PDF.",
                    "Open converter", PhotoToPdfActivity.class);
        } else if (selected == 1) {
            addCard("CAPTURE CONTROLS", "Use the existing PageForge capture controls. This tablet edition does not replace or modify the scrolling service.",
                    "Open PageForge controls", MainActivity.class);
            addCard("ACCESSIBILITY SETUP", "If automatic scrolling is not enabled yet, manage PageForge's accessibility permission in Android settings.",
                    "Open accessibility settings", null, 2);
        } else if (selected == 2) {
            addCard("OCR", "Use the same OCR engine, local processing options and saved settings as the mobile edition.",
                    "Open OCR", OcrActivity.class);
            addCard("RECONSTRUCTION", "Review recognised text and export your document from the OCR workflow.",
                    "Open OCR workspace", OcrActivity.class);
        } else if (selected == 3) {
            addCard("AI READER", "Import PDFs directly or work with text already extracted by PageForge.",
                    "Open AI Reader", AiReaderActivity.class);
            addCard("API PROVIDERS", "Manage the AI Reader provider key in PageForge settings.",
                    "Manage API keys", ApiSettingsActivity.class);
        } else if (selected == 4) {
            addCard("PHOTO TO PDF", "Select multiple images, arrange them and export one PDF.",
                    "Choose photos", PhotoToPdfActivity.class);
        } else if (selected == 5) {
            addCard("DOCUMENT LIBRARY", "Browse and open your saved PageForge files.",
                    "Open Viewer", SavedFilesActivity.class);
        } else {
            addCard("API PROVIDERS", "Manage Gemini, Groq and OCR provider keys on this device.",
                    "Manage API keys", ApiSettingsActivity.class);
            addCard("ANDROID PERMISSIONS", "Review the app's system permissions and accessibility access.",
                    "Open app settings", null, 3);
        }
    }

    private void addCard(String title, String description, String action, Class<?> target) {
        addCard(title, description, action, target, 0);
    }

    private void addCard(String title, String description, String action, Class<?> target, int route) {
        if (cardsRow == null || cardsInRow >= cardsPerRow) {
            cardsRow = new LinearLayout(this);
            cardsRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
            rowParams.bottomMargin = dp(15);
            page.addView(cardsRow, rowParams);
            cardsInRow = 0;
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(21), dp(20), dp(21), dp(19));
        card.setMinimumHeight(dp(210));
        card.setBackground(round(Color.WHITE, 19));

        TextView tag = text(title, 11, ORANGE, true);
        tag.setLetterSpacing(0.08f);
        card.addView(tag);

        TextView body = text(description, 15, INK, false);
        LinearLayout.LayoutParams bodyParams = new LinearLayout.LayoutParams(-1, -2);
        bodyParams.topMargin = dp(11);
        card.addView(body, bodyParams);

        View spacer = new View(this);
        card.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));

        Button button = new Button(this);
        button.setText(action);
        button.setTextColor(Color.WHITE);
        button.setTextSize(13);
        button.setAllCaps(false);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setBackground(round(ORANGE, 13));
        LinearLayout.LayoutParams buttonParams = new LinearLayout.LayoutParams(-1, dp(46));
        buttonParams.topMargin = dp(17);
        card.addView(button, buttonParams);

        button.setOnClickListener(v -> {
            if (target != null) {
                startActivity(new Intent(this, target));
            } else if (route == 2) {
                startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
            } else if (route == 3) {
                startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.parse("package:" + getPackageName())));
            }
        });

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(0, -2, 1f);
        if (cardsInRow > 0) cardParams.leftMargin = dp(15);
        cardsRow.addView(card, cardParams);
        cardsInRow++;

        if (cardsInRow == cardsPerRow) cardsRow = null;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setLineSpacing(dp(3), 1f);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
