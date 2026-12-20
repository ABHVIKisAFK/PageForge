package com.pageforge.capture;

import android.app.Activity;
import android.content.ContentValues;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TextPdfReconstructionActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView preview, status;
    private Button exportButton;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        String extracted = getSharedPreferences("pageforge", MODE_PRIVATE)
            .getString("last_ocr_text", "");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(20), dp(18), dp(18));
        root.setBackgroundColor(PageForgeStyle.background(this));

        TextView eyebrow = text("PAGEFORGE  /  PDF RECONSTRUCTION", 11, 0xffe66725, true);
        root.addView(eyebrow);
        TextView title = text("Rebuild a readable PDF.", 26, 0xff30251d, true);
        LinearLayout.LayoutParams tp = wrap(); tp.topMargin = dp(8); root.addView(title, tp);
        TextView intro = text("Creates a new PDF from the OCR text saved in PageForge. Text remains selectable and searchable. This is different from rendering the original PDF into page images.", 13, 0xff7e6c5e, false);
        LinearLayout.LayoutParams ip = wrap(); ip.topMargin = dp(8); ip.bottomMargin = dp(14); root.addView(intro, ip);

        ScrollView scroll = new ScrollView(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(15), dp(15), dp(15));
        card.setBackground(round(PageForgeStyle.surface(this), dp(18)));
        preview = text(extracted.isEmpty() ? "No OCR text is saved yet. Run OCR first, then return here." : extracted, 13, 0xff30251d, false);
        card.addView(preview, wrap());
        scroll.addView(card);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        status = text(extracted.isEmpty() ? "Nothing to reconstruct." : "Ready to create a text-based PDF.", 12, 0xff7e6c5e, false);
        LinearLayout.LayoutParams sp = wrap(); sp.topMargin = dp(12); root.addView(status, sp);
        exportButton = button("Create reconstructed PDF", true);
        exportButton.setEnabled(!extracted.trim().isEmpty());
        LinearLayout.LayoutParams ep = wrap(); ep.topMargin = dp(10); root.addView(exportButton, ep);
        exportButton.setOnClickListener(v -> export(extracted));
        Button renderer = button("Open page-image renderer", false);
        LinearLayout.LayoutParams rp = wrap(); rp.topMargin = dp(8); root.addView(renderer, rp);
        renderer.setOnClickListener(v -> startActivity(new android.content.Intent(this, PdfSnapPageActivity.class)));
        setContentView(root);
    }

    private void export(String source) {
        if (source == null || source.trim().isEmpty()) return;
        exportButton.setEnabled(false);
        status.setText("Reconstructing selectable text pages…");
        worker.execute(() -> {
            String name = "PageForge_Reconstructed_" +
                new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".pdf";
            PdfDocument document = new PdfDocument();
            android.net.Uri uri = null;
            try {
                final int pageWidth = 595, pageHeight = 842;
                final int left = 48, right = 48, top = 54, bottom = 48;
                Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
                paint.setColor(0xff24201d);
                paint.setTextSize(10.5f);
                paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                float lineHeight = 15.5f;
                int pageNumber = 1;
                PdfDocument.Page page = document.startPage(
                    new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create());
                Canvas canvas = page.getCanvas();
                float y = top;
                String[] paragraphs = source.replace("\r", "").split("\n", -1);
                for (String paragraph : paragraphs) {
                    if (paragraph.isEmpty()) {
                        y += lineHeight * 0.65f;
                        if (y > pageHeight - bottom) {
                            document.finishPage(page);
                            pageNumber++;
                            page = document.startPage(new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create());
                            canvas = page.getCanvas(); y = top;
                        }
                        continue;
                    }
                    String remaining = paragraph;
                    while (!remaining.isEmpty()) {
                        int fit = paint.breakText(remaining, true, pageWidth - left - right, null);
                        if (fit <= 0) fit = Math.min(1, remaining.length());
                        int cut = fit;
                        if (fit < remaining.length()) {
                            int space = remaining.lastIndexOf(' ', fit - 1);
                            if (space > Math.max(0, fit / 2)) cut = space;
                        }
                        String line = remaining.substring(0, cut).trim();
                        if (y > pageHeight - bottom) {
                            document.finishPage(page);
                            pageNumber++;
                            page = document.startPage(new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create());
                            canvas = page.getCanvas(); y = top;
                        }
                        canvas.drawText(line, left, y, paint);
                        y += lineHeight;
                        remaining = remaining.substring(cut).trim();
                    }
                }
                document.finishPage(page);
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/PageForge/Reconstructed/");
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                uri = getContentResolver().insert(MediaStore.Files.getContentUri("external"), values);
                if (uri == null) throw new IllegalStateException("Could not create the output PDF.");
                try (OutputStream out = getContentResolver().openOutputStream(uri, "w")) {
                    if (out == null) throw new IllegalStateException("Could not write the output PDF.");
                    document.writeTo(out);
                }
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(uri, ready, null, null);
                final String savedName = name;
                runOnUiThread(() -> {
                    status.setText("Done. Selectable-text PDF saved to Documents/PageForge/Reconstructed/" + savedName);
                    exportButton.setEnabled(true);
                    Toast.makeText(this, "Reconstructed PDF saved.", Toast.LENGTH_LONG).show();
                });
            } catch (Exception error) {
                if (uri != null) try { getContentResolver().delete(uri, null, null); } catch (Exception ignored) {}
                runOnUiThread(() -> {
                    status.setText("PDF reconstruction failed: " + error.getMessage());
                    exportButton.setEnabled(true);
                });
            } finally {
                document.close();
            }
        });
    }

    @Override protected void onDestroy() { super.onDestroy(); worker.shutdown(); }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this); view.setText(value);
        view.setTextSize(PageForgeStyle.font(this, size)); view.setTextColor(color);
        view.setTypeface(PageForgeStyle.typeface(this, bold ? Typeface.BOLD : Typeface.NORMAL));
        view.setLineSpacing(dp(3), 1f); return view;
    }
    private Button button(String value, boolean primary) {
        Button b = new Button(this); b.setText(value); b.setAllCaps(false);
        b.setTextSize(PageForgeStyle.font(this, 14));
        b.setTextColor(primary ? 0xffffffff : 0xffb14d1d);
        b.setBackground(round(primary ? 0xffe65b1f : 0xffffead9, dp(15)));
        return b;
    }
    private android.graphics.drawable.GradientDrawable round(int color, int radius) {\n        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();\n        d.setColor(color); d.setCornerRadius(radius); d.setStroke(dp(1), PageForgeStyle.stroke(this)); return d;\n    }\n    private LinearLayout.LayoutParams wrap() { return new LinearLayout.LayoutParams(-1, -2); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
