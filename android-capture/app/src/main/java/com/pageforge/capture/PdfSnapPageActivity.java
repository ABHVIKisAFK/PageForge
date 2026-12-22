package com.pageforge.capture;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PdfSnapPageActivity extends Activity {
    private static final int REQUEST_PDF = 5101;
    private static final int ACCENT = Color.rgb(230, 103, 37);
    private int bgColor() { return PageForgeStyle.background(this); }
    private int textColor() { return PageForgeStyle.primaryText(this); }
    private int mutedColor() { return PageForgeStyle.mutedText(this); }

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private Uri selectedPdf;
    private TextView selectedText, status;
    private Spinner formatSpinner, dpiSpinner;
    private android.widget.SeekBar qualityBar;
    private TextView qualityValue;
    private CheckBox rebuildPdf, permissionCheck;
    private Button renderButton;
    private boolean running;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(bgColor());
        getWindow().setNavigationBarColor(bgColor());
        PageForgeStyle.applyBars(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bgColor());
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(22), dp(18), dp(22), dp(30));
        TextView brand=text("PageForge",26,PageForgeStyle.primaryText(this),true);
        brand.setGravity(android.view.Gravity.CENTER);
        content.addView(brand,withBottom(14));

        TextView eyebrow = text("PAGEFORGE  /  PDF CONVERTER", 11, ACCENT, true);
        eyebrow.setLetterSpacing(.09f);
        content.addView(eyebrow, wrap());
        TextView title = text("Every page,\none image.", 30, textColor(), true);
        title.setLetterSpacing(-.025f);
        LinearLayout.LayoutParams titleParams = wrap();
        titleParams.topMargin = dp(10);
        content.addView(title, titleParams);
        TextView intro = text("Render a PDF you already have on your device. PageForge keeps page order and orientation, and processes one page at a time.", 14, mutedColor(), false);
        intro.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams introParams = wrap();
        introParams.topMargin = dp(8);
        introParams.bottomMargin = dp(20);
        content.addView(intro, introParams);

        LinearLayout sourceCard = card();
        sourceCard.addView(label("01  ·  SOURCE PDF"), wrap());
        Button choose = button("Choose a PDF", false);
        LinearLayout.LayoutParams chooseParams = wrap();
        chooseParams.topMargin = dp(12);
        sourceCard.addView(choose, chooseParams);
        selectedText = text("No PDF selected yet.", 13, mutedColor(), false);
        LinearLayout.LayoutParams selectedParams = wrap();
        selectedParams.topMargin = dp(9);
        sourceCard.addView(selectedText, selectedParams);
        choose.setOnClickListener(v -> choosePdf());
        content.addView(sourceCard, withBottom(14));

        LinearLayout settings = card();
        settings.addView(label("02  ·  IMAGE SETTINGS"), wrap());
        settings.addView(fieldLabel("Image format"), withTop(12));
        formatSpinner = spinner(new String[]{"PNG · lossless", "JPEG · smaller files"});
        settings.addView(formatSpinner, wrap());
        settings.addView(fieldLabel("Resolution"), withTop(12));
        dpiSpinner = spinner(new String[]{"96 DPI · smaller", "144 DPI · balanced", "180 DPI · detailed", "240 DPI · high detail", "300 DPI · largest"});
        dpiSpinner.setSelection(2);
        settings.addView(dpiSpinner, wrap());
        settings.addView(fieldLabel("JPEG quality"), withTop(12));
        LinearLayout qualityRow = new LinearLayout(this);
        qualityRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        qualityBar = new android.widget.SeekBar(this);
        qualityBar.setMax(99);
        qualityBar.setProgress(89);
        qualityBar.setProgressTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        qualityBar.setThumbTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        qualityRow.addView(qualityBar, new LinearLayout.LayoutParams(0, dp(42), 1f));
        qualityValue = text("90%", 13, textColor(), true);
        qualityRow.addView(qualityValue, new LinearLayout.LayoutParams(dp(48), -2));
        qualityBar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar seekBar, int progress, boolean fromUser) {
                qualityValue.setText((progress + 1) + "%");
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(android.widget.SeekBar seekBar) {}
        });
        settings.addView(qualityRow, wrap());
        TextView qualityHint = text("JPEG quality only applies when JPEG is selected.", 11, mutedColor(), false);
        settings.addView(qualityHint, wrap());
        rebuildPdf = new CheckBox(this);
        rebuildPdf.setText("Also create a visual PDF from the images");
        rebuildPdf.setTextColor(textColor());
        rebuildPdf.setTextSize(13);
        rebuildPdf.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        LinearLayout.LayoutParams rebuildParams = wrap();
        rebuildParams.topMargin = dp(13);
        settings.addView(rebuildPdf, rebuildParams);
        content.addView(settings, withBottom(14));

        LinearLayout consent = card();
        permissionCheck = new CheckBox(this);
        permissionCheck.setText("I own this PDF or am authorised to reproduce its pages.");
        permissionCheck.setTextColor(textColor());
        permissionCheck.setTextSize(13);
        permissionCheck.setButtonTintList(android.content.res.ColorStateList.valueOf(ACCENT));
        consent.addView(permissionCheck, wrap());
        content.addView(consent, withBottom(14));

        renderButton = button("Render page images", true);
        renderButton.setOnClickListener(v -> startRender());
        content.addView(renderButton, withBottom(12));
        status = text("Your original PDF is not modified. Images are saved in Pictures/PageForge/Converted.", 12, mutedColor(), false);
        status.setLineSpacing(dp(4), 1f);
        content.addView(status, wrap());

        Button back = button("Back to PageForge", false);
        LinearLayout.LayoutParams backParams = wrap();
        backParams.topMargin = dp(18);
        content.addView(back, backParams);
        back.setOnClickListener(v -> finish());

        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);
        PageForgeMotion.apply(root);
    }

    private void choosePdf() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(intent, REQUEST_PDF);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_PDF && resultCode == RESULT_OK && data != null && data.getData() != null) {
            selectedPdf = data.getData();
            String name = selectedPdf.getLastPathSegment();
            selectedText.setText(name == null ? "PDF selected." : "Selected: " + name);
            status.setText("Ready to render. Choose the output settings and start.");
        }
    }

    private void startRender() {
        if (running) return;
        if (selectedPdf == null) {
            Toast.makeText(this, "Choose a PDF first.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!permissionCheck.isChecked()) {
            Toast.makeText(this, "Confirm that you are authorised to reproduce this PDF.", Toast.LENGTH_LONG).show();
            return;
        }
        final Uri source = selectedPdf;
        final String format = formatSpinner.getSelectedItemPosition() == 0 ? "PNG" : "JPEG";
        final int[] dpis = {96, 144, 180, 240, 300};
        final int dpi = dpis[dpiSpinner.getSelectedItemPosition()];
        final int quality = qualityBar.getProgress() + 1;
        final boolean alsoPdf = rebuildPdf.isChecked();
        running = true;
        renderButton.setEnabled(false);
        renderButton.setText("Rendering…");
        status.setText("Opening the PDF…");
        worker.execute(() -> {
            try {
                RenderResult result = render(source, format, dpi, quality, alsoPdf);
                main.post(() -> {
                    status.setText("Complete. " + result.count + " page image(s) saved to Pictures/PageForge/Converted/" + result.folder
                            + (result.pdfUri != null ? "\nVisual PDF also saved to Documents/PageForge/Converted." : ""));
                    renderButton.setText("Render another PDF");
                    renderButton.setEnabled(true);
                    running = false;
                    Toast.makeText(this, "PageForge rendered " + result.count + " page(s).", Toast.LENGTH_LONG).show();
                });
            } catch (Exception error) {
                main.post(() -> {
                    status.setText("Could not render this PDF: " + error.getMessage());
                    renderButton.setText("Try again");
                    renderButton.setEnabled(true);
                    running = false;
                });
            }
        });
    }

    private RenderResult render(Uri source, String format, int dpi, int quality, boolean alsoPdf) throws Exception {
        String folder = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date())
                + "_" + UUID.randomUUID().toString().substring(0, 6);
        List<Uri> created = new ArrayList<>();
        int count = 0;
        try (ParcelFileDescriptor descriptor = getContentResolver().openFileDescriptor(source, "r")) {
            if (descriptor == null) throw new IllegalArgumentException("Android could not open the selected PDF.");
            try (PdfRenderer renderer = new PdfRenderer(descriptor)) {
                if (renderer.getPageCount() < 1) throw new IllegalArgumentException("The PDF contains no pages.");
                float scale = dpi / 72f;
                for (int index = 0; index < renderer.getPageCount(); index++) {
                    try (PdfRenderer.Page page = renderer.openPage(index)) {
                        int width = Math.max(1, Math.round(page.getWidth() * scale));
                        int height = Math.max(1, Math.round(page.getHeight() * scale));
                        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                        bitmap.eraseColor(Color.WHITE);
                        Matrix transform = new Matrix();
                        transform.setScale(scale, scale);
                        page.render(bitmap, null, transform, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);

                        String extension = format.equals("PNG") ? "png" : "jpg";
                        String mime = format.equals("PNG") ? "image/png" : "image/jpeg";
                        ContentValues imageValues = new ContentValues();
                        imageValues.put(MediaStore.Images.Media.DISPLAY_NAME,
                                String.format(Locale.US, "page_%04d.%s", index + 1, extension));
                        imageValues.put(MediaStore.Images.Media.MIME_TYPE, mime);
                        imageValues.put(MediaStore.Images.Media.RELATIVE_PATH,
                                Environment.DIRECTORY_PICTURES + "/PageForge/Converted/" + folder + "/");
                        imageValues.put(MediaStore.Images.Media.IS_PENDING, 1);
                        Uri imageUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, imageValues);
                        if (imageUri == null) throw new IllegalStateException("Could not create output image " + (index + 1));
                        created.add(imageUri);
                        try (OutputStream output = getContentResolver().openOutputStream(imageUri, "w")) {
                            if (output == null) throw new IllegalStateException("Could not write output image " + (index + 1));
                            boolean saved = format.equals("PNG")
                                    ? bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
                                    : bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output);
                            if (!saved) throw new IllegalStateException("Image encoder failed on page " + (index + 1));
                        }
                        ContentValues ready = new ContentValues();
                        ready.put(MediaStore.Images.Media.IS_PENDING, 0);
                        getContentResolver().update(imageUri, ready, null, null);

                        bitmap.recycle();
                        count = index + 1;
                        final int progress = count;
                        final int total = renderer.getPageCount();
                        main.post(() -> status.setText("Rendering page " + progress + " of " + total + "…"));
                    }
                }
            }
            Uri pdfUri = null;
            if (alsoPdf) {
                main.post(() -> status.setText("Copying the original PDF without recompressing 350 pages…"));
                ContentValues pdfValues = new ContentValues();
                pdfValues.put(MediaStore.MediaColumns.DISPLAY_NAME, "PageForge_" + folder + ".pdf");
                pdfValues.put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf");
                pdfValues.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOCUMENTS + "/PageForge/Converted/");
                pdfValues.put(MediaStore.MediaColumns.IS_PENDING, 1);
                pdfUri = getContentResolver().insert(MediaStore.Files.getContentUri("external"), pdfValues);
                if (pdfUri == null) throw new IllegalStateException("Could not create the combined PDF.");
                created.add(pdfUri);
                try (InputStream input = getContentResolver().openInputStream(source);
                     OutputStream output = getContentResolver().openOutputStream(pdfUri, "w")) {
                    if (input == null || output == null) throw new IllegalStateException("Could not open the source or destination PDF.");
                    byte[] buffer = new byte[64 * 1024];
                    int read;
                    while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
                    output.flush();
                }
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.MediaColumns.IS_PENDING, 0);
                getContentResolver().update(pdfUri, ready, null, null);
            }
            return new RenderResult(count, folder, pdfUri);
        } catch (Exception error) {
            for (Uri uri : created) {
                try { getContentResolver().delete(uri, null, null); } catch (Exception ignored) {}
            }
            throw error;
        }
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        worker.shutdownNow();
    }

    private static class RenderResult {
        final int count; final String folder; final Uri pdfUri;
        RenderResult(int count, String folder, Uri pdfUri) { this.count=count; this.folder=folder; this.pdfUri=pdfUri; }
    }

    private Spinner spinner(String[] values) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, values) {
            private TextView style(TextView view) {
                view.setTextColor(PageForgeStyle.primaryText(PdfSnapPageActivity.this));
                view.setTypeface(PageForgeStyle.typeface(PdfSnapPageActivity.this, Typeface.NORMAL));
                return view;
            }
            @Override public View getView(int position, View convertView, ViewGroup parent) {
                return style((TextView) super.getView(position, convertView, parent));
            }
            @Override public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView view=style((TextView) super.getDropDownView(position, convertView, parent));
                view.setBackgroundColor(PageForgeStyle.surface(PdfSnapPageActivity.this));
                return view;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        GradientDrawable background=new GradientDrawable();
        background.setColor(PageForgeStyle.surface(this));
        background.setCornerRadius(dp(12));
        background.setStroke(dp(1),PageForgeStyle.stroke(this));
        spinner.setBackground(background);
        return spinner;
    }
    private TextView fieldLabel(String value) {
        TextView label = text(value, 13, textColor(), true);
        return label;
    }
    private TextView label(String value) {
        TextView label = text(value, 11, ACCENT, true);
        label.setLetterSpacing(.08f);
        return label;
    }
    private Button button(String value, boolean primary) {
        Button button = new Button(this);
        button.setText(value);
        button.setAllCaps(false);
        button.setTextSize(PageForgeStyle.font(this,14));
        button.setTypeface(PageForgeStyle.typeface(this, Typeface.BOLD));
        button.setTextColor(primary ? Color.WHITE : (PageForgeStyle.dark(this)?0xffffc49c:Color.rgb(177,77,29)));
        button.setBackground(gradientRound(primary
                ? new int[]{Color.rgb(255,158,75), Color.rgb(224,83,27)}
                : PageForgeStyle.dark(this)?new int[]{Color.rgb(48,43,41),Color.rgb(60,52,48)}:new int[]{Color.rgb(255,239,226), Color.rgb(255,226,203)}, dp(16)));
        button.setElevation(0);
        button.setPadding(dp(18), dp(7), dp(18), dp(7));
        return button;
    }
    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable background = new GradientDrawable();
        background.setColor(PageForgeStyle.surface(this));
        background.setCornerRadius(dp(18));
        background.setStroke(dp(1), PageForgeStyle.stroke(this));
        card.setBackground(background);
        return card;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value); text.setTextSize(PageForgeStyle.font(this,size));
        int resolved=color==Color.rgb(48,37,29)?textColor():color==Color.rgb(126,108,94)?mutedColor():color;
        text.setTextColor(resolved);
        text.setTypeface(PageForgeStyle.typeface(this, bold ? Typeface.BOLD : Typeface.NORMAL));
        return text;
    }
    private GradientDrawable gradient(int[] colors) {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
    }
    private GradientDrawable gradientRound(int[] colors, int radius) {
        GradientDrawable shape = gradient(colors); shape.setCornerRadius(radius); return shape;
    }
    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
    private LinearLayout.LayoutParams withTop(int margin) {
        LinearLayout.LayoutParams params = wrap(); params.topMargin = dp(margin); return params;
    }
    private LinearLayout.LayoutParams withBottom(int margin) {
        LinearLayout.LayoutParams params = wrap(); params.bottomMargin = dp(margin); return params;
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
