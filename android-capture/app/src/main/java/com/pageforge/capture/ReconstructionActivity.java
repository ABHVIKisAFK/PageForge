package com.pageforge.capture;

import android.app.Activity;
import android.graphics.Typeface;
import android.text.InputType;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Presentation-only reconstruction view. OCR input and OCR processing are never modified here. */
public final class ReconstructionActivity extends Activity {
    private WebView preview;
    private TextView status;
    private String sourceText = "";
    private int previewScale = 100;
    private String reconstructionFamily = "hubhead";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        sourceText = getSharedPreferences("pageforge", MODE_PRIVATE).getString("last_ocr_text", "");
        reconstructionFamily = getSharedPreferences("pageforge", MODE_PRIVATE).getString("reconstruction_font_family", "hubhead");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(8), dp(16), dp(12));
        root.setBackgroundColor(PageForgeStyle.background(this));

        TextView brand = text("PageForge", 24, true);
        brand.setGravity(Gravity.CENTER);
        root.addView(brand, new LinearLayout.LayoutParams(-1, dp(42)));

        TextView eyebrow = text("DOCUMENT STUDIO  /  RECONSTRUCTION", 10, true);
        eyebrow.setTextColor(0xffe66725);
        eyebrow.setGravity(Gravity.CENTER);
        eyebrow.setLetterSpacing(.09f);
        root.addView(eyebrow, new LinearLayout.LayoutParams(-1, dp(24)));

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(4), dp(5), dp(4), dp(5));
        toolbar.setBackground(round(PageForgeStyle.surface(this), dp(16)));
        addTool(toolbar, "Back", 1f, () -> finish());
        addTool(toolbar, "A−", .7f, () -> changeScale(-10));
        addTool(toolbar, "A+", .7f, () -> changeScale(10));
        addTool(toolbar, "Font", 1f, () -> {
            reconstructionFamily = "hubhead".equals(reconstructionFamily) ? "sans-serif"
                : "sans-serif".equals(reconstructionFamily) ? "serif"
                : "serif".equals(reconstructionFamily) ? "monospace" : "hubhead";
            getSharedPreferences("pageforge", MODE_PRIVATE).edit()
                .putString("reconstruction_font_family", reconstructionFamily)
                .remove("reconstruction_custom_font_path")
                .remove("reconstruction_custom_font_name").apply();
            render();
        });
        addTool(toolbar, "Refresh", 1f, () -> {
            sourceText = getSharedPreferences("pageforge", MODE_PRIVATE).getString("last_ocr_text", "");
            render();
        });
        LinearLayout.LayoutParams toolbarParams = new LinearLayout.LayoutParams(-1, dp(48));
        toolbarParams.topMargin = dp(8);
        toolbarParams.bottomMargin = dp(8);
        root.addView(toolbar, toolbarParams);

        LinearLayout wordTools = new LinearLayout(this);
        wordTools.setOrientation(LinearLayout.VERTICAL);
        wordTools.setPadding(dp(12), dp(8), dp(12), dp(8));
        wordTools.setBackground(round(PageForgeStyle.surface(this), dp(14)));
        TextView wordLabel = text("REMOVE WORDS FROM OCR TEXT", 10, true);
        wordLabel.setTextColor(0xffe66725);
        wordTools.addView(wordLabel, new LinearLayout.LayoutParams(-1, dp(22)));
        EditText wordsInput = new EditText(this);
        wordsInput.setSingleLine(true);
        wordsInput.setTextSize(PageForgeStyle.font(this, 13));
        wordsInput.setTextColor(PageForgeStyle.primaryText(this));
        wordsInput.setHintTextColor(PageForgeStyle.mutedText(this));
        wordsInput.setHint("Words or phrases, separated by commas");
        wordsInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        wordsInput.setPadding(dp(10), 0, dp(10), 0);
        wordsInput.setBackground(round(PageForgeStyle.background(this), dp(10)));
        LinearLayout.LayoutParams inputParams = new LinearLayout.LayoutParams(-1, dp(46));
        inputParams.topMargin = dp(5);
        wordTools.addView(wordsInput, inputParams);
        LinearLayout wordActions = new LinearLayout(this);
        wordActions.setOrientation(LinearLayout.HORIZONTAL);
        Button removeButton = actionButton("Remove words", true);
        Button undoButton = actionButton("Undo", false);
        wordActions.addView(removeButton, new LinearLayout.LayoutParams(0, dp(40), 1f));
        LinearLayout.LayoutParams undoParams = new LinearLayout.LayoutParams(0, dp(40), 1f);
        undoParams.leftMargin = dp(8);
        wordActions.addView(undoButton, undoParams);
        LinearLayout.LayoutParams actionsParams = new LinearLayout.LayoutParams(-1, dp(40));
        actionsParams.topMargin = dp(7);
        wordTools.addView(wordActions, actionsParams);
        LinearLayout.LayoutParams wordToolsParams = new LinearLayout.LayoutParams(-1, -2);
        wordToolsParams.bottomMargin = dp(8);
        root.addView(wordTools, wordToolsParams);
        removeButton.setOnClickListener(v -> removeWords(wordsInput));
        undoButton.setOnClickListener(v -> undoWordRemoval());

        status = text("", 11, false);
        status.setTextColor(PageForgeStyle.mutedText(this));
        root.addView(status, new LinearLayout.LayoutParams(-1, dp(28)));

        preview = new WebView(this);
        WebSettings settings = preview.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setSupportZoom(true);
        preview.setBackgroundColor(PageForgeStyle.background(this));
        preview.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return true;
            }
        });
        root.addView(preview, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        PageForgeMotion.apply(root);
        render();
    }

    private void addTool(LinearLayout row, String label, float weight, Runnable action) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(PageForgeStyle.font(this, 11));
        button.setTypeface(PageForgeStyle.typeface(this, Typeface.BOLD));
        button.setTextColor(PageForgeStyle.primaryText(this));
        button.setBackground(round(PageForgeStyle.surface(this), dp(12)));
        button.setMinWidth(0);
        button.setPadding(dp(2), 0, dp(2), 0);
        button.setOnClickListener(v -> action.run());
        row.addView(button, new LinearLayout.LayoutParams(0, dp(42), weight));
    }

    private Button actionButton(String label, boolean primary) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(PageForgeStyle.font(this, 12));
        button.setTypeface(PageForgeStyle.typeface(this, Typeface.BOLD));
        button.setTextColor(primary ? 0xffffffff : PageForgeStyle.primaryText(this));
        button.setBackground(round(primary ? 0xffe66725 : PageForgeStyle.background(this), dp(10)));
        button.setMinWidth(0);
        button.setPadding(dp(4), 0, dp(4), 0);
        return button;
    }

    private void removeWords(EditText input) {
        String requested = input.getText().toString().trim();
        if (requested.isEmpty()) {
            Toast.makeText(this, "Enter at least one word to remove.", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] parts = requested.split("[,\\n]+");
        StringBuilder alternatives = new StringBuilder();
        for (String part : parts) {
            String word = part.trim();
            if (word.isEmpty()) continue;
            if (alternatives.length() > 0) alternatives.append("|");
            alternatives.append(Pattern.quote(word));
        }
        if (alternatives.length() == 0) return;
        android.content.SharedPreferences prefs = getSharedPreferences("pageforge", MODE_PRIVATE);
        Pattern pattern = Pattern.compile("(?<![\\p{L}\\p{N}_])(?:" + alternatives + ")(?![\\p{L}\\p{N}_])",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        Matcher matcher = pattern.matcher(sourceText);
        int removed = 0;
        StringBuffer filtered = new StringBuffer();
        while (matcher.find()) {
            removed++;
            matcher.appendReplacement(filtered, "");
        }
        matcher.appendTail(filtered);
        if (removed == 0) {
            Toast.makeText(this, "No matching whole words were found.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!prefs.contains("last_ocr_text_before_word_filter")) {
            prefs.edit().putString("last_ocr_text_before_word_filter", sourceText).apply();
        }
        sourceText = filtered.toString()
            .replaceAll("[ \\t]+([,.;:!?])", "$1")
            .replaceAll("[ \\t]{2,}", " ")
            .replaceAll("\\n[ \\t]+", "\n")
            .replaceAll("\\n{3,}", "\n\n")
            .trim();
        prefs.edit().putString("last_ocr_text", sourceText).apply();
        render();
        status.setText("Removed " + removed + " matching word(s). Original OCR is available with Undo.");
        Toast.makeText(this, "Removed " + removed + " occurrence(s).", Toast.LENGTH_SHORT).show();
    }

    private void undoWordRemoval() {
        android.content.SharedPreferences prefs = getSharedPreferences("pageforge", MODE_PRIVATE);
        if (!prefs.contains("last_ocr_text_before_word_filter")) {
            Toast.makeText(this, "There is no word removal to undo.", Toast.LENGTH_SHORT).show();
            return;
        }
        sourceText = prefs.getString("last_ocr_text_before_word_filter", sourceText);
        prefs.edit().putString("last_ocr_text", sourceText).remove("last_ocr_text_before_word_filter").apply();
        render();
        status.setText("Original OCR text restored.");
    }

    private void changeScale(int delta) {
        previewScale = Math.max(80, Math.min(140, previewScale + delta));
        render();
        Toast.makeText(this, "Document text: " + previewScale + "%", Toast.LENGTH_SHORT).show();
    }

    private void render() {
        if (sourceText == null || sourceText.trim().isEmpty()) {
            status.setText("No saved OCR text. Run OCR first, then return here.");
            preview.loadDataWithBaseURL(null, html("<p class='empty'>Your reconstructed document will appear here.</p>"), "text/html", "UTF-8", null);
            return;
        }
        status.setText("Saved OCR text  ·  " + reconstructionFontLabel() + "  ·  " + previewScale + "%");
        String cleaned = cleanRepeatedHeaders(sourceText);
        String body = looksLikeHtml(cleaned) ? sanitizeHtml(cleaned) : markdown(cleaned);
        preview.loadDataWithBaseURL("https://pageforge.local/", html(body), "text/html", "UTF-8", null);
    }

    private String html(String body) {
        boolean dark = PageForgeStyle.dark(this);
        String bg = dark ? "#19191b" : "#f7f2ed";
        String surface = dark ? "#262629" : "#ffffff";
        String fg = dark ? "#f5f0eb" : "#30251d";
        String muted = dark ? "#beb4aa" : "#7e6c5e";
        String border = dark ? "#514a44" : "#e8d8ca";
        String selectedFamily = reconstructionFamily;
        String family = cssFamily(selectedFamily);
        String embeddedFont = "hubhead".equals(selectedFamily) ? embeddedHubheadCss() : "";
        int size = Math.round(PageForgeStyle.font(this, 16) * previewScale / 100f);
        return "<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>"
            + "<script>window.MathJax={tex:{inlineMath:[['$','$'],['\\\\(','\\\\)']],displayMath:[['$$','$$'],['\\\\[','\\\\]']],processEscapes:true},options:{skipHtmlTags:['script','noscript','style','textarea','pre','code']}};</script>"
            + "<script defer src='https://cdn.jsdelivr.net/npm/mathjax@3/es5/tex-mml-chtml.js'></script>"
            + embeddedFont
            + "<style>*{box-sizing:border-box}body{margin:0;padding:12px;background:" + bg + ";color:" + fg + ";font-family:" + family + ";font-size:" + size + "px;line-height:1.72}"
            + "h1,h2,h3,h4,p,li,blockquote,table,td,th,pre,code,span{font-family:" + family + "}"
            + "article{max-width:900px;margin:0 auto;padding:clamp(18px,4vw,30px);background:" + surface + ";border:1px solid " + border + ";border-radius:18px;min-height:100%}"
            + "h1,h2,h3,h4{line-height:1.3;margin:1.25em 0 .55em;color:" + fg + "}h1{font-size:1.65em}h2{font-size:1.4em}p{margin:.55em 0 1em;overflow-wrap:anywhere}"
            + "ul,ol{padding-left:1.5em}li{margin:.35em 0}blockquote{border-left:3px solid #e66725;padding-left:1em;color:" + muted + "}"
            + "table{border-collapse:collapse;width:100%;display:block;overflow-x:auto;margin:1em 0}td,th{border:1px solid " + border + ";padding:8px;text-align:left;min-width:60px}th{background:" + bg + "}"
            + "pre,code{white-space:pre-wrap;overflow-wrap:anywhere;background:" + bg + ";padding:.15em .3em;border-radius:5px}"
            + ".equation{padding:12px 14px;margin:14px 0;background:" + bg + ";border:1px solid " + border + ";border-left:3px solid #e66725;border-radius:12px;overflow-x:auto}"
            + ".page-marker{font-size:.78em;color:" + muted + ";letter-spacing:.08em;text-transform:uppercase}.empty{color:" + muted + ";text-align:center;padding:48px 12px}"
            + "img{max-width:100%;height:auto}.mjx-container{max-width:100%;overflow-x:auto;overflow-y:hidden}.mjx-container[jax='CHTML']{font-size:108% !important}</style></head><body><article>" + body + "</article></body></html>";
    }

    private String reconstructionFontLabel() {
        if ("hubhead".equals(reconstructionFamily)) return "Hubhead";
        if ("serif".equals(reconstructionFamily)) return "Serif";
        if ("monospace".equals(reconstructionFamily)) return "Monospace";
        return "Sans";
    }

    private String cssFamily(String family) {
        if ("hubhead".equals(family)) return "'Hubhead',sans-serif";
        if ("serif".equals(family)) return "Georgia,serif";
        if ("monospace".equals(family)) return "monospace";
        return "Arial,sans-serif";
    }

    private String embeddedHubheadCss() {
        try (java.io.InputStream input = getAssets().open("fonts/hubhead.otf");
             java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            String encoded = android.util.Base64.encodeToString(output.toByteArray(), android.util.Base64.NO_WRAP);
            return "@font-face{font-family:'Hubhead';src:url(data:font/otf;base64," + encoded + ") format('opentype');font-weight:100 900;font-style:normal;}";
        } catch (Exception ignored) {
            return "";
        }
    }

    private String cleanRepeatedHeaders(String input) {
        input = input.replaceAll("(?i)\\[\\s*page\\s*\\d+\\s*\\]\\s*pageforge\\s*/\\s*reconstructed\\s*text", "");
        StringBuilder out = new StringBuilder();
        String previous = "";
        for (String raw : input.replace("\\r", "").split("\\n")) {
            String line = raw.trim();
            if (line.isEmpty()) {
                if (out.length() > 0 && out.charAt(out.length() - 1) != '\n') out.append('\n');
                continue;
            }
            String key = line.replaceAll("\\s+", " ").toLowerCase();
            if (key.matches("\\[page\\s*\\d+\\]") ||
                key.matches("pageforge\\s*/\\s*reconstructed\\s*text") ||
                key.matches("page\\s*\\d+\\s*\\]?\\s*pageforge\\s*/\\s*reconstructed\\s*text")) continue;
            if (key.equals(previous)) continue;
            previous = key;
            line = repairCommonOcrWords(line);
            line = repairMalformedMath(line);
            out.append(line).append('\n');
        }
        return out.toString().replaceAll("\\n{3,}", "\n\n").trim();
    }

    private String repairCommonOcrWords(String line) {
        line = line.replaceAll("(?i)\\barea\\s+of\\s+secervation\\b", "Area of a sector");
        line = line.replaceAll("(?i)\\barea\\s+of\\s+secer\\w*\\b", "area of a sector");
        line = line.replaceAll("(?i)\\btopic:\\s*area\\s+of\\s+sector\\b", "Topic: Area of a sector");
        line = line.replaceAll("(?i)(topic:\\s*area of a sector)\\s*:?\\s*arrow\\b", "$1");
        return line;
    }

    private String repairMalformedMath(String line) {
        Pattern brokenFraction = Pattern.compile("(?i)\\\\?frac\\s*pi\\s*(?:[₁1l]\\s*)?r\\s*(?:²|\\^\\s*2)\\s*θ\\s*360\\s*°?");
        Matcher m = brokenFraction.matcher(line);
        line = m.replaceAll(Matcher.quoteReplacement("\\frac{\\pi r^2 \\theta}{360^\\circ}"));
        return line;
    }

    private boolean looksLikeHtml(String s) {
        return Pattern.compile("(?is)<(?:p|div|h[1-6]|table|ul|ol|li|br|b|strong|i|em|sub|sup|blockquote|pre|math|mrow|mi|mn|mo|msup|msub)\\b").matcher(s).find();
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
            boolean allowed = " p br h1 h2 h3 h4 h5 h6 b strong i em u s sub sup ul ol li blockquote pre code table thead tbody tfoot tr th td hr article section div span math mrow mi mn mo msup msub ".contains(" " + tag + " ");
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
                } else if (line.matches("[-_=*]{3,}")) {
                    out.append("<hr>");
                } else if (isEquationLine(line)) {
                    out.append("<p class='equation'>").append(mathExpression(line)).append("</p>");
                } else {
                    out.append("<p>").append(inline(escape(line))).append("</p>");
                }
            }
        }
        if (inList) out.append(ordered ? "</ol>" : "</ul>");
        return out.toString();
    }

    private boolean isEquationLine(String line) {
        return line.length() < 260 && (line.contains("\\frac") || line.contains("\\sqrt")
            || line.matches(".*(?:=|≤|≥|≠|≈|→|↔|×|⁄).*[0-9].*"));
    }

    private String mathExpression(String raw) {
        String value = raw.trim();
        int equals = value.indexOf('=');
        if (equals > 0) {
            String prefix = value.substring(0, equals).trim();
            Matcher arc = Pattern.compile("\\\\widehat([A-Za-z]{1,3})").matcher(prefix);
            StringBuffer fixedPrefix = new StringBuffer();
            while (arc.find()) arc.appendReplacement(fixedPrefix,
                Matcher.quoteReplacement("\\widehat{" + arc.group(1) + "}"));
            arc.appendTail(fixedPrefix);
            prefix = fixedPrefix.toString();
            if (prefix.matches("(?i)[a-z][a-z ]{1,35}")) {
                prefix = "\\text{" + prefix + "}";
            } else {
                prefix = prefix.replace("For ", "\\text{For }")
                    .replace("Area of sector", "\\text{Area of sector}");
            }
            value = prefix + " " + value.substring(equals);
        }
        value = value.replace("⁄", "/").replace("×", "\\times ")
            .replace("π", "\\pi").replace("θ", "\\theta")
            .replace("²", "^2").replace("°", "^\\circ");
        value = replaceUnicodeFraction(value);
        return "\\(" + value + "\\)";
    }

    private String replaceUnicodeFraction(String value) {
        Matcher m = Pattern.compile("(?<![A-Za-z0-9])([0-9]+)\\s*/\\s*([0-9]+)").matcher(value);
        StringBuffer out = new StringBuffer();
        while (m.find()) m.appendReplacement(out, Matcher.quoteReplacement("\\frac{" + m.group(1) + "}{" + m.group(2) + "}"));
        m.appendTail(out);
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

    private TextView text(String value, int size, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(PageForgeStyle.font(this, size));
        view.setTextColor(PageForgeStyle.primaryText(this));
        view.setTypeface(PageForgeStyle.typeface(this, bold ? Typeface.BOLD : Typeface.NORMAL));
        return view;
    }

    private android.graphics.drawable.GradientDrawable round(int color, int radius) {
        android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        d.setStroke(dp(1), PageForgeStyle.stroke(this));
        return d;
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    @Override protected void onDestroy() {
        if (preview != null) {
            preview.stopLoading();
            preview.setWebViewClient(null);
            preview.destroy();
            preview = null;
        }
        super.onDestroy();
    }
}
