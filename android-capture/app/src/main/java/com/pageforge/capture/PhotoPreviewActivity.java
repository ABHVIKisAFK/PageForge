package com.pageforge.capture;

import android.app.Activity;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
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
    public static final String EXTRA_FILE_PATH="photo_file_path";
    private File photoFile;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(PageForgeStyle.background(this));
        getWindow().setNavigationBarColor(PageForgeStyle.background(this));
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16),dp(16),dp(16),dp(16));
        root.setBackgroundColor(PageForgeStyle.background(this));
        TextView title=new TextView(this);
        title.setText("Captured photo");
        title.setTextSize(20);
        title.setTextColor(PageForgeStyle.primaryText(this));
        title.setTypeface(PageForgeStyle.typeface(this,android.graphics.Typeface.BOLD));
        root.addView(title,new LinearLayout.LayoutParams(-1,dp(48)));
        ImageView image=new ImageView(this);
        image.setAdjustViewBounds(true);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(image,new LinearLayout.LayoutParams(-1,0,1f));
        Button save=new Button(this);
        save.setText("Save photo to Gallery");
        save.setAllCaps(false);
        root.addView(save,new LinearLayout.LayoutParams(-1,dp(52)));
        setContentView(root);

        String path=getIntent().getStringExtra(EXTRA_FILE_PATH);
        if(path==null) { finish(); return; }
        photoFile=new File(path);
        Bitmap bitmap=BitmapFactory.decodeFile(path);
        if(bitmap==null) {
            Toast.makeText(this,"This captured photo could not be opened.",Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        image.setImageBitmap(bitmap);
        save.setOnClickListener(v->saveToGallery());
    }

    private void saveToGallery() {
        if(photoFile==null || !photoFile.exists()) return;
        Uri uri=null;
        try {
            ContentValues values=new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME,photoFile.getName());
            values.put(MediaStore.Images.Media.MIME_TYPE,"image/png");
            values.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/PageForge/Saved/");
            values.put(MediaStore.Images.Media.IS_PENDING,1);
            uri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
            if(uri==null) throw new IllegalStateException("Gallery destination could not be created.");
            try(FileInputStream input=new FileInputStream(photoFile);
                OutputStream output=getContentResolver().openOutputStream(uri,"w")) {
                if(output==null) throw new IllegalStateException("Gallery destination could not be opened.");
                byte[] buffer=new byte[32768]; int count;
                while((count=input.read(buffer))!=-1) output.write(buffer,0,count);
                output.flush();
            }
            ContentValues ready=new ContentValues();
            ready.put(MediaStore.Images.Media.IS_PENDING,0);
            getContentResolver().update(uri,ready,null,null);
            Toast.makeText(this,"Photo saved to your gallery.",Toast.LENGTH_SHORT).show();
        } catch(Exception error) {
            if(uri!=null) getContentResolver().delete(uri,null,null);
            Toast.makeText(this,"Could not save photo: "+error.getMessage(),Toast.LENGTH_LONG).show();
        }
    }

    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
}
