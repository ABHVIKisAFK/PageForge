package com.pageforge.capture;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** Local, offline reconstruction of OCR Markdown into a readable, paginated PDF. */
public final class ReconstructedPdf {
    private static final int PAGE_W = 595;
    private static final int PAGE_H = 842;
    private static final int LEFT = 54;
    private static final int RIGHT = 54;
    private static final int TOP = 66;
    private static final int BOTTOM = 62;
    private static final int CONTENT_W = PAGE_W - LEFT - RIGHT;

    private ReconstructedPdf() {}

    public static void write(Context context, Uri destination, String markdown) throws Exception {
        if (markdown == null || markdown.trim().isEmpty()) {
            throw new IllegalArgumentException("There is no extracted text to export.");
        }
        PdfDocument pdf = new PdfDocument();
        PageWriter writer = new PageWriter(pdf);
        try {
            String[] lines = markdown.replace("\r", "").split("\n");
            StringBuilder paragraph = new StringBuilder();
            for (String raw : lines) {
                String line = raw.trim();
                if (line.isEmpty()) {
                    flush(writer, paragraph, 0);
                    continue;
                }
                if (line.matches("\\[Page\\s+\\d+\\]")) {
                    flush(writer, paragraph, 0);
                    writer.addPageLabel(line);
                    continue;
                }
                if (line.startsWith("#")) {
                    flush(writer, paragraph, 0);
                    int level = 0;
                    while (level < line.length() && line.charAt(level) == '#') level++;
                    writer.addBlock(line.substring(level).trim(), level == 1 ? 23 : level == 2 ? 19 : 16,
                        true, 12, 7);
                } else if (line.startsWith("- ") || line.startsWith("* ")) {
                    flush(writer, paragraph, 0);
                    writer.addBlock("•  " + line.substring(2), 12, false, 4, 2);
                } else if (line.matches("\\d+[.)]\\s+.*")) {
                    flush(writer, paragraph, 0);
                    writer.addBlock(line, 12, false, 4, 2);
                } else if (line.startsWith(">")) {
                    flush(writer, paragraph, 0);
                    writer.addBlock(line.substring(1).trim(), 12, false, 5, 3);
                } else {
                    if (paragraph.length() > 0) paragraph.append(' ');
                    paragraph.append(line);
                }
            }
            flush(writer, paragraph, 0);
            writer.finish();
            try (OutputStream out = context.getContentResolver().openOutputStream(destination, "w")) {
                if (out == null) throw new IllegalStateException("Android could not open the PDF destination.");
                pdf.writeTo(out);
                out.flush();
            }
        } finally {
            pdf.close();
        }
    }

    private static void flush(PageWriter writer, StringBuilder paragraph, int ignored) {
        if (paragraph.length() == 0) return;
        writer.addBlock(paragraph.toString(), 12, false, 8, 5);
        paragraph.setLength(0);
    }

    private static final class PageWriter {
        final PdfDocument pdf;
        PdfDocument.Page page;
        Canvas canvas;
        int y;
        int pageNumber = 0;
        final Paint footer = new Paint(Paint.ANTI_ALIAS_FLAG);

        PageWriter(PdfDocument pdf) { this.pdf = pdf; startPage(); }

        void startPage() {
            PdfDocument.PageInfo info = new PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, ++pageNumber).create();
            page = pdf.startPage(info);
            canvas = page.getCanvas();
            canvas.drawColor(0xFFFFFFFF);
            Paint top = new Paint(Paint.ANTI_ALIAS_FLAG);
            top.setColor(0xffd85c26);
            top.setTextSize(9);
            top.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            canvas.drawText("PAGEFORGE  /  RECONSTRUCTED TEXT", LEFT, 35, top);
            Paint rule = new Paint(Paint.ANTI_ALIAS_FLAG);
            rule.setColor(0xffeadfd5);
            rule.setStrokeWidth(1);
            canvas.drawLine(LEFT, 47, PAGE_W - RIGHT, 47, rule);
            y = TOP;
        }

        void endPage() {
            footer.setColor(0xff8b8179);
            footer.setTextSize(9);
            footer.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            canvas.drawLine(LEFT, PAGE_H - 43, PAGE_W - RIGHT, PAGE_H - 43, footer);
            String label = String.valueOf(pageNumber);
            canvas.drawText(label, PAGE_W - RIGHT - footer.measureText(label), PAGE_H - 25, footer);
            pdf.finishPage(page);
        }

        void nextPage() { endPage(); startPage(); }

        void addPageLabel(String value) {
            if (y > TOP) y += 5;
            if (y > PAGE_H - BOTTOM - 24) nextPage();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xffd85c26);
            p.setTextSize(10);
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            canvas.drawText(value.toUpperCase(), LEFT, y, p);
            y += 22;
        }

        void addBlock(String value, float size, boolean bold, int before, int after) {
            if (value == null || value.trim().isEmpty()) return;
            y += before;
            TextPaint paint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(0xff292521);
            paint.setTextSize(size);
            paint.setTypeface(Typeface.create("serif", bold ? Typeface.BOLD : Typeface.NORMAL));
            StaticLayout layout = StaticLayout.Builder.obtain(value, 0, value.length(), paint, CONTENT_W)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .setLineSpacing(3, 1.12f)
                .build();
            for (int i = 0; i < layout.getLineCount(); i++) {
                int lineTop = layout.getLineTop(i);
                int lineBottom = layout.getLineBottom(i);
                int lineHeight = lineBottom - lineTop;
                if (y + lineHeight > PAGE_H - BOTTOM) nextPage();
                int start = layout.getLineStart(i);
                int end = layout.getLineEnd(i);
                String text = value.substring(start, Math.max(start, end)).trim();
                if (!text.isEmpty()) {
                    float x = LEFT + layout.getLineLeft(i);
                    canvas.drawText(text, x, y + layout.getLineBaseline(i) - lineTop, paint);
                }
                y += lineHeight;
            }
            y += after;
        }

        void finish() { if (page != null) endPage(); }
    }
}
