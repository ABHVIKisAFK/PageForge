package com.pageforge.capture;

import android.app.Activity;
import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.widget.RadioGroup;
import android.widget.RadioButton;
import android.widget.SeekBar;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Dedicated large-screen workspace. Core tools and services are shared with mobile. */
public class TabletMainActivity extends Activity {
    private static final int ORANGE = Color.rgb(230, 103, 37);
    private static final int PICK_APP_FONT = 7402;
    private int ink() { return PageForgeStyle.primaryText(this); }
    private int muted() { return PageForgeStyle.mutedText(this); }
    private int background() { return PageForgeStyle.background(this); }
    private int surface() { return PageForgeStyle.surface(this); }
    private LinearLayout page;
    private LinearLayout cardsRow;
    private int cardsInRow;
    private int cardsPerRow = 1;
    private int selected = 0;
    private CheckBox extractionPermissionCheck;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) selected = Math.max(0, Math.min(6, state.getInt("tablet_tab", 0)));
        PageForgeStyle.applyBars(this);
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
        root.setBackgroundColor(background());

        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setPadding(dp(18), dp(25), dp(18), dp(20));
        rail.setBackgroundColor(surface());

        TextView brand = text("PageForge", 23, ink(), true);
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
            TextView label = text(labels[i], 14, selected == i ? ORANGE : muted(), selected == i);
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
        TextView heading = text(titles[selected], 32, ink(), true);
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
        TextView intro = text(intros[selected], 15, muted(), false);
        LinearLayout.LayoutParams introParams = new LinearLayout.LayoutParams(-1, -2);
        introParams.topMargin = dp(8);
        introParams.bottomMargin = dp(25);
        page.addView(intro, introParams);

        if (selected == 0) {
            addCard("OCR WORKSPACE", "Recognise text from PDFs and images, then reconstruct or export it.",
                    "Open OCR", OcrActivity.class);
            buildHomeExtractionPill();
            addCard("AI READER", "Import a PDF and ask questions about the document.",
                    "Open AI Reader", AiReaderActivity.class);
            addCard("DOCUMENT LIBRARY", "Browse saved PDFs, extracted text and captured pages.",
                    "Open Viewer", SavedFilesActivity.class);
            addCard("PHOTOS TO PDF", "Combine selected images into a single PDF.",
                    "Open converter", PhotoToPdfActivity.class);
        } else if (selected == 1) {
            buildExtractionPill();
        } else if (selected == 2) {
            addCard("OCR", "Use the same OCR engine, local processing options and saved settings as the mobile edition.",
                    "Open OCR", OcrActivity.class);
            addCard("RECONSTRUCTION", "Review recognised text and export your document from the OCR workflow.",
                    "Open OCR workspace", OcrActivity.class);
        } else if (selected == 3) {
            addCard("AI READER", "Import PDFs directly or work with text already extracted by PageForge.",
                    "Open AI Reader", AiReaderActivity.class);
            addCard("API PROVIDERS", "Manage the AI Reader provider key in PageForge settings.",
                    "Manage API keys", TabletApiSettingsActivity.class);
        } else if (selected == 4) {
            addCard("PHOTO TO PDF", "Select multiple images, arrange them and export one PDF.",
                    "Choose photos", PhotoToPdfActivity.class);
        } else if (selected == 5) {
            addCard("DOCUMENT LIBRARY", "Browse and open your saved PageForge files.",
                    "Open Viewer", SavedFilesActivity.class);
        } else {
            buildSettings();
        }

        // Restore the shared PageForge motion language on tablet screens.
        // This animates the content and navigation rail only; capture/OCR flows stay untouched.
        PageForgeMotion.refresh(page);
        PageForgeMotion.refresh(rail);
    }

    /** Mirrors every preference and maintenance control in the mobile edition. */
    private void buildSettings() {
        addCard("APPEARANCE", "Switch between the warm light theme and the low-glare dark theme.",
                PageForgeStyle.dark(this) ? "Use light theme" : "Use dark theme", null, 10);
        addCard("FONT FAMILY", "Current font: " + currentFontName() + ". Switch between Hubhead, Sans, Serif and Monospace.",
                "Change built-in font", null, 11);
        addCard("CUSTOM APP FONT", "Import a .TTF or .OTF font for the PageForge interface. PDF reconstruction typography is unchanged.",
                "Import TTF / OTF", null, 12);
        addWidePanel("TEXT SIZE", "Text scale: " + Math.round(getSharedPreferences("pageforge", MODE_PRIVATE).getFloat("font_scale", 1f) * 100) + "%", true);
        addStorageSettings();
        addCard("RESET DISPLAY", "Restore Hubhead, default text size and the light appearance.",
                "Reset appearance", null, 13);
        addCard("BACKGROUND BATTERY ACCESS", "For reliable capture, allow PageForge unrestricted background activity and enable Autostart if Android provides it.",
                "Open app settings", null, 3);
        addCard("ACCESSIBILITY", "Enable or disable PageForge's automatic scrolling service.",
                "Accessibility settings", null, 2);
        addCard("DISPLAY OVER OTHER APPS", "Required for the floating PageForge capture controls.",
                "Overlay permission", null, 14);
        addCard("API KEYS & PROVIDERS", "Manage Groq, Gemini, OCR.space and custom compatible providers. Keys are encrypted on this device.",
                "Manage API settings", TabletApiSettingsActivity.class);
        addCard("AI READER", "Open the document assistant and ask questions about your PDFs.",
                "Open AI Reader", AiReaderActivity.class);
        addCard("APP UPDATES", "Check GitHub for the latest signed PageForge release. Updates are verified against the app signing key.",
                "Check for updates", null, 15);
        addCard("GITHUB", "View the PageForge source code and release notes.",
                "Open repository", null, 16);
        TextView note = text("Captured photos follow your storage preference. Finished capture PDFs are saved to Documents/PageForge.", 13, muted(), false);
        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(-1, -2);
        noteParams.topMargin = dp(8);
        page.addView(note, noteParams);
    }

    /** Home-screen shortcut that enables the extraction pill without opening another tab. */
    private void buildHomeExtractionPill() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(21), dp(15), dp(21), dp(13));
        panel.setBackground(round(surface(), 19));
        TextView tag = text("EXTRACTION PERMISSION", 11, ORANGE, true);
        tag.setLetterSpacing(0.08f);
        panel.addView(tag);
        extractionPermissionCheck = new CheckBox(this);
        extractionPermissionCheck.setText("I own this document or have permission to capture and reproduce it.");
        extractionPermissionCheck.setTextColor(ink());
        extractionPermissionCheck.setButtonTintList(ColorStateList.valueOf(ORANGE));
        LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(-1, -2);
        checkParams.topMargin = dp(7);
        panel.addView(extractionPermissionCheck, checkParams);
        LinearLayout.LayoutParams panelParams = new LinearLayout.LayoutParams(-1, -2);
        panelParams.bottomMargin = dp(15);
        page.addView(panel, panelParams);
        addCard("EXTRACTION VIA PILL",
                "Enable the floating extraction control from Home. Once enabled, open your document viewer and tap Extract on the pill.",
                "Enable extraction pill", null, 18);
    }

    /** Dedicated tablet-native setup for the floating extraction pill. */
    private void buildExtractionPill() {
        addCard("EXTRACTION VIA PILL", "The floating pill works over a document viewer. Enable it here, then open the document you are authorised to capture.", "Enable extraction pill", null, 18);
        addCard("AUTO-SCROLL ACCESS", "Automatic scrolling requires PageForge's accessibility service to be enabled in Android settings.", "Open accessibility settings", null, 2);
        addCard("BACKGROUND BATTERY ACCESS", "For reliable background capture, allow unrestricted battery use and enable Autostart if Android provides it.", "Open app settings", null, 3);
        addCard("STOP AND REMOVE PILL", "Stop an active capture and remove the floating PageForge control from the screen.", "Stop and remove pill", null, 19);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(21), dp(19), dp(21), dp(18));
        panel.setBackground(round(surface(), 19));
        TextView tag = text("PERMISSION CONFIRMATION", 11, ORANGE, true);
        tag.setLetterSpacing(0.08f);
        panel.addView(tag);
        extractionPermissionCheck = new CheckBox(this);
        extractionPermissionCheck.setText("I own this document or have permission to capture and reproduce it.");
        extractionPermissionCheck.setTextColor(ink());
        extractionPermissionCheck.setButtonTintList(ColorStateList.valueOf(ORANGE));
        LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(-1, -2);
        checkParams.topMargin = dp(10);
        panel.addView(extractionPermissionCheck, checkParams);
        LinearLayout.LayoutParams panelParams = new LinearLayout.LayoutParams(-1, -2);
        panelParams.bottomMargin = dp(15);
        page.addView(panel, 0, panelParams);
    }

    private void enableExtractionPill() {
        if (extractionPermissionCheck == null || !extractionPermissionCheck.isChecked()) {
            Toast.makeText(this, "Confirm that you have permission to reproduce this document.", Toast.LENGTH_LONG).show();
            return;
        }
        getSharedPreferences("pageforge", MODE_PRIVATE).edit().putBoolean("authorized_use_confirmed", true).apply();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 4202);
            return;
        }
        if (!Settings.canDrawOverlays(this)) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            return;
        }
        Intent service = new Intent(this, PillService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(service); else startService(service);
        Toast.makeText(this, "PageForge extraction pill enabled", Toast.LENGTH_SHORT).show();
    }

    private void stopAndRemovePill() {
        Intent stop = new Intent(this, CaptureService.class);
        stop.setAction(CaptureService.ACTION_STOP_AND_DISMISS);
        startService(stop);
        Toast.makeText(this, "Capture stopped and pill removed.", Toast.LENGTH_SHORT).show();
    }

    private String currentFontName() {
        String imported = getSharedPreferences("pageforge", MODE_PRIVATE).getString("custom_app_font_name", "");
        return imported.isEmpty() ? PageForgeStyle.fontFamilyLabel(this) : imported;
    }

    private void addWidePanel(String heading, String value, boolean slider) {
        cardsRow = null;
        cardsInRow = 0;
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(21), dp(19), dp(21), dp(18));
        panel.setBackground(round(surface(), 19));
        TextView tag = text(heading, 11, ORANGE, true);
        tag.setLetterSpacing(0.08f);
        panel.addView(tag);
        TextView current = text(value, 14, muted(), false);
        LinearLayout.LayoutParams currentParams = new LinearLayout.LayoutParams(-1, -2);
        currentParams.topMargin = dp(9);
        panel.addView(current, currentParams);
        if (slider) {
            SeekBar seek = new SeekBar(this);
            seek.setMax(80);
            float scale = getSharedPreferences("pageforge", MODE_PRIVATE).getFloat("font_scale", 1f);
            seek.setProgress(Math.max(0, Math.min(80, Math.round((scale - 0.8f) * 100))));
            seek.setProgressTintList(ColorStateList.valueOf(ORANGE));
            seek.setThumbTintList(ColorStateList.valueOf(ORANGE));
            panel.addView(seek, new LinearLayout.LayoutParams(-1, dp(44)));
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    float next = 0.8f + progress / 100f;
                    current.setText("Text scale: " + Math.round(next * 100) + "%");
                    if (fromUser) getSharedPreferences("pageforge", MODE_PRIVATE).edit().putFloat("font_scale", next).apply();
                }
                public void onStartTrackingTouch(SeekBar bar) {}
                public void onStopTrackingTouch(SeekBar bar) { recreate(); }
            });
        }
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(15);
        page.addView(panel, params);
    }

    private void addStorageSettings() {
        cardsRow = null;
        cardsInRow = 0;
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(21), dp(19), dp(21), dp(18));
        panel.setBackground(round(surface(), 19));
        TextView tag = text("CAPTURE PHOTO STORAGE", 11, ORANGE, true);
        tag.setLetterSpacing(0.08f);
        panel.addView(tag);
        TextView hint = text("Choose the default for every new capture. PageForge-only photos stay private in the app. Individual photos can still be saved to Gallery from Viewer.", 14, muted(), false);
        LinearLayout.LayoutParams hintParams = new LinearLayout.LayoutParams(-1, -2);
        hintParams.topMargin = dp(9);
        panel.addView(hint, hintParams);
        RadioGroup choices = new RadioGroup(this);
        choices.setOrientation(RadioGroup.VERTICAL);
        RadioButton appOnly = new RadioButton(this);
        appOnly.setId(View.generateViewId());
        appOnly.setText("Keep photos in PageForge only");
        appOnly.setTextColor(ink());
        RadioButton gallery = new RadioButton(this);
        gallery.setId(View.generateViewId());
        gallery.setText("Save captured photos to Gallery");
        gallery.setTextColor(ink());
        choices.addView(appOnly);
        choices.addView(gallery);
        String storage = getSharedPreferences("pageforge", MODE_PRIVATE).getString("capture_photo_storage", "app");
        appOnly.setChecked(!"gallery".equals(storage));
        gallery.setChecked("gallery".equals(storage));
        choices.setOnCheckedChangeListener((group, id) -> getSharedPreferences("pageforge", MODE_PRIVATE).edit()
                .putString("capture_photo_storage", id == gallery.getId() ? "gallery" : "app").apply());
        panel.addView(choices);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(15);
        page.addView(panel, params);
    }

    private void pickAppFont() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"font/otf", "font/ttf", "application/x-font-otf", "application/x-font-ttf"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_APP_FONT);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_APP_FONT || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            String displayName = "custom-font.ttf";
            try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (index >= 0) displayName = cursor.getString(index);
                }
            }
            String lower = displayName.toLowerCase(Locale.ROOT);
            if (!lower.endsWith(".ttf") && !lower.endsWith(".otf")) throw new IllegalArgumentException("Choose a .TTF or .OTF file.");
            File target = new File(getFilesDir(), "pageforge_app_font" + (lower.endsWith(".otf") ? ".otf" : ".ttf"));
            try (InputStream in = getContentResolver().openInputStream(uri); FileOutputStream out = new FileOutputStream(target)) {
                if (in == null) throw new IllegalStateException("Could not read the font.");
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            }
            Typeface.createFromFile(target);
            getSharedPreferences("pageforge", MODE_PRIVATE).edit()
                    .putString("custom_app_font_path", target.getAbsolutePath())
                    .putString("custom_app_font_name", displayName).apply();
            Toast.makeText(this, "App font applied: " + displayName, Toast.LENGTH_LONG).show();
            recreate();
        } catch (Exception error) {
            Toast.makeText(this, "Could not import font: " + error.getMessage(), Toast.LENGTH_LONG).show();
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
        card.setBackground(round(surface(), 19));

        TextView tag = text(title, 11, ORANGE, true);
        tag.setLetterSpacing(0.08f);
        card.addView(tag);

        TextView body = text(description, 15, ink(), false);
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
        button.setTypeface(PageForgeStyle.typeface(this, Typeface.BOLD));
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
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } else if (route == 10) {
                getSharedPreferences("pageforge", MODE_PRIVATE).edit().putBoolean("dark_mode", !PageForgeStyle.dark(this)).apply();
                recreate();
            } else if (route == 11) {
                getSharedPreferences("pageforge", MODE_PRIVATE).edit().remove("custom_app_font_path").remove("custom_app_font_name").apply();
                PageForgeStyle.cycleFontFamily(this);
                recreate();
            } else if (route == 12) {
                pickAppFont();
            } else if (route == 13) {
                getSharedPreferences("pageforge", MODE_PRIVATE).edit().putBoolean("dark_mode", false).putFloat("font_scale", 1f)
                        .putString("font_family", "hubhead").remove("custom_app_font_path").remove("custom_app_font_name").apply();
                recreate();
            } else if (route == 14) {
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
            } else if (route == 15) {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/ABHVIKisAFK/PageForge/releases")));
            } else if (route == 16) {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ABHVIKisAFK/PageForge")));
            } else if (route == 17) {
                selected = 1;
                render();
            } else if (route == 18) {
                enableExtractionPill();
            } else if (route == 19) {
                stopAndRemovePill();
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
        t.setTextSize(PageForgeStyle.font(this, size));
        t.setTextColor(color);
        t.setLineSpacing(dp(3), 1f);
        t.setTypeface(PageForgeStyle.typeface(this, bold ? Typeface.BOLD : Typeface.NORMAL));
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
