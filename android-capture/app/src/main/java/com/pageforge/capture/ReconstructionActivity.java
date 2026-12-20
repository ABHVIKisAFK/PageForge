package com.pageforge.capture;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Presentation-only reconstruction view. It does not perform or modify OCR. */
public final class ReconstructionActivity extends Activity {
    private WebView preview;
    private TextView status;
    private String sourceText;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        sourceText = getSharedPreferences("pageforge", MODE_PRIVATE).getString("last_ocr_text", "");
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(10), dp(16), dp(12));
        root.setBackgroundColor(PageForgeStyle.background(this));

        TextView title = new TextView(this);
        title.setText("PageForge");
        title.setGravity(Gravity.CENTER);
        title.setTextColor(PageForgeStyle.primaryText(this));
        title.setTextSize(PageForgeStyle.font(this, 23));
        title.setTypeface(PageForgeStyle.typeface(this, Typeface.BOLD));
        root.addView(title, new LinearLayout.LayoutParams(-1, dp(42)));

        TextView heading = new TextView(this);
        heading.setText("RECONSTRUCTED DOCUMENT");
        heading.setGravity(Gravity.CENTER);
        heading.setTextColor(0xffe66725);
        heading.setTextSize(11);
        heading.setLetterSpacing(.12f);
        root.addView(heading, new LinearLayout.LayoutParams(-1, dp(26)));

        LinearLayout actions = new LinearLayout(this);
        Button back = button("Back");
        back.setOnClickListener(v -> finish());
        Button font = button("Change font");
        font.setOnClickListener(v -> { PageForgeStyle.cycleFontFamily(this); render(); });
        Button refresh = button("Refresh");
        refresh.setOnClickListener(v -> {
            sourceText = getSharedPreferences("pageforge", MODE_PRIVATE).getString("last_ocr_text", "");
            render();
        });
        actions.addView(back, new LinearLayout.LayoutParams(0, dp(44), 1));
        actions.addView(font, new LinearLayout.LayoutParams(0, dp(44), 1));
        actions.addView(refresh, new LinearLayout.LayoutParams(0, dp(44), 1));
        root.addView(actions);

        status = new TextView(this);
        status.setTextColor(PageForgeStyle.mutedText(this));
        status.setTextSize(PageForgeStyle.font(this, 12));
        root.addView(status, new LinearLayout.LayoutParams(-1, dp(34)));

        preview = new WebView(this);
        WebSettings settings = preview.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        preview.setBackgroundColor(PageForgeStyle.background(this));
        root.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        render();
    }

    private void render() {
        if (sourceText == null || sourceText.trim().isEmpty()) {
            status.setText("Run OCR first. Your extracted text will appear here.");
            preview.loadDataWithBaseURL(null, html("<p>No extracted text available yet.</p>"), "text/html", "UTF-8", null);
            return;
        }
        status.setText("Presentation only · OCR source is unchanged · " + PageForgeStyle.fontFamilyLabel(this));
        String body = looksLikeHtml(sourceText) ? sanitizeHtml(sourceText) : markdown(sourceText);
        preview.loadDataWithBaseURL("https://pageforge.local/", html(body), "text/html", "UTF-8", null);
    }

    private String html(String body) {
        boolean dark = PageForgeStyle.dark(this);
        String bg = dark ? "#19191b" : "#fff8f2";
        String surface = dark ? "#262629" : "#ffffff";
        String fg = dark ? "#f5f0eb" : "#30251d";
        String muted = dark ? "#beb4aa" : "#7e6c5e";
        String border = dark ? "#514a44" : "#e8d8ca";
        String family = PageForgeStyle.fontFamily(this);
        int size = PageForgeStyle.font(this, 16);
        return "<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<script>window.MathJax={tex:{inlineMath:[['$','$'],['\\\\(','\\\\)']],displayMath:[['$$','$$'],['\\\\[','\\\\]']],processEscapes:true},options:{skipHtmlTags:['script','noscript','style','textarea','pre','code']}};</script>"
            + "<script defer src='https://cdn.jsdelivr.net/npm/mathjax@3/es5/tex-mml-chtml.js'></script>"
            + "<style>body{margin:0;padding:16px;background:" + bg + ";color:" + fg + ";font-family:" + family + ",sans-serif;font-size:" + size + "px;line-height:1.65}"
            + "article{max-width:900px;margin:auto;padding:22px;background:" + surface + ";border:1px solid " + border + ";border-radius:18px;box-sizing:border-box}"
            + "h1,h2,h3,h4{line-height:1.3;margin:1.3em 0 .55em}h1{font-size:1.65em}h2{font-size:1.4em}p{margin:.5em 0 1em}"
            + "ul,ol{padding-left:1.5em}li{margin:.35em 0}blockquote{border-left:3px solid #e66725;padding-left:1em;color:" + muted + "}"
            + "table{border-collapse:collapse;width:100%;display:block;overflow-x:auto;margin:1em 0}td,th{border:1px solid " + border + ";padding:8px;text-align:left}th{background:" + bg + "}"
            + "pre,code{font-family:monospace;white-space:pre-wrap;overflow-wrap:anywhere;background:" + bg + ";padding:.15em .3em;border-radius:5px}"
            + "img{max-width:100%;height:auto}.mjx-container{max-width:100%;overflow-x:auto;overflow-y:hidden}</style></head><body><article>" + body + "</article></body></html>";
    }

    private boolean looksLikeHtml(String s) {
        return Pattern.compile("(?is)<(?:p|div|h[1-6]|table|ul|ol|li|br|b|strong|i|em|sub|sup|blockquote|pre)\\b").matcher(s).find();
    }

    private String sanitizeHtml(String input) {
        String s = input.replaceAll("(?is)<(script|style|iframe|object|embed|form|svg|canvas)[^>]*>.*?</\\1\\s*>", "");
        s = s.replaceAll("(?is)<(script|style|iframe|object|embed|form|svg|canvas)[^>]*/?>", "");
        s = s.replaceAll("(?i)\\s+on[a-z]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)", "");
        s = s.replaceAll("(?i)(href|src)\\s*=\\s*(\"\\s*javascript:[^\"]*\"|'\\s*javascript:[^']*')", "");
        Matcher tags = Pattern.compile("(?is)</?([a-z][a-z0-9]*)\\b[^>]*>").matcher(s);
        StringBuffer out = new StringBuffer();
        while (tags.find()) {
            String tag = tags.group(1).toLowerCase();
            boolean allowed = " p br h1 h2 h3 h4 h5 h6 b strong i em u s sub sup ul ol li blockquote pre code table thead tbody tfoot tr th td hr article section div span ".contains(" " + tag + " ");
            String replacement = allowed ? (tags.group().startsWith("</") ? "</" + tag + ">" : "<" + tag + ">") : "";
            tags.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        tags.appendTail(out);
        return out.toString();
    }

    private String markdown(String input) {
        StringBuilder out = new StringBuilder();
        boolean inList = false;
        boolean ordered = false;
        for (String raw : input.replace("\r", "").split("\n")) {
            String line = raw.trim();
            if (line.isEmpty()) {
                if (inList) { out.append(ordered ? "</ol>" : "</ul>"); inList = false; }
                continue;
            }
            Matcher item = Pattern.compile("^([-*•]|\\d+[.)])\\s+(.+)$").matcher(line);
            if (item.matches()) {
                boolean nextOrdered = Character.isDigit(item.group(1).charAt(0));
                if (!inList || ordered != nextOrdered) {
                    if (inList) out.append(ordered ? "</ol>" : "</ul>");
                    ordered = nextOrdered;
                    out.append(ordered ? "<ol>" : "<ul>");
                    inList = true;
                }
                out.append("<li>").append(inline(escape(item.group(2)))).append("</li>");
            } else {
                if (inList) { out.append(ordered ? "</ol>" : "</ul>"); inList = false; }
                if (line.matches("^#{1,6}\\s+.*")) {
                    int n = 0; while (n < line.length() && line.charAt(n) == '#') n++;
                    out.append("<h").append(n).append(">").append(inline(escape(line.substring(n).trim()))).append("</h").append(n).append(">");
                } else if (line.matches("[-_=*]{3,}")) out.append("<hr>");
                else out.append("<p>").append(inline(escape(line))).append("</p>");
            }
        }
        if (inList) out.append(ordered ? "</ol>" : "</ul>");
        return out.toString();
    }

    private String inline(String s) {
        s = s.replaceAll("\\*\\*(.+?)\\*\\*", "<strong>$1</strong>");
        s = s.replaceAll("(?<!\\*)\\*(?!\\s)(.+?)(?<!\\s)\\*(?!\\*)", "<em>$1</em>");
        s = s.replaceAll("\\x60([^\\x60]+)\\x60", "<code>$1</code>");
        return s;
    }

    private String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private Button button(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(PageForgeStyle.font(this, 12));
        b.setTextColor(PageForgeStyle.primaryText(this));
        b.setBackgroundColor(PageForgeStyle.surface(this));
        return b;
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
}
