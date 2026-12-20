package com.pageforge.capture;

import android.app.Activity;
import android.content.ContentValues;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;\nimport android.text.Html;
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

    private static final int PDF_WIDTH = 595;
    private static final int PDF_HEIGHT = 842;
    private static final int PDF_LEFT = 48;
    private static final int PDF_RIGHT = 48;
    private static final int PDF_BOTTOM = 58;

    private static final class Block {
        static final int PARAGRAPH = 0, HEADING = 1, BULLET = 2, NUMBERED = 3, TABLE = 4, RULE = 5, EQUATION = 6;
        final int type;
        final String text;
        final java.util.List<String[]> rows;
        Block(int type, String text) { this.type = type; this.text = text; this.rows = null; }
        Block(java.util.List<String[]> rows) { this.type = TABLE; this.text = ""; this.rows = rows; }
    }

    private static final class PdfPageState {
        PdfDocument.Page page;
        Canvas canvas;
        float y;
        int number;
    }

    private void export(String source) {
        if (source == null || source.trim().isEmpty()) return;
        exportButton.setEnabled(false);
        status.setText("Reconstructing clean pages, tables and mathematical notation…");
        worker.execute(() -> {
            String name = "PageForge_Reconstructed_" +
                new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".pdf";
            PdfDocument document = new PdfDocument();
            android.net.Uri uri = null;
            try {
                Paint body = new Paint(Paint.ANTI_ALIAS_FLAG);
                body.setColor(0xff292722);
                body.setTextSize(10.2f);
                body.setTypeface(Typeface.create("serif", Typeface.NORMAL));

                Paint heading = new Paint(Paint.ANTI_ALIAS_FLAG);
                heading.setColor(0xff253858);
                heading.setTextSize(14f);
                heading.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));

                Paint tableText = new Paint(Paint.ANTI_ALIAS_FLAG);
                tableText.setColor(0xff292722);
                tableText.setTextSize(8.5f);
                tableText.setTypeface(Typeface.create("serif", Typeface.NORMAL));

                Paint equation = new Paint(Paint.ANTI_ALIAS_FLAG);
                equation.setColor(0xff202b43);
                equation.setTextSize(11f);
                equation.setTypeface(Typeface.create("serif", Typeface.ITALIC));

                PdfPageState state = startPage(document, 1);
                state.canvas.drawText("RECONSTRUCTED DOCUMENT", PDF_LEFT, 48, heading);
                Paint subtitle = new Paint(Paint.ANTI_ALIAS_FLAG);
                subtitle.setColor(0xff8a7768);
                subtitle.setTextSize(8.5f);
                subtitle.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                state.canvas.drawText("Selectable text  •  Structured tables  •  Preserved equations", PDF_LEFT, 63, subtitle);
                state.y = 88;

                for (Block block : parseBlocks(source)) {
                    if (block.type == Block.TABLE) {
                        state = drawTable(document, state, block.rows, tableText);
                    } else if (block.type == Block.RULE) {
                        state = ensureSpace(document, state, 14);
                        Paint rule = new Paint(Paint.ANTI_ALIAS_FLAG);
                        rule.setColor(0xffd8dee8);
                        rule.setStrokeWidth(0.8f);
                        state.canvas.drawLine(PDF_LEFT, state.y, PDF_WIDTH - PDF_RIGHT, state.y, rule);
                        state.y += 12;
                    } else if (block.type == Block.HEADING) {
                        state = ensureSpace(document, state, 28);
                        state.y += 5;
                        state.canvas.drawText(block.text, PDF_LEFT, state.y, heading);
                        state.y += 19;
                    } else {
                        Paint selected = block.type == Block.EQUATION ? equation : body;
                        String formatted = formatInline(block.text);
                        java.util.List<String> lines = wrapText(formatted, selected, PDF_WIDTH - PDF_LEFT - PDF_RIGHT);
                        float lineHeight = block.type == Block.EQUATION ? 17f : 14.5f;
                        if (block.type == Block.BULLET) formatted = "•  " + formatted;
                        if (block.type == Block.NUMBERED) formatted = formatInline(block.text);
                        lines = wrapText(formatted, selected, PDF_WIDTH - PDF_LEFT - PDF_RIGHT - (block.type == Block.BULLET ? 10 : 0));
                        for (String line : lines) {
                            state = ensureSpace(document, state, lineHeight);
                            float x = PDF_LEFT;
                            if (block.type == Block.EQUATION) {
                                float width = selected.measureText(line);
                                x = Math.max(PDF_LEFT, (PDF_WIDTH - width) / 2f);
                            }
                            state.canvas.drawText(line, x, state.y, selected);
                            state.y += lineHeight;
                        }
                        state.y += block.type == Block.EQUATION ? 5 : 3;
                    }
                }

                finishPage(document, state);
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
                    status.setText("Done. Searchable, selectable PDF saved to Documents/PageForge/Reconstructed/" + savedName);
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

    private PdfPageState startPage(PdfDocument document, int number) {
        PdfPageState state = new PdfPageState();
        state.number = number;
        state.page = document.startPage(new PdfDocument.PageInfo.Builder(PDF_WIDTH, PDF_HEIGHT, number).create());
        state.canvas = state.page.getCanvas();
        state.y = 54;
        Paint top = new Paint(Paint.ANTI_ALIAS_FLAG);
        top.setColor(0xffe7ebf2);
        top.setStrokeWidth(0.8f);
        state.canvas.drawLine(PDF_LEFT, 32, PDF_WIDTH - PDF_RIGHT, 32, top);
        Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
        label.setColor(0xff9a6a4d);
        label.setTextSize(7.5f);
        label.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        state.canvas.drawText("PAGEFORGE  /  RECONSTRUCTED", PDF_LEFT, 24, label);
        return state;
    }

    private void finishPage(PdfDocument document, PdfPageState state) {
        Paint footer = new Paint(Paint.ANTI_ALIAS_FLAG);
        footer.setColor(0xff9a9a9a);
        footer.setTextSize(8f);
        footer.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        state.canvas.drawLine(PDF_LEFT, PDF_HEIGHT - 39, PDF_WIDTH - PDF_RIGHT, PDF_HEIGHT - 39, footer);
        state.canvas.drawText("Reconstructed from extracted text", PDF_LEFT, PDF_HEIGHT - 24, footer);
        String pageLabel = String.valueOf(state.number);
        state.canvas.drawText(pageLabel, PDF_WIDTH - PDF_RIGHT - footer.measureText(pageLabel), PDF_HEIGHT - 24, footer);
        document.finishPage(state.page);
    }

    private PdfPageState ensureSpace(PdfDocument document, PdfPageState state, float needed) {
        if (state.y + needed <= PDF_HEIGHT - PDF_BOTTOM) return state;
        finishPage(document, state);
        return startPage(document, state.number + 1);
    }

    private java.util.List<String> wrapText(String text, Paint paint, float width) {
        java.util.List<String> result = new java.util.ArrayList<>();
        String[] paragraphs = text.split("\\n", -1);
        for (String paragraph : paragraphs) {
            String remaining = paragraph.trim();
            if (remaining.isEmpty()) {
                result.add("");
                continue;
            }
            while (!remaining.isEmpty()) {
                int fit = paint.breakText(remaining, true, width, null);
                if (fit <= 0) fit = 1;
                int cut = fit;
                if (fit < remaining.length()) {
                    int space = remaining.lastIndexOf(' ', fit - 1);
                    if (space > Math.max(0, fit / 2)) cut = space;
                }
                result.add(remaining.substring(0, cut).trim());
                remaining = remaining.substring(cut).trim();
            }
        }
        return result;
    }

    private PdfPageState drawTable(PdfDocument document, PdfPageState state,
            java.util.List<String[]> rows, Paint basePaint) {
        if (rows == null || rows.isEmpty()) return state;
        float available = PDF_WIDTH - PDF_LEFT - PDF_RIGHT;
        int columns = rows.get(0).length;
        float[] widths = columns == 3
            ? new float[]{available * 0.22f, available * 0.64f, available * 0.14f}
            : new float[]{available / Math.max(1, columns), available / Math.max(1, columns), available / Math.max(1, columns)};
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        grid.setColor(0xffcbd3df);
        grid.setStrokeWidth(0.65f);
        Paint headerPaint = new Paint(basePaint);
        headerPaint.setColor(0xff203454);
        headerPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        float rowTop = 0;

        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            String[] cells = rows.get(rowIndex);
            java.util.List<java.util.List<String>> wrapped = new java.util.ArrayList<>();
            int maxLines = 1;
            for (int column = 0; column < columns; column++) {
                String cell = column < cells.length ? cells[column] : "";
                Paint p = rowIndex == 0 ? headerPaint : basePaint;
                java.util.List<String> lines = wrapText(formatInline(cell), p, widths[column] - 12);
                wrapped.add(lines);
                maxLines = Math.max(maxLines, lines.size());
            }
            float rowHeight = Math.max(22f, maxLines * 11.5f + 10f);
            if (state.y + rowHeight > PDF_HEIGHT - PDF_BOTTOM) {
                finishPage(document, state);
                state = startPage(document, state.number + 1);
                if (rowIndex > 0) {
                    state = drawTable(document, state,
                        new java.util.ArrayList<>(rows.subList(0, 1)), basePaint);
                }
            }
            rowTop = state.y - 12;
            fill.setColor(rowIndex == 0 ? 0xffe8eef7 : (rowIndex % 2 == 0 ? 0xfff8fafc : 0xffffffff));
            state.canvas.drawRect(PDF_LEFT, rowTop, PDF_WIDTH - PDF_RIGHT, rowTop + rowHeight, fill);
            float x = PDF_LEFT;
            for (int column = 0; column < columns; column++) {
                Paint p = rowIndex == 0 ? headerPaint : basePaint;
                float baseline = rowTop + 14;
                for (String line : wrapped.get(column)) {
                    if (!line.isEmpty()) state.canvas.drawText(line, x + 6, baseline, p);
                    baseline += 11.5f;
                }
                x += widths[column];
                state.canvas.drawLine(x, rowTop, x, rowTop + rowHeight, grid);
            }
            state.canvas.drawLine(PDF_LEFT, rowTop, PDF_WIDTH - PDF_RIGHT, rowTop, grid);
            state.canvas.drawLine(PDF_LEFT, rowTop + rowHeight, PDF_WIDTH - PDF_RIGHT, rowTop + rowHeight, grid);
            state.y = rowTop + rowHeight + 7;
        }
        return state;
    }

    private java.util.List<Block> parseBlocks(String source) {
        String htmlText = source == null ? "" : source.replaceAll("(?i)<br\\s*/?>", "\n");
        String normalized = android.text.Html.fromHtml(htmlText, android.text.Html.FROM_HTML_MODE_LEGACY).toString();
        normalized = normalized.replace("\r", "");
        normalized = normalized.replaceAll("(?i)\\[\\s*page\\s+\\d+\\s*\\]", "");
        normalized = normalized.replaceAll("(?i)@ogspectrum[a-z]*", "");
        String[] lines = normalized.split("\\n", -1);
        java.util.List<Block> blocks = new java.util.ArrayList<>();
        StringBuilder paragraph = new StringBuilder();

        for (int i = 0; i < lines.length;) {
            String line = lines[i].trim();
            if (line.isEmpty()) {
                flushParagraph(blocks, paragraph);
                i++;
                continue;
            }
            String[] cells = splitTableRow(line);
            if (cells != null && cells.length >= 3) {
                flushParagraph(blocks, paragraph);
                java.util.List<String[]> rows = new java.util.ArrayList<>();
                while (i < lines.length) {
                    String candidateLine = lines[i].trim();
                    String[] candidate = splitTableRow(candidateLine);
                    if (candidate == null) {
                        if (candidateLine.matches("^\\d+[.)]\\s+.+") && !rows.isEmpty()) {
                            rows.get(rows.size() - 1)[1] += "\n" + candidateLine;
                            i++;
                            continue;
                        }
                        break;
                    }
                    if (candidate != null && candidate.length == 2 && !rows.isEmpty()) {
                        String[] previous = rows.get(rows.size() - 1);
                        if (candidate[0].matches("^\\d+[.)]\\s+.+")) {
                            previous[1] += "\\n" + candidate[0];
                            previous[previous.length - 1] = (previous[previous.length - 1] + " " + candidate[1]).trim();
                            i++;
                            continue;
                        }
                        if (candidate[1].matches("^\\d+[.)]\\s+.+")) {
                            rows.add(new String[]{candidate[0], candidate[1], ""});
                            i++;
                            continue;
                        }
                        break;
                    }
                    boolean separator = true;
                    for (String cell : candidate) if (!cell.matches(":?-{3,}:?")) separator = false;
                    if (!separator) rows.add(candidate);
                    i++;
                }
                repairUnitLabels(rows);
                if (!rows.isEmpty()) {
                    int count = 0;
                    for (String[] row : rows) count = Math.max(count, row.length);
                    java.util.List<String[]> padded = new java.util.ArrayList<>();
                    for (String[] row : rows) {
                        String[] fixed = new String[count];
                        java.util.Arrays.fill(fixed, "");
                        System.arraycopy(row, 0, fixed, 0, Math.min(row.length, count));
                        padded.add(fixed);
                    }
                    blocks.add(new Block(padded));
                }
                continue;
            }

            if (line.matches("^[-_=*]{3,}$")) {
                flushParagraph(blocks, paragraph);
                blocks.add(new Block(Block.RULE, ""));
                i++;
                continue;
            }
            if (line.startsWith("#") || (line.equals(line.toUpperCase(Locale.ROOT))
                    && line.matches(".*[A-Z].*") && line.length() <= 90)) {
                flushParagraph(blocks, paragraph);
                blocks.add(new Block(Block.HEADING, line.replaceFirst("^#{1,6}\\s*", "")));
                i++;
                continue;
            }
            if (line.startsWith("- ") || line.startsWith("• ") || line.startsWith("* ")) {
                flushParagraph(blocks, paragraph);
                blocks.add(new Block(Block.BULLET, line.substring(2).trim()));
                i++;
                continue;
            }
            if (line.matches("^\\d+[.)]\\s+.+")) {
                flushParagraph(blocks, paragraph);
                blocks.add(new Block(Block.NUMBERED, line));
                i++;
                continue;
            }
            if (line.startsWith("$$") || line.startsWith("\\[")) {
                flushParagraph(blocks, paragraph);
                StringBuilder equationText = new StringBuilder(line);
                while (!equationText.toString().endsWith("$$") && !equationText.toString().endsWith("\\]") && i + 1 < lines.length) {
                    i++;
                    equationText.append(" ").append(lines[i].trim());
                }
                blocks.add(new Block(Block.EQUATION, equationText.toString()));
                i++;
                continue;
            }
            if (paragraph.length() > 0) paragraph.append(' ');
            paragraph.append(line);
            i++;
        }
        flushParagraph(blocks, paragraph);
        return blocks;
    }

    private String[] splitTableRow(String line) {
        if (!(line.contains("│") || (line.startsWith("|") && line.contains("|")))) return null;
        String[] cells = line.split("[│|]", -1);
        if (cells.length < 2) return null;
        for (int i = 0; i < cells.length; i++) cells[i] = cells[i].trim();
        return cells;
    }

    private void repairUnitLabels(java.util.List<String[]> rows) {
        if (rows.isEmpty()) return;
        String pending = "";
        String[] header = rows.get(0);
        if (header.length > 0) {
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(?i)\\b(UNIT\\s*[-–—]?\\s*[IVXLC]+)\\b").matcher(header[header.length - 1]);
            if (matcher.find()) {
                pending = matcher.group(1).toUpperCase(Locale.ROOT);
                header[header.length - 1] = header[header.length - 1].replace(matcher.group(), "").trim();
            }
        }
        java.util.regex.Pattern unit = java.util.regex.Pattern.compile("(?i)\\b(UNIT\\s*[-–—]?\\s*[IVXLC]+)\\b");
        for (int i = 1; i < rows.size(); i++) {
            String[] row = rows.get(i);
            if (row.length == 0) continue;
            if (!pending.isEmpty()) {
                row[0] = pending + " " + row[0];
                pending = "";
            }
            int last = row.length - 1;
            java.util.regex.Matcher matcher = unit.matcher(row[last]);
            if (matcher.find()) {
                pending = matcher.group(1).toUpperCase(Locale.ROOT);
                row[last] = matcher.replaceFirst("").trim();
            }
        }
    }

    private void flushParagraph(java.util.List<Block> blocks, StringBuilder paragraph) {
        if (paragraph.length() == 0) return;
        String text = paragraph.toString().trim();
        boolean math = text.contains("\\") || text.contains("$") || text.contains("=")
            || text.contains("√") || text.contains("∫") || text.contains("∑");
        blocks.add(new Block(math ? Block.EQUATION : Block.PARAGRAPH, text));
        paragraph.setLength(0);
    }

    private String formatInline(String input) {
        String value = input.replaceAll("^#{1,6}\\s*", "")
            .replace("**", "").replace("__", "").replace("~~", "")
            .replaceAll("(?<!\\*)\\*(?!\\*)", "");
        value = value.replaceAll("\\$\\$", "").replace("$", "");
        value = value.replaceAll("\\\\text\\s*\\{([^{}]*)\\}", "$1");
        value = value.replaceAll("\\\\mathrm\\s*\\{([^{}]*)\\}", "$1");
        value = value.replaceAll("\\\\mathbf\\s*\\{([^{}]*)\\}", "$1");
        value = value.replaceAll("\\\\boxed\\s*\\{([^{}]*)\\}", "[$1]");
        value = value.replaceAll("\\\\left\\s*", "").replaceAll("\\\\right\\s*", "");
        value = value.replace("\\,", " ").replace("\\;", " ").replace("\\!", "");
        value = value.replace("\\quad", "    ").replace("\\qquad", "        ");
        value = value.replace("\\cdot", " · ").replace("\\times", " × ")
            .replace("\\div", " ÷ ").replace("\\pm", " ± ")
            .replace("\\leq", " ≤ ").replace("\\le", " ≤ ")
            .replace("\\geq", " ≥ ").replace("\\ge", " ≥ ")
            .replace("\\neq", " ≠ ").replace("\\approx", " ≈ ")
            .replace("\\infty", "∞").replace("\\therefore", "∴")
            .replace("\\angle", "∠").replace("\\circ", "°")
            .replace("\\pi", "π").replace("\\theta", "θ")
            .replace("\\alpha", "α").replace("\\beta", "β")
            .replace("\\gamma", "γ").replace("\\delta", "δ")
            .replace("\\lambda", "λ").replace("\\mu", "μ")
            .replace("\\sigma", "σ").replace("\\phi", "φ")
            .replace("\\omega", "ω").replace("\\Delta", "Δ")
            .replace("\\sqrt", "√");
        value = value.replace("\\sin", "sin").replace("\\cos", "cos")
            .replace("\\tan", "tan").replace("\\csc", "cosec")
            .replace("\\sec", "sec").replace("\\cot", "cot")
            .replace("\\log", "log").replace("\\ln", "ln");
        value = replaceFractions(value);
        value = value.replaceAll("√\\{([^{}]*)\\}", "√($1)");
        value = replaceScriptGroups(value, true);
        value = replaceScriptGroups(value, false);
        value = value.replace("\\%", "%").replace("\\_", "_")
            .replace("\\{", "{").replace("\\}", "}");
        return value.replaceAll("\\s{2,}", " ").trim();
    }

    private String replaceFractions(String text) {
        String value = text;
        for (int pass = 0; pass < 8; pass++) {
            int start = value.indexOf("\\frac{");
            if (start < 0) break;
            int numeratorStart = start + 5;
            int numeratorEnd = matchingBrace(value, numeratorStart);
            if (numeratorEnd < 0 || numeratorEnd + 1 >= value.length() || value.charAt(numeratorEnd + 1) != '{') break;
            int denominatorEnd = matchingBrace(value, numeratorEnd + 1);
            if (denominatorEnd < 0) break;
            String numerator = value.substring(numeratorStart + 1, numeratorEnd);
            String denominator = value.substring(numeratorEnd + 2, denominatorEnd);
            String glyph = fractionGlyph(numerator, denominator);
            value = value.substring(0, start) + (glyph == null ? numerator + "⁄" + denominator : glyph) + value.substring(denominatorEnd + 1);
        }
        return value;
    }

    private String fractionGlyph(String numerator, String denominator) {
        String key = numerator.trim() + "/" + denominator.trim();
        switch (key) {
            case "1/2": return "½";
            case "1/3": return "⅓";
            case "2/3": return "⅔";
            case "1/4": return "¼";
            case "3/4": return "¾";
            case "1/5": return "⅕";
            case "2/5": return "⅖";
            case "3/5": return "⅗";
            case "4/5": return "⅘";
            case "1/6": return "⅙";
            case "5/6": return "⅚";
            case "1/8": return "⅛";
            case "3/8": return "⅜";
            case "5/8": return "⅝";
            case "7/8": return "⅞";
            default: return null;
        }
    }

    private int matchingBrace(String text, int open) {
        if (open >= text.length() || text.charAt(open) != '{') return -1;
        int depth = 0;
        for (int i = open; i < text.length(); i++) {
            if (text.charAt(i) == '{') depth++;
            else if (text.charAt(i) == '}' && --depth == 0) return i;
        }
        return -1;
    }

    private String replaceScriptGroups(String text, boolean superscript) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char marker = text.charAt(i);
            if ((superscript && marker == '^') || (!superscript && marker == '_')) {
                int next = i + 1;
                if (next >= text.length()) { out.append(marker); continue; }
                int start = next, end;
                if (text.charAt(next) == '{') {
                    int close = matchingBrace(text, next);
                    if (close < 0) { out.append(marker); continue; }
                    start = next + 1;
                    end = close;
                    i = close;
                } else {
                    end = next + 1;
                    i = next;
                }
                out.append(toScript(text.substring(start, end), superscript));
            } else out.append(marker);
        }
        return out.toString();
    }

    private String toScript(String value, boolean superscript) {
        String normal = "0123456789+-=()in";
        String raised = "⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁱⁿ";
        String lowered = "₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎ᵢₙ";
        String target = superscript ? raised : lowered;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            int at = normal.indexOf(value.charAt(i));
            out.append(at >= 0 ? target.charAt(at) : value.charAt(i));
        }
        return out.toString();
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
    private android.graphics.drawable.GradientDrawable round(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color); d.setCornerRadius(radius); d.setStroke(dp(1), PageForgeStyle.stroke(this)); return d;
    }
    private LinearLayout.LayoutParams wrap() { return new LinearLayout.LayoutParams(-1, -2); }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
