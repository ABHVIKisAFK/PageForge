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

import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;

public class PhotoPreviewActivity extends Activity {
    public static final String EXTRA_FILE_PATH = "photo_file_path";
    public static final String EXTRA_FILE_PATHS = "photo_file_paths";
    public static final String EXTRA_POSITION = "photo_position";

    private String[] photoPaths;
    private int position;
    private File photoFile;
    private ImageView image;
    private TextView title;
    private Button previous;
    private Button next;
    private Bitmap displayedBitmap;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(PageForgeStyle.background(this));
        getWindow().setNavigationBarColor(PageForgeStyle.background(this));

        photoPaths = getIntent().getStringArrayExtra(EXTRA_FILE_PATHS);
        if (photoPaths == null || photoPaths.length == 0) {
            String singlePath = getIntent().getStringExtra(EXTRA_FILE_PATH);
            if (singlePath == null) { finish(); return; }
            photoPaths = new String[]{singlePath};
        }
        position = Math.max(0, Math.min(
                getIntent().getIntExtra(EXTRA_POSITION, 0), photoPaths.length - 1));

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
        if (newPosition < 0 || newPosition >= photoPaths.length) return;
        position = newPosition;
        photoFile = new File(photoPaths[position]);
        Bitmap nextBitmap = BitmapFactory.decodeFile(photoFile.getAbsolutePath());
        if (nextBitmap == null) {
            Toast.makeText(this, "This captured photo could not be opened.", Toast.LENGTH_LONG).show();
            return;
        }
        if (displayedBitmap != null && !displayedBitmap.isRecycled()) displayedBitmap.recycle();
        displayedBitmap = nextBitmap;
        image.setImageBitmap(displayedBitmap);
        title.setText((position + 1) + " / " + photoPaths.length);
        previous.setEnabled(position > 0);
        next.setEnabled(position < photoPaths.length - 1);
        previous.setAlpha(position > 0 ? 1f : 0.3f);
        next.setAlpha(position < photoPaths.length - 1 ? 1f : 0.3f);
    }

    private void saveToGallery() {
        if (photoFile == null || !photoFile.exists()) return;
        Uri uri = null;
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, photoFile.getName());
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            values.put(MediaStore.Images.Media.RELATIVE_PATH,
                    Environment.DIRECTORY_PICTURES + "/PageForge/Saved/");
            values.put(MediaStore.Images.Media.IS_PENDING, 1);
            uri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IllegalStateException("Gallery destination could not be created.");
            try (FileInputStream input = new FileInputStream(photoFile);
                 OutputStream output = getContentResolver().openOutputStream(uri, "w")) {
                if (output == null) throw new IllegalStateException("Gallery destination could not be opened.");
                byte[] buffer = new byte[32768];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                output.flush();
            }
            ContentValues ready = new ContentValues();
            ready.put(MediaStore.Images.Media.IS_PENDING, 0);
            getContentResolver().update(uri, ready, null, null);
            Toast.makeText(this, "Photo saved to your gallery.", Toast.LENGTH_SHORT).show();
        } catch (Exception error) {
            if (uri != null) getContentResolver().delete(uri, null, null);
            Toast.makeText(this, "Could not save photo: " + error.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onDestroy() {
        if (displayedBitmap != null && !displayedBitmap.isRecycled()) displayedBitmap.recycle();
        super.onDestroy();
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
