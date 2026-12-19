package com.pageforge.capture;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class PdfViewerActivity extends Activity {
    private static final int PICK_PDF = 8501;
    private ParcelFileDescriptor descriptor;
    private PdfRenderer renderer;
    private ImageView pageImage;
    private TextView pageLabel, libraryStatus;
    private LinearLayout savedItems, header, controls;
    private boolean fullscreen=false;
    private Button previous, next;
    private int currentPage = 0;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(12));
        root.setBackgroundColor(PageForgeStyle.background(this));

        header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        TextView title = text("PDF Viewer", 25, true);
        header.addView(title, lp());
        TextView subtitle = text("Open and read your PDFs and captured pages.", 13, false);
        header.addView(subtitle, top(5));
        Button open = button("Open PDF", true);
        header.addView(open, top(12));
        open.setOnClickListener(v -> pickPdf());

        TextView savedHeading = text("Saved from extraction", 15, true);
        header.addView(savedHeading, top(14));
        libraryStatus = text("Loading your saved files…", 12, false);
        header.addView(libraryStatus, top(4));
        HorizontalScrollView savedScroll = new HorizontalScrollView(this);
        savedScroll.setHorizontalScrollBarEnabled(false);
        savedItems = new LinearLayout(this);
        savedItems.setOrientation(LinearLayout.HORIZONTAL);
        savedItems.setPadding(0, dp(8), 0, dp(4));
        savedScroll.addView(savedItems);
        header.addView(savedScroll, top(2));
        root.addView(header, lp());

        pageImage = new ImageView(this);
        pageImage.setAdjustViewBounds(true);
        pageImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pageImage.setOnClickListener(v->{ if(renderer!=null) setFullscreen(!fullscreen); });
        pageImage.setBackgroundColor(PageForgeStyle.surface(this));
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(-1, 0, 1f);
        imageParams.topMargin = dp(8); imageParams.bottomMargin = dp(10);
        root.addView(pageImage, imageParams);
        pageLabel = text("No document selected", 13, false);
        pageLabel.setGravity(Gravity.CENTER);
        root.addView(pageLabel, lp());
        controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        previous = button("Previous", false); next = button("Next", true);
        controls.addView(previous, new LinearLayout.LayoutParams(0, dp(48), 1f));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(0, dp(48), 1f);
        np.leftMargin = dp(10); controls.addView(next, np);
        root.addView(controls, top(10));
        previous.setEnabled(false); next.setEnabled(false);
        previous.setOnClickListener(v -> showPage(currentPage - 1));
        next.setOnClickListener(v -> showPage(currentPage + 1));
        setContentView(root);
        loadSavedFiles();
    }

    @Override protected void onResume() {
        super.onResume();
        loadSavedFiles();
    }

    private void pickPdf() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE); intent.setType("application/pdf");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, PICK_PDF);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_PDF || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        try {
            try { getContentResolver().takePersistableUriPermission(data.getData(), Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
            openPdf(data.getData(), "Selected PDF");
            loadSavedFiles();
        } catch (Exception error) {
            Toast.makeText(this, "Could not open PDF: " + error.getMessage(), Toast.LENGTH_LONG).show();
            closeDocument();
        }
    }

    private void openPdf(Uri uri, String name) throws Exception {
        closeDocument();
        descriptor = getContentResolver().openFileDescriptor(uri, "r");
        if (descriptor == null) throw new IllegalStateException("Could not open this PDF.");
        renderer = new PdfRenderer(descriptor);
        showPage(0);
        pageLabel.setContentDescription(name);
        setFullscreen(true);
    }

    private void openPhoto(Uri uri, String name) {
        closeDocument();
        try (java.io.InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) throw new IllegalStateException("Could not open this image.");
            Bitmap bitmap = BitmapFactory.decodeStream(input);
            if (bitmap == null) throw new IllegalStateException("This image could not be decoded.");
            pageImage.setImageBitmap(bitmap);
            pageLabel.setText(name);
            previous.setEnabled(false);
            next.setEnabled(false);
        } catch (Exception error) {
            Toast.makeText(this, "Could not open image: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void loadSavedFiles() {
        if (savedItems == null) return;
        savedItems.removeAllViews();
        List<SavedEntry> entries = new ArrayList<>();
        querySaved(entries, MediaStore.Files.getContentUri("external"),
                MediaStore.MediaColumns.MIME_TYPE + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?",
                new String[]{"application/pdf", Environment.DIRECTORY_DOCUMENTS + "/PageForge/%"}, false);
        querySaved(entries, MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Images.Media.MIME_TYPE + " LIKE ? AND " + MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?",
                new String[]{"image/%", Environment.DIRECTORY_PICTURES + "/PageForge/Captures/%"}, true);

        libraryStatus.setText(entries.isEmpty()
                ? "Captured PDFs and photos will appear here automatically."
                : entries.size() + " saved PDF(s) and photo(s). Tap one to open it.");
        for (SavedEntry entry : entries) addSavedItem(entry);
    }

    private void querySaved(List<SavedEntry> output, Uri collection, String selection,
                            String[] args, boolean image) {
        String[] projection = {MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME};
        try (Cursor cursor = getContentResolver().query(collection, projection, selection, args,
                MediaStore.MediaColumns.DATE_ADDED + " DESC")) {
            if (cursor == null) return;
            int id = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
            int name = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
            while (cursor.moveToNext()) {
                Uri uri = Uri.withAppendedPath(collection, Long.toString(cursor.getLong(id)));
                output.add(new SavedEntry(uri, cursor.getString(name), image));
            }
        } catch (Exception error) {
            libraryStatus.setText("Couldn't load saved files: " + error.getMessage());
        }
    }

    private void addSavedItem(SavedEntry entry) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(9), dp(12), dp(9));
        GradientDrawable background = new GradientDrawable();
        background.setColor(PageForgeStyle.surface(this));
        background.setCornerRadius(dp(13));
        background.setStroke(dp(1), PageForgeStyle.stroke(this));
        card.setBackground(background);
        TextView kind = text(entry.image ? "PHOTO" : "PDF", 10, true);
        kind.setTextColor(PageForgeStyle.mutedText(this));
        card.addView(kind);
        TextView name = text(entry.name, 12, true);
        name.setMaxWidth(dp(150));
        name.setMaxLines(2);
        LinearLayout.LayoutParams nameParams = lp();
        nameParams.topMargin = dp(4);
        card.addView(name, nameParams);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(dp(178), dp(76));
        cardParams.rightMargin = dp(8);
        savedItems.addView(card, cardParams);
        card.setOnClickListener(v -> {
            if (entry.image) openPhoto(entry.uri, entry.name);
            else {
                try { openPdf(entry.uri, entry.name); }
                catch (Exception error) {
                    Toast.makeText(this, "Could not open PDF: " + error.getMessage(), Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void setFullscreen(boolean enabled) {
        fullscreen=enabled;
        header.setVisibility(enabled?View.GONE:View.VISIBLE);
        pageLabel.setVisibility(enabled?View.GONE:View.VISIBLE);
        controls.setVisibility(enabled?View.GONE:View.VISIBLE);
        if(enabled) {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            pageImage.setBackgroundColor(Color.BLACK);
        } else {
            PageForgeStyle.applyBars(this);
            pageImage.setBackgroundColor(PageForgeStyle.surface(this));
        }
    }

    private void showPage(int index) {
        if (renderer == null || index < 0 || index >= renderer.getPageCount()) return;
        try (PdfRenderer.Page page = renderer.openPage(index)) {
            float scale = Math.min(2.2f, 1600f / page.getWidth());
            Bitmap bitmap = Bitmap.createBitmap(Math.max(1, (int)(page.getWidth()*scale)),
                    Math.max(1, (int)(page.getHeight()*scale)), Bitmap.Config.ARGB_8888);
            bitmap.eraseColor(Color.WHITE);
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
            pageImage.setImageBitmap(bitmap);
            currentPage = index;
            pageLabel.setText("Page " + (index + 1) + " of " + renderer.getPageCount());
            previous.setEnabled(index > 0);
            next.setEnabled(index < renderer.getPageCount() - 1);
        } catch (Exception error) { Toast.makeText(this, "Could not render this page.", Toast.LENGTH_SHORT).show(); }
    }

    private TextView text(String value, int size, boolean bold) {
        TextView view = new TextView(this); view.setText(value);
        view.setTextSize(PageForgeStyle.font(this, size));
        view.setTextColor(bold ? PageForgeStyle.primaryText(this) : PageForgeStyle.mutedText(this));
        view.setTypeface(PageForgeStyle.typeface(this, bold ? 1 : 0)); return view;
    }
    private Button button(String value, boolean primary) {
        Button b = new Button(this); b.setText(value); b.setAllCaps(false);
        b.setTextSize(PageForgeStyle.font(this, 14));
        b.setTextColor(primary ? Color.WHITE : PageForgeStyle.primaryText(this));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(primary ? 0xffe65b1f : PageForgeStyle.surface(this));
        bg.setCornerRadius(dp(14));
        if (!primary) bg.setStroke(dp(1), PageForgeStyle.stroke(this));
        b.setBackground(bg);
        return b;
    }
    private LinearLayout.LayoutParams lp() { return new LinearLayout.LayoutParams(-1, -2); }
    private LinearLayout.LayoutParams top(int value) { LinearLayout.LayoutParams p = lp(); p.topMargin = dp(value); return p; }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private void closeDocument() {
        if (renderer != null) { renderer.close(); renderer = null; }
        if (descriptor != null) { try { descriptor.close(); } catch (Exception ignored) {} descriptor = null; }
        if (pageImage != null) pageImage.setImageDrawable(null);
        if(fullscreen && header!=null) setFullscreen(false);
        if (pageLabel != null) pageLabel.setText("No document selected");
        if (previous != null) previous.setEnabled(false);
        if (next != null) next.setEnabled(false);
    }
    @Override protected void onDestroy() { closeDocument(); super.onDestroy(); }

    private static class SavedEntry {
        final Uri uri; final String name; final boolean image;
        SavedEntry(Uri uri, String name, boolean image) { this.uri=uri; this.name=name; this.image=image; }
    }
}
