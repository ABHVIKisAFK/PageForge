package com.pageforge.capture;

import android.app.Activity;
import android.content.ContentValues;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.content.Intent;
import android.database.Cursor;
import java.io.InputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.text.SpannableStringBuilder;
import android.text.InputType;
import android.widget.EditText;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class TextPdfReconstructionActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView preview, status;
    private Button exportButton, fontButton, customFontButton, txtExportButton;
    private static final int PICK_CUSTOM_FONT = 7401;
    private Typeface customTypeface;
    private EditText removeWordsInput;
    private String extracted = "";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        extracted = getSharedPreferences("pageforge", MODE_PRIVATE).getString("last_ocr_text", "");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(16), dp(18), dp(18));
        root.setBackgroundColor(PageForgeStyle.background(this));

        TextView brand = text("PageForge", 26, PageForgeStyle.primaryText(this), true);
        brand.setGravity(Gravity.CENTER);
        root.addView(brand, withBottom(14));

        TextView eyebrow = text("PDF RECONSTRUCTION", 11, 0xffe66725, true);
        root.addView(eyebrow);
        TextView title = text("Rebuild a readable PDF.", 24, PageForgeStyle.primaryText(this), true);
        LinearLayout.LayoutParams tp = wrap(); tp.topMargin = dp(6); root.addView(title, tp);
        TextView intro = text("Create a clean, searchable PDF from your saved OCR text. Headings, lists and common maths notation are formatted instead of being printed as raw markup.", 13, PageForgeStyle.mutedText(this), false);
        LinearLayout.LayoutParams ip = wrap(); ip.topMargin = dp(7); ip.bottomMargin = dp(12); root.addView(intro, ip);

        LinearLayout fontRow = new LinearLayout(this);
        fontRow.setOrientation(LinearLayout.HORIZONTAL);
        fontButton = button(fontLabel(), false);
        fontRow.addView(fontButton, new LinearLayout.LayoutParams(0, dp(46), 1f));
        fontButton.setOnClickListener(v -> {
            cycleReconstructionFont();
            fontButton.setText(fontLabel());
            updatePreview();
        });
        root.addView(fontRow, withBottom(8));

        customFontButton = button("Import .OTF / .TTF font", false);
        customFontButton.setText(customFontLabel());
        customFontButton.setOnClickListener(v -> pickCustomFont());
        root.addView(customFontButton, withBottom(10));

        // Post-OCR text cleanup only. This never changes the OCR recognition pipeline.
        LinearLayout filterPanel = new LinearLayout(this);
        filterPanel.setOrientation(LinearLayout.VERTICAL);
        filterPanel.setPadding(dp(12), dp(9), dp(12), dp(10));
        filterPanel.setBackground(round(PageForgeStyle.surface(this), dp(14)));
        TextView filterTitle = text("REMOVE WORDS FROM EXTRACTED TEXT", 10, 0xffe66725, true);
        filterPanel.addView(filterTitle, wrap());
        removeWordsInput = new EditText(this);
        removeWordsInput.setSingleLine(true);
        removeWordsInput.setTextSize(PageForgeStyle.font(this, 13));
        removeWordsInput.setTextColor(PageForgeStyle.primaryText(this));
        removeWordsInput.setHintTextColor(PageForgeStyle.mutedText(this));
        removeWordsInput.setHint("Words or phrases, separated by commas");
        removeWordsInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        removeWordsInput.setPadding(dp(10), 0, dp(10), 0);
        removeWordsInput.setBackground(round(PageForgeStyle.background(this), dp(10)));
        LinearLayout.LayoutParams filterInputParams = wrap();
        filterInputParams.topMargin = dp(6);
        filterPanel.addView(removeWordsInput, filterInputParams);
        LinearLayout filterActions = new LinearLayout(this);
        filterActions.setOrientation(LinearLayout.HORIZONTAL);
        Button removeWordsButton = button("Remove words", true);
        Button undoWordsButton = button("Undo", false);
        filterActions.addView(removeWordsButton, new LinearLayout.LayoutParams(0, dp(42), 1f));
        LinearLayout.LayoutParams undoWordsParams = new LinearLayout.LayoutParams(0, dp(42), 1f);
        undoWordsParams.leftMargin = dp(8);
        filterActions.addView(undoWordsButton, undoWordsParams);
        LinearLayout.LayoutParams filterActionsParams = wrap();
        filterActionsParams.topMargin = dp(7);
        filterPanel.addView(filterActions, filterActionsParams);
        root.addView(filterPanel, withBottom(10));
        removeWordsButton.setOnClickListener(v -> removeWords());
        undoWordsButton.setOnClickListener(v -> undoWordRemoval());

        ScrollView scroll = new ScrollView(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(15), dp(15), dp(15), dp(15));
        card.setBackground(round(PageForgeStyle.surface(this), dp(18)));
        preview = text("", 13, PageForgeStyle.primaryText(this), false);
        card.addView(preview, wrap());
        scroll.addView(card);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        updatePreview();

        status = text(extracted.trim().isEmpty() ? "No saved OCR text. Run OCR first." : "Ready to reconstruct your saved text.", 12, PageForgeStyle.mutedText(this), false);
        LinearLayout.LayoutParams sp = wrap(); sp.topMargin = dp(11); root.addView(status, sp);

        exportButton = button("Create reconstructed PDF", true);
        exportButton.setEnabled(!extracted.trim().isEmpty());
        LinearLayout.LayoutParams ep = wrap(); ep.topMargin = dp(9); root.addView(exportButton, ep);
        exportButton.setOnClickListener(v -> export(extracted));

        txtExportButton = button("Export plain TXT", false);
        txtExportButton.setEnabled(!extracted.trim().isEmpty());
        LinearLayout.LayoutParams txp = wrap(); txp.topMargin = dp(7); root.addView(txtExportButton, txp);
        txtExportButton.setOnClickListener(v -> exportTxt(extracted));

        Button renderer = button("Open original page-image renderer", false);
        LinearLayout.LayoutParams rp = wrap(); rp.topMargin = dp(7); root.addView(renderer, rp);
        renderer.setOnClickListener(v -> startActivity(new android.content.Intent(this, PdfSnapPageActivity.class)));
        setContentView(root);
        PageForgeMotion.apply(root);
    }

    private void cycleReconstructionFont() {
        android.content.SharedPreferences prefs=getSharedPreferences("pageforge",MODE_PRIVATE);
        String current=prefs.getString("reconstruction_font_family","hubhead");
        String next="hubhead".equals(current)?"sans-serif":"sans-serif".equals(current)?"serif":"serif".equals(current)?"monospace":"hubhead";
        prefs.edit().putString("reconstruction_font_family",next).remove("reconstruction_custom_font_path").remove("reconstruction_custom_font_name").apply();
        customTypeface=null;
    }

    private String customFontLabel() {
        String name = getSharedPreferences("pageforge", MODE_PRIVATE).getString("reconstruction_custom_font_name", "");
        return name.isEmpty() ? "Import .OTF / .TTF font" : "Custom font: " + name;
    }

    private Typeface selectedTypeface() {
        String path = getSharedPreferences("pageforge", MODE_PRIVATE).getString("reconstruction_custom_font_path", "");
        if (!path.isEmpty()) {
            try {
                File file = new File(path);
                if (file.isFile() && file.length() > 0) {
                    if (customTypeface == null) customTypeface = Typeface.createFromFile(file);
                    return customTypeface;
                }
            } catch (RuntimeException ignored) {}
        }
        String family=getSharedPreferences("pageforge",MODE_PRIVATE).getString("reconstruction_font_family","hubhead");
        if("hubhead".equals(family)) {
            try { return Typeface.createFromAsset(getAssets(),"fonts/hubhead.otf"); }
            catch(RuntimeException ignored) { return Typeface.create("sans-serif",Typeface.NORMAL); }
        }
        return Typeface.create(family,Typeface.NORMAL);
    }

    private void pickCustomFont() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"font/otf", "font/ttf", "application/x-font-otf", "application/x-font-ttf"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_CUSTOM_FONT);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_CUSTOM_FONT || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            String displayName = "custom-font";
            try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (index >= 0) displayName = cursor.getString(index);
                }
            }
            String lower = displayName.toLowerCase(Locale.ROOT);
            if (!lower.endsWith(".otf") && !lower.endsWith(".ttf")) {
                status.setText("Choose an .OTF or .TTF font file.");
                return;
            }
            File destination = new File(getFilesDir(), "pageforge_custom_font" + (lower.endsWith(".otf") ? ".otf" : ".ttf"));
            try (InputStream in = getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(destination)) {
                if (in == null) throw new IOException("Could not read the selected font.");
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            }
            customTypeface = Typeface.createFromFile(destination);
            getSharedPreferences("pageforge", MODE_PRIVATE).edit()
                .putString("reconstruction_custom_font_path", destination.getAbsolutePath())
                .putString("reconstruction_custom_font_name", displayName).apply();
            customFontButton.setText(customFontLabel());
            updatePreview();
            status.setText("Custom font applied to the reconstruction preview and PDF export. OCR text is unchanged.");
        } catch (Exception error) {
            status.setText("Could not load this font: " + error.getMessage());
        }
    }

    private void exportTxt(String source) {
        if (source == null || source.trim().isEmpty()) return;
        txtExportButton.setEnabled(false);
        status.setText("Saving plain text…");
        worker.execute(() -> {
            String name = "PageForge_OCR_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".txt";
            Uri uri = null;
            try {
                ContentValues values = new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/PageForge/Reconstructed/");
                values.put(MediaStore.MediaColumns.IS_PENDING, 1);
                uri = getContentResolver().insert(MediaStore.Files.getContentUri("external"), values);
                if (uri == null) throw new IllegalStateException("Could not create the TXT file.");
                try (OutputStream out = getContentResolver().openOutputStream(uri, "w")) {
                    if (out == null) throw new IllegalStateException("Could not write the TXT file.");
                    out.write(source.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(uri, ready, null, null);
                final String savedName = name;
                runOnUiThread(() -> {
                    status.setText("Saved plain text to Documents/PageForge/Reconstructed/" + savedName);
                    txtExportButton.setEnabled(true);
                    Toast.makeText(this, "TXT file saved.", Toast.LENGTH_LONG).show();
                });
            } catch (Exception error) {
                if (uri != null) try { getContentResolver().delete(uri, null, null); } catch (Exception ignored) {}
                runOnUiThread(() -> {
                    status.setText("TXT export failed: " + error.getMessage());
                    txtExportButton.setEnabled(true);
                });
            }
        });
    }

    private void removeWords() {
        String requested = removeWordsInput.getText().toString().trim();
        if (requested.isEmpty()) {
            Toast.makeText(this, "Enter at least one word to remove.", Toast.LENGTH_SHORT).show();
            return;
        }
        StringBuilder alternatives = new StringBuilder();
        for (String part : requested.split("[,\\n]+")) {
            String term = part.trim();
            if (term.isEmpty()) continue;
            if (alternatives.length() > 0) alternatives.append("|");
            alternatives.append(Pattern.quote(term));
        }
        if (alternatives.length() == 0) return;

        Pattern pattern = Pattern.compile("(?<![\\p{L}\\p{N}_])(?:" + alternatives
            + ")(?![\\p{L}\\p{N}_])", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        Matcher matcher = pattern.matcher(extracted);
        StringBuffer filtered = new StringBuffer();
        int removed = 0;
        while (matcher.find()) {
            removed++;
            matcher.appendReplacement(filtered, "");
        }
        matcher.appendTail(filtered);
        if (removed == 0) {
            Toast.makeText(this, "No matching whole words were found.", Toast.LENGTH_SHORT).show();
            return;
        }

        getSharedPreferences("pageforge", MODE_PRIVATE).edit()
            .putString("last_ocr_text_before_pdf_filter", extracted).apply();
        extracted = filtered.toString()
            .replaceAll("[ \\t]+([,.;:!?])", "$1")
            .replaceAll("[ \\t]{2,}", " ")
            .replaceAll("\\n[ \\t]+", "\n")
            .replaceAll("\\n{3,}", "\n\n").trim();
        getSharedPreferences("pageforge", MODE_PRIVATE).edit()
            .putString("last_ocr_text", extracted).apply();
        updatePreview();
        exportButton.setEnabled(!extracted.trim().isEmpty());
        if (txtExportButton != null) txtExportButton.setEnabled(!extracted.trim().isEmpty());
        status.setText("Removed " + removed + " matching occurrence(s). Changes saved to OCR text.");
        Toast.makeText(this, "Removed " + removed + " occurrence(s).", Toast.LENGTH_SHORT).show();
    }

    private void undoWordRemoval() {
        android.content.SharedPreferences prefs = getSharedPreferences("pageforge", MODE_PRIVATE);
        if (!prefs.contains("last_ocr_text_before_pdf_filter")) {
            Toast.makeText(this, "There is no word removal to undo.", Toast.LENGTH_SHORT).show();
            return;
        }
        extracted = prefs.getString("last_ocr_text_before_pdf_filter", extracted);
        prefs.edit().putString("last_ocr_text", extracted)
            .remove("last_ocr_text_before_pdf_filter").apply();
        updatePreview();
        exportButton.setEnabled(!extracted.trim().isEmpty());
        if (txtExportButton != null) txtExportButton.setEnabled(!extracted.trim().isEmpty());
        status.setText("Original extracted text restored.");
    }

    private void updatePreview() {
        if (preview == null) return;
        preview.setTypeface(selectedTypeface());
        preview.setText(buildPreview(extracted));
    }

    private CharSequence buildPreview(String source) {
        SpannableStringBuilder out = new SpannableStringBuilder();
        for (LayoutBlock block : parseLayoutBlocks(source)) {
            String value = formatMath(block.text);
            int start = out.length();
            if (block.type == BLOCK_HEADING) {
                out.append(value).append("\n");
                out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length() - 1, 0);
                out.setSpan(new ForegroundColorSpan(0xffe66725), start, out.length() - 1, 0);
                out.setSpan(new RelativeSizeSpan(1.18f), start, out.length() - 1, 0);
                out.append("\n");
            } else if (block.type == BLOCK_CALLOUT) {
                out.append(block.title.toUpperCase(Locale.ROOT)).append("\n");
                out.setSpan(new StyleSpan(Typeface.BOLD), start, out.length() - 1, 0);
                out.setSpan(new ForegroundColorSpan(0xffa9471d), start, out.length() - 1, 0);
                out.append(value).append("\n\n");
            } else if (block.type == BLOCK_CAPTION) {
                out.append(value).append("\n");
                out.setSpan(new StyleSpan(Typeface.ITALIC), start, out.length() - 1, 0);
                out.setSpan(new RelativeSizeSpan(0.9f), start, out.length() - 1, 0);
            } else {
                out.append(value).append("\n\n");
            }
        }
        return out;
    }

    private void export(String source) {
        if (source == null || source.trim().isEmpty()) return;
        exportButton.setEnabled(false);
        fontButton.setEnabled(false);
        status.setText("Formatting headings, paragraphs and equations…");
        final Typeface selectedTypeface = selectedTypeface();
        worker.execute(() -> {
            String name = "PageForge_Reconstructed_" +
                new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".pdf";
            PdfDocument document = new PdfDocument();
            Uri uri = null;
            try {
                PdfComposer composer = new PdfComposer(document);
                Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
                body.setColor(0xff292d33);
                body.setTextSize(10.5f);
                body.setTypeface(selectedTypeface);

                Paint heading = new Paint(Paint.ANTI_ALIAS_FLAG);
                heading.setColor(0xffb84f20);
                heading.setTextSize(15f);
                heading.setTypeface(Typeface.create(selectedTypeface, Typeface.BOLD));

                Paint equation = new Paint(Paint.ANTI_ALIAS_FLAG);
                equation.setColor(0xff20242a);
                equation.setTextSize(12f);
                equation.setTypeface(Typeface.create(selectedTypeface, Typeface.BOLD));

                renderStructuredDocument(source, composer, body, heading, equation);
                composer.finish();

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
                    status.setText("Saved to Documents/PageForge/Reconstructed/" + savedName);
                    exportButton.setEnabled(true);
                    fontButton.setEnabled(true);
                    Toast.makeText(this, "Reconstructed PDF saved.", Toast.LENGTH_LONG).show();
                });
            } catch (Exception error) {
                if (uri != null) try { getContentResolver().delete(uri, null, null); } catch (Exception ignored) {}
                runOnUiThread(() -> {
                    status.setText("PDF reconstruction failed: " + error.getMessage());
                    exportButton.setEnabled(true);
                    fontButton.setEnabled(true);
                });
            } finally {
                document.close();
            }
        });
    }


    private static final int BLOCK_PARAGRAPH=0, BLOCK_HEADING=1, BLOCK_CAPTION=2, BLOCK_CALLOUT=3, BLOCK_LIST=4;
    private static final class LayoutBlock {
        int type; String title; String text;
        LayoutBlock(int t,String h,String v){type=t;title=h;text=v;}
    }

    // Shared by the tablet preview and PDF export so both show the same structure.
    private java.util.ArrayList<LayoutBlock> parseLayoutBlocks(String source) {
        java.util.ArrayList<LayoutBlock> blocks = new java.util.ArrayList<>();
        StringBuilder paragraph = new StringBuilder(), callout = new StringBuilder();
        String calloutTitle = null;
        java.util.Set<String> seenBoilerplate = new java.util.HashSet<>();
        for (String raw : normalizeSource(source).split("\n", -1)) {
            String s = raw.replaceAll("\\s+", " ").trim();
            boolean pageMarker = s.matches("(?i)^\\[\\s*page\\s*\\d+\\s*\\]$");
            if (s.isEmpty() || pageMarker) {
                flushParagraph(blocks, paragraph);
                if (pageMarker) {
                    flushCallout(blocks, calloutTitle, callout);
                    calloutTitle = null;
                }
                continue;
            }
            if (isLayoutNoise(s, seenBoilerplate)) continue;
            if (isLayoutCallout(s)) {
                flushParagraph(blocks, paragraph);
                flushCallout(blocks, calloutTitle, callout);
                calloutTitle = s;
                callout.setLength(0);
                continue;
            }
            if (isLayoutCaption(s)) {
                flushParagraph(blocks, paragraph);
                flushCallout(blocks, calloutTitle, callout);
                calloutTitle = null;
                blocks.add(new LayoutBlock(BLOCK_CAPTION, "", s));
                continue;
            }
            if (isListItem(s)) {
                flushParagraph(blocks, paragraph);
                flushCallout(blocks, calloutTitle, callout);
                calloutTitle = null;
                blocks.add(new LayoutBlock(BLOCK_LIST, "", normaliseListMarker(s)));
                continue;
            }
            if (isLayoutHeading(s)) {
                flushParagraph(blocks, paragraph);
                flushCallout(blocks, calloutTitle, callout);
                calloutTitle = null;
                blocks.add(new LayoutBlock(BLOCK_HEADING, "", s));
                continue;
            }
            StringBuilder target = calloutTitle != null ? callout : paragraph;
            // If OCR removed blank lines, split at a clear sentence boundary rather
            // than merging an entire page into one paragraph.
            if (target.length() > 0 && endsSentence(target.toString()) && startsNewSentence(s)) {
                if (calloutTitle != null) flushCallout(blocks, calloutTitle, callout);
                else flushParagraph(blocks, paragraph);
                target = calloutTitle != null ? callout : paragraph;
            }
            if (target.length() > 0) target.append(" ");
            target.append(s);
        }
        flushParagraph(blocks, paragraph);
        flushCallout(blocks, calloutTitle, callout);
        return blocks;
    }

    private void renderStructuredDocument(String source, PdfComposer c, Paint body, Paint heading, Paint equation) {
        Paint caption = new Paint(Paint.ANTI_ALIAS_FLAG);
        caption.setColor(0xff686868); caption.setTextSize(8.8f);
        caption.setTypeface(Typeface.create("serif", Typeface.ITALIC));
        for (LayoutBlock block : parseLayoutBlocks(source)) {
            if (block.type == BLOCK_HEADING) c.drawHeading(formatMath(block.text), heading);
            else if (block.type == BLOCK_CAPTION) c.drawCaption(formatMath(block.text), caption);
            else if (block.type == BLOCK_CALLOUT) c.drawCallout(block.title, formatMath(block.text), body);
            else if (block.type == BLOCK_LIST) c.drawParagraph(formatMath(block.text), body, false);
            else c.drawParagraph(formatMath(block.text), body, isEquation(block.text));
        }
    }

    private static boolean endsSentence(String value) {
        return value.trim().matches("(?s).*[.!?][\\\"'”’)]*$");
    }
    private static boolean startsNewSentence(String value) {
        String s = value.trim();
        return !s.isEmpty() && (Character.isUpperCase(s.charAt(0)) || s.matches("^[“\\\"'‘(].*"));
    }
    private static boolean isListItem(String s) {
        return s.matches("^(?:[•●▪◦‣]|[-*])\\s+.+")
            || s.matches("^\\(?\\d{1,2}[.)]\\s+.+")
            || s.matches("^[a-zA-Z][.)]\\s+.+");
    }
    private static String normaliseListMarker(String s) {
        String value = s.trim();
        if (value.matches("^(?:[-*])\\s+.*")) return "• " + value.substring(2).trim();
        return value;
    }
    private static void flushParagraph(java.util.List<LayoutBlock> out, StringBuilder text) {
        String s = text.toString().trim();
        if (!s.isEmpty()) out.add(new LayoutBlock(BLOCK_PARAGRAPH, "", s));
        text.setLength(0);
    }
    private static void flushCallout(java.util.List<LayoutBlock> out, String title, StringBuilder text) {
        if (title != null) {
            out.add(new LayoutBlock(BLOCK_CALLOUT, title, text.toString().trim()));
            text.setLength(0);
        }
    }
    private static boolean isLayoutCallout(String s) {
        return s.matches("(?i)^(new words|activity|discuss|source(?:\\s+[a-z0-9]+)?|some important dates|did you know)$");
    }
    private static boolean isLayoutCaption(String s) {
        return s.matches("(?i)^(fig(?:ure)?\\.?|map)\\s*\\d+\\s*[-:–].*");
    }
    private static boolean isLayoutHeading(String s) {
        if (s.matches("^#{1,6}\\s+.*") || s.matches("(?i)^chapter\\s+[0-9ivxl]+(?:\\s*[:.-].*|\\s+.*)?$")) return true;
        if (s.matches("^\\d+(?:\\.\\d+){1,3}\\s+.{3,100}$")) return true;
        if (s.length() <= 76 && !s.matches(".*[.!?].*")
            && s.equals(s.toUpperCase(Locale.ROOT)) && s.matches(".*[A-Z].*")
            && s.split("\\s+").length <= 9) return true;
        return s.length() <= 62 && !s.matches(".*[.!?].*")
            && s.split("\\s+").length <= 7
            && s.matches("^[A-Z][a-zA-Z0-9’'&(),:-]*(?:\\s+(?:[A-Z][a-zA-Z0-9’'&(),:-]*|of|the|and|in|on|for|to|a|an|by|with|from|into)){1,6}$");
    }
    private static boolean isLayoutNoise(String s, java.util.Set<String> ignored) {
        String k = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ]", "").replaceAll("\\s+", " ").trim();
        return k.isEmpty() || k.matches("\\d{4,6}ch\\d{2}")
            || k.matches("(?i)^reprint 20\\d{2}[-–]\\d{2}$")
            || k.matches("(?i)^©?\\s*ncert$")
            || k.equals("not to be republished");
    }

    private final class PdfComposer {
        private final PdfDocument document;
        private PdfDocument.Page page;
        private Canvas canvas;
        private int pageNumber = 0;
        private final float pageWidth = 595f, pageHeight = 842f;
        private final float left = 48f, right = 48f, top = 58f, bottom = 48f;
        private final Paint brandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint footerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float y;

        PdfComposer(PdfDocument document) {
            this.document = document;
            brandPaint.setColor(0xffb84f20);
            brandPaint.setTextSize(10f);
            brandPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            footerPaint.setColor(0xff858585);
            footerPaint.setTextSize(8f);
            startPage();
        }

        private void startPage() {
            pageNumber++;
            page = document.startPage(new PdfDocument.PageInfo.Builder((int) pageWidth, (int) pageHeight, pageNumber).create());
            canvas = page.getCanvas();
            canvas.drawColor(0xffffffff);
            canvas.drawText("PageForge", (pageWidth - brandPaint.measureText("PageForge")) / 2f, 30f, brandPaint);
            y = top;
        }

        private void finishPage() {
            canvas.drawText("Reconstructed from saved OCR text", left, pageHeight - 19f, footerPaint);
            String number = String.valueOf(pageNumber);
            canvas.drawText(number, pageWidth - right - footerPaint.measureText(number), pageHeight - 19f, footerPaint);
            document.finishPage(page);
        }

        private void ensureSpace(float height) {
            if (y + height > pageHeight - bottom) {
                finishPage();
                startPage();
            }
        }

        void addGap(float amount) {
            y += amount;
            ensureSpace(1f);
        }


        void drawHeading(String value,Paint paint) {
            ensureSpace(34f); y+=7f;
            Paint accent=new Paint(Paint.ANTI_ALIAS_FLAG); accent.setColor(0xffe66725);
            canvas.drawRect(left,y-14f,left+3f,y+5f,accent);
            drawWrapped(value,paint,false,paint.getTextSize()+5f,10f);
        }
        void drawCaption(String value,Paint paint) { ensureSpace(24f); drawWrapped(value,paint,false,12f,10f); }
        void drawParagraph(String value,Paint paint,boolean centered) {
            if(value==null||value.trim().isEmpty())return;
            drawWrapped(value,paint,centered,15.2f,10f);
        }
        void drawCallout(String title,String value,Paint body) {
            Paint label=new Paint(Paint.ANTI_ALIAS_FLAG); label.setColor(0xffa9471d); label.setTextSize(9f);
            label.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
            Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG); fill.setColor(0xfffff6ef);
            Paint border=new Paint(Paint.ANTI_ALIAS_FLAG); border.setColor(0xffedc7ad); border.setStyle(Paint.Style.STROKE); border.setStrokeWidth(0.8f);
            float lines=1f;
            String rem=value==null?"":value;
            while(!rem.isEmpty()){int n=body.breakText(rem,true,pageWidth-left-right-24f,null);if(n<=0)n=1;
                if(n<rem.length()){int sp=rem.lastIndexOf(' ',n-1);if(sp>n/2)n=sp;}
                rem=rem.substring(Math.min(n,rem.length())).trim();lines++;}
            float h=27f+lines*14f+12f;
            if(h>pageHeight-top-bottom){drawHeading(title,label);drawParagraph(value,body,false);return;}
            if(y+h>pageHeight-bottom){finishPage();startPage();}
            float topY=y-5f,bottomY=y+h-5f;
            canvas.drawRoundRect(left,topY,pageWidth-right,bottomY,8f,8f,fill);
            canvas.drawRoundRect(left,topY,pageWidth-right,bottomY,8f,8f,border);
            canvas.drawText(title.toUpperCase(Locale.ROOT),left+12f,y+13f,label);
            y+=34f; drawWrapped(value,body,false,14f,0f); y=Math.max(y,bottomY+13f);
        }

        void drawWrapped(String value, Paint paint, boolean centered, float lineHeight, float after) {
            String remaining = value;
            while (!remaining.isEmpty()) {
                float available = pageWidth - left - right;
                int fit = paint.breakText(remaining, true, available, null);
                if (fit <= 0) fit = Math.min(1, remaining.length());
                int cut = fit;
                if (fit < remaining.length()) {
                    int space = remaining.lastIndexOf(' ', fit - 1);
                    if (space > Math.max(0, fit / 2)) cut = space;
                }
                String line = remaining.substring(0, cut).trim();
                if (line.isEmpty()) {
                    remaining = remaining.substring(Math.min(cut + 1, remaining.length())).trim();
                    continue;
                }
                ensureSpace(lineHeight);
                float x = centered ? (pageWidth - paint.measureText(line)) / 2f : left;
                canvas.drawText(line, x, y, paint);
                y += lineHeight;
                remaining = remaining.substring(cut).trim();
            }
            y += after;
        }

        void finish() {
            if (page != null) finishPage();
        }
    }

    private static boolean isHeading(String value) {
        String line = value.trim();
        if (line.matches("^#{1,6}\\s+.*")) return true;
        if (line.matches("\\[Page \\d+(?:\\s*[-:].*)?\\]")) return true;
        if (line.matches("(?i)^chapter\\s+\\d+.*")) return true;
        if (line.matches("^\\d+(?:\\.\\d+)*[.)]?\\s+.{2,80}$")) return true;
        return line.length() <= 58 && line.equals(line.toUpperCase(Locale.ROOT))
            && line.matches(".*[A-Z].*") && line.split("\\s+").length <= 8;
    }

    private static boolean isEquation(String value) {
        String line = value.trim();
        return line.length() <= 180 && (
            line.contains("$") || line.contains("\\(") || line.contains("\\[")
            || line.contains("\\frac") || line.contains("\\sqrt")
            || (line.matches(".*(?:=|≤|≥|≠|→|↔|\\\\times|\\\\cdot).*")
                && line.matches(".*[0-9A-Za-z].*"))
        );
    }

    private static String formatMath(String input) {
        String value = input == null ? "" : input.trim();
        value = value.replaceFirst("^#{1,6}\\s+", "");
        value = value.replace("**", "").replace("__", "").replace("\\$", "$");
        value = replaceHtmlScript(value, "sub", false);
        value = replaceHtmlScript(value, "sup", true);
        value = value.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("&deg;", "°");
        value = value.replace("$", "").replace("\\(", "").replace("\\)", "")
            .replace("\\[", "").replace("\\]", "");
        value = value.replace("\\left", "").replace("\\right", "");
        value = value.replace("\\times", "×").replace("\\cdot", "·")
            .replace("\\div", "÷").replace("\\pm", "±")
            .replace("\\leq", "≤").replace("\\geq", "≥")
            .replace("\\neq", "≠").replace("\\approx", "≈")
            .replace("\\rightarrow", "→").replace("\\to", "→")
            .replace("\\leftrightarrow", "↔").replace("\\Rightarrow", "⇒")
            .replace("\\infty", "∞").replace("\\pi", "π")
            .replace("\\theta", "θ").replace("\\alpha", "α")
            .replace("\\beta", "β").replace("\\Delta", "Δ")
            .replace("\\sum", "∑").replace("\\int", "∫")
            .replace("\\angle", "∠").replace("\\degree", "°").replace("\\circ", "°")
            .replace("^\\circ", "°").replace("\\%", "%");
        value = unwrapLatex(value, "text");
        value = unwrapLatex(value, "mathrm");
        value = replacePattern(value, Pattern.compile("\\\\frac\\{([^{}]+)\\}\\{([^{}]+)\\}"), "$1⁄$2");
        value = replacePattern(value, Pattern.compile("\\\\sqrt\\{([^{}]+)\\}"), "√($1)");
        value = replaceScript(value, Pattern.compile("\\^\\{([^{}]+)\\}"), true);
        value = replaceScript(value, Pattern.compile("\\^([0-9+\\-=()]+)"), true);
        value = replaceScript(value, Pattern.compile("_\\{([^{}]+)\\}"), false);
        value = replaceScript(value, Pattern.compile("_([0-9+\\-=()]+)"), false);
        value = value.replaceAll("(?i)</?(?:b|strong|i|em|u|span|math|mrow|mi|mn|mo|msup|msub)(?:\\s+[^>]*)?>", "");
        value = value.replace("{", "").replace("}", "");
        value = value.replaceAll("\\s+", " ").trim();
        return value;
    }

    private static String normalizeSource(String source) {
        if (source == null) return "";
        return source.replace("\r", "")
            .replaceAll("(?i)<br\\s*/?>", "\n")
            .replaceAll("(?i)</(?:p|div|li|tr|h[1-6])\\s*>", "\n")
            .replaceAll("(?i)<(?:p|div|li|tr|h[1-6])(?:\\s+[^>]*)?>", "")
            .replaceAll("(?i)</?(?:ul|ol|table|tbody|thead|html|body)(?:\\s+[^>]*)?>", "");
    }

    private static String replaceHtmlScript(String value, String tag, boolean superscript) {
        Pattern pattern = Pattern.compile("(?i)<" + tag + ">([^<]+)</" + tag + ">");
        Matcher matcher = pattern.matcher(value);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) matcher.appendReplacement(out, Matcher.quoteReplacement(toScript(matcher.group(1), superscript)));
        matcher.appendTail(out);
        return out.toString();
    }

    private static String unwrapLatex(String value, String command) {
        Pattern pattern = Pattern.compile("\\\\" + command + "\\{([^{}]*)\\}");
        Matcher matcher = pattern.matcher(value);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) matcher.appendReplacement(out, Matcher.quoteReplacement(matcher.group(1)));
        matcher.appendTail(out);
        return out.toString();
    }

    private static String replacePattern(String value, Pattern pattern, String replacement) {
        Matcher matcher = pattern.matcher(value);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) matcher.appendReplacement(out, Matcher.quoteReplacement(
            replacement.replace("$1", matcher.group(1)).replace("$2", matcher.groupCount() > 1 ? matcher.group(2) : "")));
        matcher.appendTail(out);
        return out.toString();
    }

    private static String replaceScript(String value, Pattern pattern, boolean superscript) {
        Matcher matcher = pattern.matcher(value);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) matcher.appendReplacement(out, Matcher.quoteReplacement(toScript(matcher.group(1), superscript)));
        matcher.appendTail(out);
        return out.toString();
    }

    private static String toScript(String value, boolean superscript) {
        String normal = "0123456789+-=()";
        String mapped = superscript ? "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾" : "₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            int index = normal.indexOf(c);
            out.append(index >= 0 ? mapped.charAt(index) : c);
        }
        return out.toString();
    }

    private String fontLabel() {
        android.content.SharedPreferences prefs=getSharedPreferences("pageforge",MODE_PRIVATE);
        String custom=prefs.getString("reconstruction_custom_font_name","");
        if(!custom.isEmpty())return "PDF font: "+custom;
        String family=prefs.getString("reconstruction_font_family","hubhead");
        String label="hubhead".equals(family)?"Hubhead":"serif".equals(family)?"Serif":"monospace".equals(family)?"Monospace":"Sans";
        return "PDF font: "+label;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(PageForgeStyle.font(this, size));
        int resolved = color == 0xff30251d ? PageForgeStyle.primaryText(this)
            : color == 0xff7e6c5e ? PageForgeStyle.mutedText(this) : color;
        view.setTextColor(resolved);
        view.setTypeface(PageForgeStyle.typeface(this, bold ? Typeface.BOLD : Typeface.NORMAL));
        view.setLineSpacing(dp(3), 1f);
        return view;
    }

    private Button button(String value, boolean primary) {
        Button b = new Button(this);
        b.setText(value);
        b.setAllCaps(false);
        b.setTextSize(PageForgeStyle.font(this, 14));
        b.setTypeface(PageForgeStyle.typeface(this, Typeface.BOLD));
        if (primary) {
            b.setTextColor(0xffffffff);
            b.setBackground(round(0xffe65b1f, dp(15)));
        } else {
            b.setTextColor(PageForgeStyle.dark(this) ? 0xffffc49c : 0xffb14d1d);
            b.setBackground(round(PageForgeStyle.dark(this) ? 0xff302b29 : 0xffffead9, dp(15)));
        }
        return b;
    }

    private android.graphics.drawable.GradientDrawable round(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        d.setStroke(dp(1), PageForgeStyle.stroke(this));
        return d;
    }

    private LinearLayout.LayoutParams wrap() { return new LinearLayout.LayoutParams(-1, -2); }
    private LinearLayout.LayoutParams withBottom(int value) {
        LinearLayout.LayoutParams p = wrap();
        p.bottomMargin = dp(value);
        return p;
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    @Override protected void onDestroy() {
        super.onDestroy();
        worker.shutdown();
    }
}
