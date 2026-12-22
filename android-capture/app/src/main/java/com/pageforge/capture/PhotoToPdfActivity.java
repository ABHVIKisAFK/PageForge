package com.pageforge.capture;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PhotoToPdfActivity extends Activity {
    private static final int PICK_IMAGES = 8104;
    private final List<Uri> selected = new ArrayList<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView selectionSummary;
    private Button convertButton;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(22), dp(22), dp(22));
        root.setBackgroundColor(PageForgeStyle.background(this));

        TextView brand = text("PageForge", 25, true);
        brand.setGravity(Gravity.CENTER);
        root.addView(brand, params(0, 18));
        TextView eyebrow = text("WORKSPACE  /  PHOTO TO PDF", 11, true);
        eyebrow.setTextColor(0xffe66725);
        root.addView(eyebrow, params(0, 8));
        root.addView(text("Turn photos into a PDF.", 28, true), params(0, 8));
        TextView intro = text("Select images from your phone or choose pages captured by PageForge. The selected photos are combined in order into one PDF.", 14, false);
        intro.setTextColor(PageForgeStyle.mutedText(this));
        intro.setLineSpacing(dp(3), 1f);
        root.addView(intro, params(0, 20));

        addAction(root, "Choose photos from device", "Select multiple JPG, PNG or other supported images.", this::pickImages);
        addAction(root, "Choose extracted PageForge photos", "Select captured pages kept privately inside PageForge.", this::chooseCapturedPhotos);

        selectionSummary = text("No photos selected yet.", 14, false);
        selectionSummary.setTextColor(PageForgeStyle.mutedText(this));
        root.addView(selectionSummary, params(0, 14));

        convertButton = actionButton("Create PDF");
        convertButton.setEnabled(false);
        root.addView(convertButton, params(0, 12));
        convertButton.setOnClickListener(v -> convertSelected());

        Button clear = actionButton("Clear selection");
        root.addView(clear, params(0, 12));
        clear.setOnClickListener(v -> { selected.clear(); updateSelection(); });

        TextView note = text("PDFs are saved in Documents/PageForge/Photo PDFs and appear in the PageForge Viewer.", 12, false);
        note.setTextColor(PageForgeStyle.mutedText(this));
        root.addView(note, params(0, 0));

        setContentView(root);
        PageForgeMotion.apply(root);
        if (state != null) {
            ArrayList<String> saved = state.getStringArrayList("selected_uris");
            if (saved != null) for (String value : saved) selected.add(Uri.parse(value));
            updateSelection();
        }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        ArrayList<String> values = new ArrayList<>();
        for (Uri uri : selected) values.add(uri.toString());
        out.putStringArrayList("selected_uris", values);
        super.onSaveInstanceState(out);
    }

    private void pickImages() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_IMAGES);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_IMAGES || resultCode != RESULT_OK || data == null) return;
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) addUnique(data.getClipData().getItemAt(i).getUri());
        } else if (data.getData() != null) addUnique(data.getData());
        updateSelection();
    }

    private void addUnique(Uri uri) {
        if (uri != null && !selected.contains(uri)) selected.add(uri);
    }

    private void chooseCapturedPhotos() {
        List<File> files = new ArrayList<>();
        collectPhotos(new File(getFilesDir(), "captures"), files);
        if (files.isEmpty()) {
            Toast.makeText(this, "No private PageForge photos found.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[files.size()];
        boolean[] checked = new boolean[files.size()];
        for (int i = 0; i < files.size(); i++) names[i] = files.get(i).getName();
        new AlertDialog.Builder(this)
                .setTitle("Choose captured photos")
                .setMultiChoiceItems(names, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Add selected", (dialog, which) -> {
                    for (int i = 0; i < files.size(); i++) {
                        if (checked[i]) { Uri uri = Uri.fromFile(files.get(i)); if (!selected.contains(uri)) selected.add(uri); }
                    }
                    updateSelection();
                }).show();
    }

    private void collectPhotos(File directory, List<File> output) {
        if (directory == null || !directory.exists()) return;
        File[] children = directory.listFiles();
        if (children == null) return;
        for (File file : children) {
            if (file.isDirectory()) collectPhotos(file, output);
            else if (file.isFile()) {
                String name = file.getName().toLowerCase(Locale.ROOT);
                if (name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp")) output.add(file);
            }
        }
    }

    private void updateSelection() {
        if (selectionSummary == null) return;
        selectionSummary.setText(selected.size() + (selected.size() == 1 ? " photo selected." : " photos selected."));
        convertButton.setEnabled(!selected.isEmpty());
        convertButton.setAlpha(selected.isEmpty() ? 0.45f : 1f);
    }

    private void convertSelected() {
        if (selected.isEmpty()) return;
        convertButton.setEnabled(false);
        convertButton.setText("Creating PDF…");
        final ArrayList<Uri> input = new ArrayList<>(selected);
        worker.execute(() -> {
            Uri outputUri = null;
            try {
                PdfDocument pdf = new PdfDocument();
                try {
                    int pageNumber = 1;
                    for (Uri uri : input) {
                        Bitmap bitmap;
                        try (InputStream stream = openInput(uri)) {
                            if (stream == null) throw new IllegalStateException("Could not open " + uri);
                            BitmapFactory.Options options = new BitmapFactory.Options();
                            options.inPreferredConfig = Bitmap.Config.ARGB_8888;
                            options.inScaled = false;
                            bitmap = BitmapFactory.decodeStream(stream, null, options);
                        }
                        if (bitmap == null) throw new IllegalStateException("An image could not be decoded.");
                        try {
                            int maxWidth = 595;
                            int maxHeight = 842;
                            float scale = Math.min(maxWidth / (float) bitmap.getWidth(), maxHeight / (float) bitmap.getHeight());
                            int pageWidth = Math.max(1, Math.round(bitmap.getWidth() * scale));
                            int pageHeight = Math.max(1, Math.round(bitmap.getHeight() * scale));
                            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber++).create();
                            PdfDocument.Page page = pdf.startPage(info);
                            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
                            page.getCanvas().drawBitmap(bitmap, null, new android.graphics.Rect(0, 0, pageWidth, pageHeight), paint);
                            pdf.finishPage(page);
                        } finally {
                            bitmap.recycle();
                        }
                    }
                    String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
                    ContentValues values = new ContentValues();
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, "PageForge_Photos_" + stamp + ".pdf");
                    values.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
                    values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/PageForge/Photo PDFs/");
                    values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    outputUri = getContentResolver().insert(MediaStore.Files.getContentUri("external"), values);
                    if (outputUri == null) throw new IllegalStateException("Could not create the PDF destination.");
                    try (OutputStream output = getContentResolver().openOutputStream(outputUri, "w")) {
                        if (output == null) throw new IllegalStateException("Could not write the PDF.");
                        pdf.writeTo(output);
                        output.flush();
                    }
                } finally {
                    pdf.close();
                }
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(outputUri, ready, null, null);
                Uri done = outputUri;
                runOnUiThread(() -> {
                    convertButton.setText("Create PDF");
                    convertButton.setEnabled(true);
                    Toast.makeText(this, "PDF created and saved to PageForge Viewer.", Toast.LENGTH_LONG).show();
                    selected.clear();
                    updateSelection();
                });
            } catch (Exception error) {
                if (outputUri != null) getContentResolver().delete(outputUri, null, null);
                runOnUiThread(() -> {
                    convertButton.setText("Create PDF");
                    convertButton.setEnabled(true);
                    Toast.makeText(this, "PDF creation failed: " + error.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private InputStream openInput(Uri uri) throws Exception {
        if ("file".equalsIgnoreCase(uri.getScheme())) return new FileInputStream(new File(uri.getPath()));
        return getContentResolver().openInputStream(uri);
    }

    private void addAction(LinearLayout root, String heading, String detail, Runnable action) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(15), dp(16), dp(15));
        card.setBackground(round(PageForgeStyle.surface(this), dp(17)));
        TextView title = text(heading, 15, true);
        card.addView(title, params(0, 5));
        TextView body = text(detail, 12, false);
        body.setTextColor(PageForgeStyle.mutedText(this));
        card.addView(body, params(0, 12));
        Button button = actionButton("Select");
        card.addView(button, new LinearLayout.LayoutParams(-1, dp(46)));
        button.setOnClickListener(v -> action.run());
        root.addView(card, params(0, 12));
    }

    private Button actionButton(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextColor(Color.WHITE);
        button.setTextSize(14);
        button.setBackground(round(0xffe25b1f, dp(13)));
        return button;
    }

    private TextView text(String value, int size, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(PageForgeStyle.font(this, size));
        view.setTextColor(PageForgeStyle.primaryText(this));
        view.setTypeface(PageForgeStyle.typeface(this, bold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL));
        return view;
    }

    private android.graphics.drawable.GradientDrawable round(int color, int radius) {
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radius);
        shape.setStroke(dp(1), PageForgeStyle.stroke(this));
        return shape;
    }

    private LinearLayout.LayoutParams params(int top, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(top);
        p.bottomMargin = dp(bottom);
        return p;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    @Override protected void onDestroy() {
        worker.shutdown();
        super.onDestroy();
    }
}
