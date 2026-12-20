package com.pageforge.capture;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.graphics.pdf.PdfRenderer;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;

public class OcrActivity extends Activity {
    private static final int PICK_DOCUMENT = 7301;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextView source, result, status;
    private ProgressBar progressBar;
    private Button runButton, askButton;
    private Uri selected;
    private volatile boolean running;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(20),dp(18),dp(18));
        root.setBackgroundColor(PageForgeStyle.background(this));
        TextView eyebrow = text("PAGEFORGE  /  OCR",11,0xffe66725,true);
        root.addView(eyebrow);
        TextView title = text("Turn pages into text.",28,0xff30251d,true);
        LinearLayout.LayoutParams tp=wrap(); tp.topMargin=dp(8); root.addView(title,tp);
        TextView intro=text("Import a PDF or image. Gemini 3.5 Flash-Lite cloud OCR reads handwriting, equations and scanned pages, with page labels preserved for the AI Reader.",14,0xff7e6c5e,false);
        LinearLayout.LayoutParams ip=wrap(); ip.topMargin=dp(7); ip.bottomMargin=dp(16); root.addView(intro,ip);
        LinearLayout sourceCard=card();
        source=text("No document selected.",13,0xff7e6c5e,false);
        Button choose=button("Choose PDF or image",false);
        sourceCard.addView(choose,wrap()); LinearLayout.LayoutParams sp=wrap();sp.topMargin=dp(9);sourceCard.addView(source,sp);
        choose.setOnClickListener(v->pick());
        root.addView(sourceCard,withBottom(12));
        runButton=button("Extract text",true); root.addView(runButton,withBottom(10));
        status=text("Supports PDFs and common image formats. Handwriting recognition varies with image quality and writing style.",12,0xff7e6c5e,false);
        root.addView(status,withBottom(6));
        progressBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgress(0);
        progressBar.setIndeterminate(false);
        progressBar.setProgressTintList(ColorStateList.valueOf(0xffe66725));
        progressBar.setProgressBackgroundTintList(ColorStateList.valueOf(0xffffe5d6));
        progressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressParams=wrap();
        progressParams.height=dp(7);
        progressParams.bottomMargin=dp(12);
        root.addView(progressBar,progressParams);
        ScrollView previewScroll=new ScrollView(this);
        LinearLayout preview=card();
        preview.addView(text("EXTRACTED TEXT",10,0xffe66725,true),wrap());
        result=text("Your extracted text will appear here.",13,0xff30251d,false);
        LinearLayout.LayoutParams rp=wrap();rp.topMargin=dp(10);preview.addView(result,rp);
        previewScroll.addView(preview);
        root.addView(previewScroll,new LinearLayout.LayoutParams(-1,0,1f));
        askButton=button("Ask AI about this document",true); askButton.setEnabled(false);
        LinearLayout.LayoutParams ap=wrap();ap.topMargin=dp(12);root.addView(askButton,ap);
        askButton.setOnClickListener(v->startActivity(new Intent(this,AiReaderActivity.class)));
        runButton.setOnClickListener(v->startOcr());
        setContentView(root);
    }

    private void pick() {
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/pdf","image/*"});
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i,PICK_DOCUMENT);
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==PICK_DOCUMENT && resultCode==RESULT_OK && data!=null && data.getData()!=null) {
            selected=data.getData();
            try { getContentResolver().takePersistableUriPermission(selected,Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(Exception ignored) {}
            String name=selected.getLastPathSegment();
            source.setText(name==null?"Document selected":name);
            status.setText("Ready. Gemini 3.5 Flash-Lite will process every page in the cloud.");
            askButton.setEnabled(false);
        }
    }

    private void startOcr() {
        if(running)return;
        if(selected==null){Toast.makeText(this,"Choose a PDF or image first.",Toast.LENGTH_SHORT).show();return;}
        running=true;runButton.setEnabled(false);runButton.setText("Reading…");askButton.setEnabled(false);
        progressBar.setVisibility(View.VISIBLE);progressBar.setProgress(2);
        status.setText("Sending pages to Gemini 3.5 Flash-Lite. Requests are paced to respect the free-tier rate limit.");
        Uri input=selected;
        worker.execute(()->{
            StringBuilder all=new StringBuilder();
            String modelUsed="gemini-3.5-flash-lite";
            try {
                String type=getContentResolver().getType(input);
                if("application/pdf".equals(type) || input.toString().toLowerCase().endsWith(".pdf")) {
                    try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(input,"r");
                        PdfRenderer pdf=fd==null?null:new PdfRenderer(fd)) {
                        if(pdf==null)throw new IllegalStateException("Android could not open this PDF.");
                        int count=Math.min(pdf.getPageCount(),500);
                        main.post(()->{progressBar.setProgress(4);status.setText("Book opened. Preparing "+count+" pages…");});
                        for(int n=0;n<count;n++){
                            try(PdfRenderer.Page page=pdf.openPage(n)){
                                float scale=Math.min(3.0f,216f/72f);
                                Bitmap bitmap=Bitmap.createBitmap(Math.max(1,(int)(page.getWidth()*scale)),Math.max(1,(int)(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                                bitmap.eraseColor(Color.WHITE);
                                page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                                final int pageStarting=n;
                                main.post(()->{progressBar.setProgress(5+(int)(pageStarting*90f/count));status.setText("Sending page "+(pageStarting+1)+" of "+count+" to Gemini…");});
                                OcrResult aiResult;
                                try { aiResult=requestAiOcrWithRetry(bitmap); }
                                finally { bitmap.recycle(); }
                                String pageText=aiResult.text;
                                modelUsed=aiResult.model;
                                all.append("[Page ").append(n+1).append("]\n").append(pageText).append("\n\n");
                                final int progress=n+1, total=count;
                                final int percent=5+(int)(progress*90f/total);
                                final String modelLabel=modelUsed;
                                main.post(()->{progressBar.setProgress(percent);status.setText("Gemini "+modelLabel+": completed page "+progress+" of "+total+".");});
                                if(n+1<count)Thread.sleep(4100L);
                            }
                        }
                        if(pdf.getPageCount()>500)all.append("\n[Only the first 500 pages were processed. Import the remaining pages separately.]");
                    }
                } else {
                    Bitmap bitmap=decodeCameraImage(input);
                    if(bitmap==null)throw new IllegalStateException("Could not decode the selected image.");
                    main.post(()->{progressBar.setProgress(15);status.setText("Camera image loaded. Preparing the page…");});
                    OcrResult aiResult;
                    try {
                        main.post(()->{progressBar.setProgress(30);status.setText("Sending camera page to Gemini OCR…");});
                        aiResult=requestAiOcrWithRetry(bitmap);
                    } finally { bitmap.recycle(); }
                    modelUsed=aiResult.model;
                    all.append("[Page 1]\n").append(aiResult.text);
                    main.post(()->progressBar.setProgress(95));
                }
                final String finalModel=modelUsed;
                String extracted=all.toString().trim();
                if(extracted.isEmpty())throw new IllegalStateException("No readable text found. Try a clearer scan or image.");
                getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",extracted).apply();
                main.post(()->{progressBar.setProgress(100);result.setText(extracted);status.setText("Extraction complete using Gemini "+finalModel+". Text saved locally for the AI Reader.");runButton.setText("Extract again");runButton.setEnabled(true);askButton.setEnabled(true);running=false;});
            } catch(Exception e) {
                main.post(()->{status.setText("OCR failed: "+(e.getMessage()==null?"Unknown error":e.getMessage()));runButton.setText("Try again");runButton.setEnabled(true);running=false;});
            }
        });
    }


    // Decode large phone-camera photos near the OCR upload size to avoid allocating
    // a full 12–50 MP bitmap only to shrink it again before sending to Gemini.
    private Bitmap decodeCameraImage(Uri uri) throws Exception {
        BitmapFactory.Options bounds=new BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        try(InputStream in=getContentResolver().openInputStream(uri)){
            if(in==null)return null;
            BitmapFactory.decodeStream(in,null,bounds);
        }
        if(bounds.outWidth<=0||bounds.outHeight<=0)return null;
        int longest=Math.max(bounds.outWidth,bounds.outHeight);
        int sample=1;
        while(longest/sample>2800)sample*=2;
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inSampleSize=sample;
        options.inPreferredConfig=Bitmap.Config.ARGB_8888;
        try(InputStream in=getContentResolver().openInputStream(uri)){
            return in==null?null:BitmapFactory.decodeStream(in,null,options);
        }
    }

    private static final class OcrResult {
        final String text;
        final String provider;
        final String model;
        OcrResult(String text,String provider,String model){this.text=text;this.provider=provider;this.model=model;}
    }

    // Retry transient Gemini/API failures without changing the OCR provider or image pipeline.
    // The PDF loop remains capped at 500 pages; retries only repeat the current page.
    private OcrResult requestAiOcrWithRetry(Bitmap bitmap) throws Exception {
        Exception lastError = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try {
                return requestAiOcr(bitmap);
            } catch (Exception error) {
                lastError = error;
                String message = error.getMessage() == null ? "" : error.getMessage().toLowerCase(java.util.Locale.ROOT);
                boolean rateLimited = message.contains("429") || message.contains("rate limit")
                    || message.contains("quota") || message.contains("retry after the limit");
                boolean transientFailure = rateLimited || message.contains("timed out")
                    || message.contains("empty ocr result") || message.contains("empty server response")
                    || message.contains("could not reach") || message.contains("502")
                    || message.contains("503") || message.contains("no ocr return");
                if (!transientFailure || attempt == 3) throw error;
                long waitMs = rateLimited ? 60_000L : 5_000L * attempt;
                try {
                    Thread.sleep(waitMs);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException("OCR retry was interrupted.", interrupted);
                }
            }
        }
        throw lastError == null ? new IOException("OCR request failed.") : lastError;
    }

    private OcrResult requestAiOcr(Bitmap bitmap) throws Exception {
        HttpURLConnection connection=null;
        try {
            Bitmap scaled=bitmap;
            int max=2400;
            if(bitmap.getWidth()>max||bitmap.getHeight()>max){
                float factor=Math.min(max/(float)bitmap.getWidth(),max/(float)bitmap.getHeight());
                scaled=Bitmap.createScaledBitmap(bitmap,Math.max(1,Math.round(bitmap.getWidth()*factor)),Math.max(1,Math.round(bitmap.getHeight()*factor)),true);
            }
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            int[] qualities={82,76,68,60};
            for(int quality:qualities){
                bytes.reset();
                scaled.compress(Bitmap.CompressFormat.JPEG,quality,bytes);
                if(bytes.size()<=2700000)break;
            }
            if(scaled!=bitmap)scaled.recycle();
            if(bytes.size()>2700000)throw new IOException("This page image is too large for cloud OCR. Try a lower-resolution scan.");
            String encoded=Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
            JSONObject body=new JSONObject();body.put("image","data:image/jpeg;base64,"+encoded);body.put("mimeType","image/jpeg");
            connection=(HttpURLConnection)new URL(PageForgeApi.OCR_URL).openConnection();
            connection.setRequestMethod("POST");connection.setConnectTimeout(20000);connection.setReadTimeout(65000);connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
            try(OutputStream out=connection.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            int code=connection.getResponseCode();InputStream stream=code>=200&&code<300?connection.getInputStream():connection.getErrorStream();
            if(stream==null)throw new IOException("Gemini OCR returned an empty server response.");
            StringBuilder raw=new StringBuilder();try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null)raw.append(line);}
            if(code<200||code>=300){android.util.Log.w("PageForgeOCR","Gemini OCR failed ("+code+"): "+raw);String message;try{message=new JSONObject(raw.toString()).optString("error","Gemini OCR failed (HTTP "+code+").");}catch(Exception ignored){message="PageForge OCR endpoint returned a non-JSON response (HTTP "+code+"). Check the deployment URL and protection settings.";}throw new IOException(message);}
            JSONObject response=new JSONObject(raw.toString());
            String text=response.optString("text",null);
            if(text==null||text.trim().isEmpty())throw new IOException("Gemini returned an empty OCR result.");
            return new OcrResult(text,response.optString("provider","gemini"),response.optString("model","gemini-3.5-flash-lite"));
        } catch(Exception error){android.util.Log.w("PageForgeOCR","Gemini OCR failed.",error);throw error;}
        finally{if(connection!=null)connection.disconnect();}
    }

    @Override protected void onDestroy(){super.onDestroy();worker.shutdownNow();}
    private Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(PageForgeStyle.font(this,14));b.setTextColor(primary?Color.WHITE:0xffb14d1d);b.setBackground(round(primary?0xffe65b1f:0xffffead9,dp(15)));return b;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(PageForgeStyle.font(this,size));t.setTextColor(color==0xff30251d?PageForgeStyle.primaryText(this):color==0xff7e6c5e?PageForgeStyle.mutedText(this):color);t.setTypeface(PageForgeStyle.typeface(this,bold?1:0));t.setLineSpacing(dp(3),1f);return t;}
    private LinearLayout card(){LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(16),dp(16),dp(16),dp(16));c.setBackground(round(PageForgeStyle.surface(this),dp(18)));return c;}
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);d.setStroke(dp(1),PageForgeStyle.stroke(this));return d;}
    private LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(-1,-2);}
    private LinearLayout.LayoutParams withBottom(int n){LinearLayout.LayoutParams p=wrap();p.bottomMargin=dp(n);return p;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
}