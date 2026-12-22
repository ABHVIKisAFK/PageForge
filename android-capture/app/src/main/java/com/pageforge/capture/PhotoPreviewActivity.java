package com.pageforge.capture;

import android.app.Activity;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.io.OutputStream;

public class PhotoPreviewActivity extends Activity {
    public static final String EXTRA_FILE_PATH = "photo_file_path";
    public static final String EXTRA_FILE_PATHS = "photo_file_paths";
    public static final String EXTRA_POSITION = "photo_position";
    public static final String EXTRA_PHOTO_URIS = "photo_uris";

    private String[] photoUris;
    private int position;
    private Uri currentUri;
    private ImageView image;
    private TextView title;
    private Button previous;
    private Button next;
    private Bitmap displayedBitmap;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(PageForgeStyle.background(this));
        getWindow().setNavigationBarColor(PageForgeStyle.background(this));

        photoUris = getIntent().getStringArrayExtra(EXTRA_PHOTO_URIS);
        if (photoUris == null || photoUris.length == 0) {
            String[] paths = getIntent().getStringArrayExtra(EXTRA_FILE_PATHS);
            if (paths == null || paths.length == 0) {
                String path = getIntent().getStringExtra(EXTRA_FILE_PATH);
                if (path == null) { finish(); return; }
                paths = new String[]{path};
            }
            photoUris = new String[paths.length];
            for (int i = 0; i < paths.length; i++) photoUris[i] = Uri.fromFile(new java.io.File(paths[i])).toString();
        }
        position = Math.max(0, Math.min(getIntent().getIntExtra(EXTRA_POSITION, 0), photoUris.length - 1));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(12), dp(12), dp(12));
        root.setBackgroundColor(PageForgeStyle.background(this));

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        previous = arrowButton("‹");
        toolbar.addView(previous, new LinearLayout.LayoutParams(dp(48), dp(48)));
        title = new TextView(this);
        title.setText("Captured photo");
        title.setTextSize(17);
        title.setTextColor(PageForgeStyle.primaryText(this));
        title.setTypeface(PageForgeStyle.typeface(this, Typeface.BOLD));
        title.setGravity(Gravity.CENTER);
        toolbar.addView(title, new LinearLayout.LayoutParams(0, dp(48), 1f));
        next = arrowButton("›");
        toolbar.addView(next, new LinearLayout.LayoutParams(dp(48), dp(48)));
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(52)));

        image = new ImageView(this);
        image.setAdjustViewBounds(false);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(image, new LinearLayout.LayoutParams(-1, 0, 1f));

        Button save = new Button(this);
        save.setText("Save photo to Gallery");
        save.setAllCaps(false);
        root.addView(save, new LinearLayout.LayoutParams(-1, dp(52)));

        setContentView(root);
        PageForgeMotion.apply(root);
        previous.setOnClickListener(v -> showPhoto(position - 1));
        next.setOnClickListener(v -> showPhoto(position + 1));
        save.setOnClickListener(v -> saveToGallery());
        showPhoto(position);
    }

    private Button arrowButton(String value) {
        Button button = new Button(this);
        button.setText(value);
        button.setTextSize(27);
        button.setAllCaps(false);
        button.setTextColor(PageForgeStyle.primaryText(this));
        button.setBackgroundColor(Color.TRANSPARENT);
        button.setPadding(0, 0, 0, 0);
        return button;
    }

    private void showPhoto(int newPosition) {
        if (newPosition < 0 || newPosition >= photoUris.length) return;
        Uri uri = Uri.parse(photoUris[newPosition]);
        Bitmap bitmap = null;
        try (InputStream boundsStream = openInput(uri)) {
            if (boundsStream != null) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeStream(boundsStream, null, bounds);
                int maxDimension = Math.max(bounds.outWidth, bounds.outHeight);
                int sample = 1;
                while (maxDimension / sample > 2400) sample *= 2;
                try (InputStream imageStream = openInput(uri)) {
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inSampleSize = sample;
                    options.inPreferredConfig = Bitmap.Config.RGB_565;
                    bitmap = imageStream == null ? null : BitmapFactory.decodeStream(imageStream, null, options);
                }
            }
        } catch (Exception error) {
            Toast.makeText(this, "This photo could not be opened: " + error.getMessage(), Toast.LENGTH_LONG).show();
            return;
        }
        if (bitmap == null) {
            Toast.makeText(this, "This photo could not be opened.", Toast.LENGTH_LONG).show();
            return;
        }
        if (displayedBitmap != null && !displayedBitmap.isRecycled()) displayedBitmap.recycle();
        displayedBitmap = bitmap;
        currentUri = uri;
        position = newPosition;
        image.setImageBitmap(displayedBitmap);
        title.setText((position + 1) + " / " + photoUris.length);
        previous.setEnabled(position > 0);
        next.setEnabled(position < photoUris.length - 1);
        previous.setAlpha(position > 0 ? 1f : 0.3f);
        next.setAlpha(position < photoUris.length - 1 ? 1f : 0.3f);
    }

    private InputStream openInput(Uri uri) throws Exception {
        if ("file".equalsIgnoreCase(uri.getScheme())) return new java.io.FileInputStream(new java.io.File(uri.getPath()));
        return getContentResolver().openInputStream(uri);
    }

    private void saveToGallery() {
        if (currentUri == null) return;
        Uri outputUri = null;
        try {
            ContentValues values = new ContentValues();
            String mime = getContentResolver().getType(currentUri);
            if (mime == null || !mime.startsWith("image/")) mime = "image/png";
            String extension = "image/jpeg".equals(mime) ? ".jpg" : "image/webp".equals(mime) ? ".webp" : ".png";
            values.put(MediaStore.Images.Media.DISPLAY_NAME, "PageForge_" + System.currentTimeMillis() + extension);
            values.put(MediaStore.Images.Media.MIME_TYPE, mime);
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/PageForge/Saved/");
            values.put(MediaStore.Images.Media.IS_PENDING, 1);
            outputUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (outputUri == null) throw new IllegalStateException("Gallery destination could not be created.");
            try (InputStream input = openInput(currentUri);
                 OutputStream output = getContentResolver().openOutputStream(outputUri, "w")) {
                if (input == null || output == null) throw new IllegalStateException("Photo stream could not be opened.");
                byte[] buffer = new byte[32768];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                output.flush();
            }
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.Images.Media.IS_PENDING, 0);
            getContentResolver().update(outputUri, ready, null, null);
            Toast.makeText(this, "Photo saved to your gallery.", Toast.LENGTH_SHORT).show();
        } catch (Exception error) {
            if (outputUri != null) getContentResolver().delete(outputUri, null, null);
            Toast.makeText(this, "Could not save photo: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onDestroy() {
        if (displayedBitmap != null && !displayedBitmap.isRecycled()) displayedBitmap.recycle();
        super.onDestroy();
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
