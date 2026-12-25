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

/** Dedicated tablet workspace. Phone MainActivity is not used as the tablet launcher. */
public class TabletMainActivity extends Activity {
    private static final int ORANGE = Color.rgb(230, 103, 37);
    private static final int INK = Color.rgb(42, 34, 29);
    private static final int MUTED = Color.rgb(125, 111, 101);
    private LinearLayout page;
    private int selected = 0;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) selected = state.getInt("tablet_tab", 0);
        getWindow().setStatusBarColor(Color.rgb(255, 248, 242));
        getWindow().setNavigationBarColor(Color.rgb(255, 248, 242));
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        render();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt("tablet_tab", selected);
        super.onSaveInstanceState(out);
    }

    private void render() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setBackgroundColor(Color.rgb(255, 248, 242));

        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setPadding(dp(16), dp(24), dp(16), dp(18));
        rail.setBackgroundColor(Color.WHITE);
        TextView brand = new TextView(this);
        brand.setText("PageForge");
        brand.setTextColor(INK);
        brand.setTextSize(23);
        brand.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        brand.setPadding(dp(8), dp(8), dp(8), dp(26));
        rail.addView(brand);
        String[] labels = {"Home", "Capture", "OCR", "AI Reader", "Photos to PDF", "Viewer", "Settings"};
        for (int i = 0; i < labels.length; i++) {
            final int tab = i;
            TextView item = new TextView(this);
            item.setText(labels[i]);
            item.setTextSize(14);
            item.setTextColor(selected == i ? ORANGE : MUTED);
            item.setTypeface(Typeface.DEFAULT, selected == i ? Typeface.BOLD : Typeface.NORMAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(14), dp(15), dp(14), dp(15));
            if (selected == i) item.setBackground(round(Color.rgb(255, 239, 226), 16));
            item.setOnClickListener(v -> { selected = tab; render(); });
            rail.addView(item);
        }
        root.addView(rail, new LinearLayout.LayoutParams(dp(205), -1));

        ScrollView scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(34), dp(28), dp(34), dp(36));
        scroller.addView(page);
        root.addView(scroller, new LinearLayout.LayoutParams(0, -1, 1f));
        setContentView(root);

        TextView eyebrow = text("PAGEFORGE  /  TABLET WORKSPACE", 11, ORANGE, true);
        page.addView(eyebrow);
        TextView heading = text(new String[]{"Your workspace", "Viewer capture", "OCR workspace",
                "AI Reader", "Photos to PDF", "Document library", "Preferences"}[selected],
                30, INK, true);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(-1, -2);
        hp.topMargin = dp(8);
        page.addView(heading, hp);
        TextView intro = text(new String[]{
                "A roomier workspace designed for large screens.",
                "Capture pages from a document viewer with horizontal tablet page-turn gestures.",
                "Recognise text from PDFs and images, then reconstruct or export it.",
                "Ask questions about imported PDFs and extracted text.",
                "Combine selected images into a single PDF.",
                "Open saved PDFs, exported text and captured pages.",
                "Manage appearance, permissions and API providers."
        }[selected], 15, MUTED, false);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(-1, -2);
        ip.topMargin = dp(8);
        ip.bottomMargin = dp(26);
        page.addView(intro, ip);

        if (selected == 0) {
            addCard("OCR WORKSPACE", "Recognise text from PDFs and images.", "Open OCR", OcrActivity.class);
            addCard("VIEWER CAPTURE", "Capture pages from a viewer. Tablet edition uses horizontal swipes.", "Open capture", null, 1);
            addCard("AI READER", "Import a PDF and ask questions about its contents.", "Open AI Reader", AiReaderActivity.class);
            addCard("DOCUMENT LIBRARY", "Browse saved PDFs, text files and captured pages.", "Open Viewer", SavedFilesActivity.class);
            addCard("PHOTOS TO PDF", "Combine photos, including PageForge captures, into a PDF.", "Open converter", PhotoToPdfActivity.class);
        } else if (selected == 1) {
            addCard("CAPTURE CONTROLS", "Use the floating capture controls. Enable Accessibility for automatic horizontal page turns.", "Open capture guidance", null, 1);
            addCard("ACCESSIBILITY", "Enable PageForge's auto-scroll service in Android settings.", "Open accessibility settings", null, 2);
        } else if (selected == 2) addCard("OCR", "The tablet edition uses the same OCR engine and local settings as PageForge.", "Open OCR", OcrActivity.class);
        else if (selected == 3) addCard("AI READER", "Import PDFs directly or use saved extracted text.", "Open AI Reader", AiReaderActivity.class);
        else if (selected == 4) addCard("PHOTO TO PDF", "Select multiple photos and export one PDF.", "Choose photos", PhotoToPdfActivity.class);
        else if (selected == 5) addCard("DOCUMENT LIBRARY", "Browse your saved PageForge files.", "Open Viewer", SavedFilesActivity.class);
        else {
            addCard("APP SETTINGS", "API keys, appearance, storage and app preferences remain available.", "Open settings", null, 3);
            addCard("API PROVIDERS", "Manage Gemini, Groq and OCR provider keys on this device.", "Manage API keys", ApiSettingsActivity.class);
        }
    }

    private void addCard(String title, String description, String action, Class<?> target) {
        addCard(title, description, action, target, 0);
    }
    private void addCard(String title, String description, String action, Class<?> target, int route) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(22), dp(20), dp(22), dp(20));
        card.setBackground(round(Color.WHITE, 20));
        TextView h = text(title, 12, ORANGE, true);
        card.addView(h);
        TextView body = text(description, 16, INK, false);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, -2);
        bp.topMargin = dp(9);
        card.addView(body, bp);
        Button button = new Button(this);
        button.setText(action);
        button.setTextColor(Color.WHITE);
        button.setAllCaps(false);
        button.setBackground(round(ORANGE, 14));
        LinearLayout.LayoutParams btn = new LinearLayout.LayoutParams(-2, dp(48));
        btn.topMargin = dp(16);
        card.addView(button, btn);
        button.setOnClickListener(v -> {
            if (target != null) startActivity(new Intent(this, target));
            else if (route == 1) startActivity(new Intent(this, MainActivity.class));
            else if (route == 2) startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
            else if (route == 3) startActivity(new Intent(this, MainActivity.class));
        });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.bottomMargin = dp(16);
        page.addView(card, cp);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
