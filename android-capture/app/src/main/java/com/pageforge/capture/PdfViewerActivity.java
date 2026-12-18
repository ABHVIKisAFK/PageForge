package com.pageforge.capture;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;

public class PdfViewerActivity extends Activity {
    private ParcelFileDescriptor descriptor;
    private PdfRenderer renderer;
    private ImageView image;
    private TextView pageLabel;
    private Button previous, next;
    private int pageIndex;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(12), dp(14), dp(12));
        root.setBackground(PageForgeStyle.backgroundDrawable(this));
        TextView brand = new TextView(this);
        brand.setText("PageForge");
        brand.setGravity(Gravity.CENTER);
        brand.setTextSize(PageForgeStyle.font(this, 23));
        brand.setTextColor(PageForgeStyle.primaryText(this));
        brand.setTypeface(PageForgeStyle.typeface(this, android.graphics.Typeface.BOLD));
        root.addView(brand, new LinearLayout.LayoutParams(-1, dp(42)));
        TextView heading = new TextView(this);
        heading.setText("PDF Viewer");
        heading.setGravity(Gravity.CENTER);
        heading.setTextSize(PageForgeStyle.font(this, 12));
        heading.setTextColor(PageForgeStyle.mutedText(this));
        root.addView(heading, new LinearLayout.LayoutParams(-1, dp(26)));
        image = new ImageView(this);
        image.setAdjustViewBounds(true);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setBackgroundColor(PageForgeStyle.surface(this));
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        imageParams.topMargin = dp(8);
        imageParams.bottomMargin = dp(8);
        root.addView(image, imageParams);
        pageLabel = new TextView(this);
        pageLabel.setGravity(Gravity.CENTER);
        pageLabel.setTextColor(PageForgeStyle.primaryText(this));
        pageLabel.setTextSize(PageForgeStyle.font(this, 13));
        root.addView(pageLabel, new LinearLayout.LayoutParams(-1, dp(32)));
        LinearLayout controls = new LinearLayout(this);
        controls.setGravity(Gravity.CENTER);
        previous = makeButton("Previous");
        next = makeButton("Next");
        controls.addView(previous, new LinearLayout.LayoutParams(0, dp(48), 1f));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, dp(48), 1f);
        np.leftMargin = dp(10);
        controls.addView(next, np);
        root.addView(controls, new LinearLayout.LayoutParams(-1, dp(52)));
        previous.setOnClickListener(v -> showPage(pageIndex - 1));
        next.setOnClickListener(v -> showPage(pageIndex + 1));
        Button back = makeButton("Back to Home");
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, dp(44));
        bp.topMargin = dp(8);
        root.addView(back, bp);
        back.setOnClickListener(v -> finish());
        setContentView(root);
        Uri uri = getIntent().getData();
        try {
            if (uri == null) throw new IOException("No PDF was selected.");
            descriptor = getContentResolver().openFileDescriptor(uri, "r");
            if (descriptor == null) throw new IOException("Android could not open this PDF.");
            renderer = new PdfRenderer(descriptor);
            if (renderer.getPageCount() == 0) throw new IOException("This PDF has no pages.");
            showPage(0);
        } catch (Exception e) {
            Toast.makeText(this, "Could not open PDF: " + e.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void showPage(int index) {
        if (renderer == null || index < 0 || index >= renderer.getPageCount()) return;
        pageIndex = index;
        try (PdfRenderer.Page page = renderer.openPage(index)) {
            float scale = Math.min(2f, Math.min(1400f / page.getWidth(), 1800f / page.getHeight()));
            int width = Math.max(1, Math.round(page.getWidth() * scale));
            int height = Math.max(1, Math.round(page.getHeight() * scale));
            Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(Color.WHITE);
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            Bitmap old = (Bitmap) image.getTag();
            image.setImageBitmap(bitmap);
            image.setTag(bitmap);
            if (old != null && !old.isRecycled()) old.recycle();
            pageLabel.setText("Page " + (index + 1) + " of " + renderer.getPageCount());
            previous.setEnabled(index > 0);
            next.setEnabled(index < renderer.getPageCount() - 1);
            previous.setAlpha(index > 0 ? 1f : .45f);
            next.setAlpha(index < renderer.getPageCount() - 1 ? 1f : .45f);
        } catch (Exception e) {
            Toast.makeText(this, "Could not render this page.", Toast.LENGTH_SHORT).show();
        }
    }

    private Button makeButton(String value) {
        Button b = new Button(this);
        b.setText(value);
        b.setAllCaps(false);
        b.setTextSize(PageForgeStyle.font(this, 13));
        b.setTextColor(PageForgeStyle.dark(this) ? Color.rgb(255,196,157) : Color.rgb(177,77,29));
        b.setTypeface(PageForgeStyle.typeface(this, android.graphics.Typeface.BOLD));
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setColor(PageForgeStyle.dark(this) ? Color.rgb(67,48,38) : Color.rgb(255,239,226));
        shape.setCornerRadius(dp(14));
        shape.setStroke(dp(1), PageForgeStyle.stroke(this));
        b.setBackground(shape);
        return b;
    }

    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    @Override protected void onDestroy() {
        if (image != null) {
            Bitmap bitmap = (Bitmap) image.getTag();
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        }
        if (renderer != null) renderer.close();
        if (descriptor != null) try { descriptor.close(); } catch (IOException ignored) {}
        super.onDestroy();
    }
}
