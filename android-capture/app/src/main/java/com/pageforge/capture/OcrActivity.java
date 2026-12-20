package com.pageforge.capture;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.util.Base64;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import androidx.exifinterface.media.ExifInterface;
import android.content.ContentValues;
import android.provider.MediaStore;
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
    private ProgressBar processingBar;
    private Button runButton, stopButton, askButton, pdfButton;
    private volatile boolean cancelRequested;
    private volatile Thread ocrThread;
    private volatile HttpURLConnection activeConnection;
    private Uri selected;
    private volatile boolean running; // OCR cancellation is handled by stopOcr().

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
        LinearLayout actionRow=new LinearLayout(this); actionRow.setOrientation(LinearLayout.HORIZONTAL);
        runButton=button("Extract text",true); actionRow.addView(runButton,new LinearLayout.LayoutParams(0,-2,1f));
        stopButton=button("Stop",false); stopButton.setEnabled(false);
        LinearLayout.LayoutParams stopParams=new LinearLayout.LayoutParams(-2,-2); stopParams.leftMargin=dp(8); actionRow.addView(stopButton,stopParams);
        root.addView(actionRow,withBottom(10));
        stopButton.setOnClickListener(v->stopOcr());
        processingBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        processingBar.setMax(100); processingBar.setProgress(0); processingBar.setIndeterminate(false);
        processingBar.setVisibility(View.GONE);
        if(android.os.Build.VERSION.SDK_INT>=21){
            processingBar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffe66725));
            processingBar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xffffe5d4));
        }
        root.addView(processingBar,withBottom(8));
        status=text("Supports PDFs and common image formats. Handwriting recognition varies with image quality and writing style.",12,0xff7e6c5e,false);
        root.addView(status,withBottom(12));
        ScrollView previewScroll=new ScrollView(this);
        LinearLayout preview=card();
        preview.addView(text("EXTRACTED TEXT",10,0xffe66725,true),wrap());
        result=text("Your extracted text will appear here.",13,0xff30251d,false);
        LinearLayout.LayoutParams rp=wrap();rp.topMargin=dp(10);preview.addView(result,rp);
        previewScroll.addView(preview);
        root.addView(previewScroll,new LinearLayout.LayoutParams(-1,0,1f));
        pdfButton=button("Reconstruct into PDF",true); pdfButton.setEnabled(false);
        LinearLayout.LayoutParams pp=wrap();pp.topMargin=dp(12);root.addView(pdfButton,pp);
        pdfButton.setOnClickListener(v->createReconstructedPdf());
        askButton=button("Ask AI about this document",true); askButton.setEnabled(false);
        LinearLayout.LayoutParams ap=wrap();ap.topMargin=dp(9);root.addView(askButton,ap);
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
            if(running) stopOcr();
            selected=data.getData();
            try { getContentResolver().takePersistableUriPermission(selected,Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(Exception ignored) {}
            String name=selected.getLastPathSegment();
            source.setText(name==null?"Document selected":name);
            result.setText("Your extracted text will appear here.");
            getSharedPreferences("pageforge",MODE_PRIVATE).edit().remove("last_ocr_text").apply();
            processingBar.setVisibility(View.GONE); processingBar.setIndeterminate(false); processingBar.setProgress(0);
            runButton.setText("Extract text");
            runButton.setEnabled(true);
            status.setText("New file selected. Ready to extract.");
            askButton.setEnabled(false);
            pdfButton.setEnabled(false);
        }
    }

    private void startOcr() {
        if(running)return;
        if(selected==null){Toast.makeText(this,"Choose a PDF or image first.",Toast.LENGTH_SHORT).show();return;}
        cancelRequested=false;
        processingBar.setVisibility(View.VISIBLE); processingBar.setIndeterminate(true); processingBar.setProgress(0);
        running=true;runButton.setEnabled(false);runButton.setText("Reading…");stopButton.setEnabled(true);askButton.setEnabled(false);pdfButton.setEnabled(false);
        status.setText("Preparing your page for Gemini Flash-Lite…");
        Uri input=selected;
        worker.execute(()->{
            ocrThread=Thread.currentThread();
            StringBuilder all=new StringBuilder();
            String modelUsed="gemini-3.5-flash-lite";
            try {
                String type=getContentResolver().getType(input);
                if("application/pdf".equals(type) || input.toString().toLowerCase().endsWith(".pdf")) {
                    try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(input,"r");
                        PdfRenderer pdf=fd==null?null:new PdfRenderer(fd)) {
                        if(pdf==null)throw new IllegalStateException("Android could not open this PDF.");
                        int count=Math.min(pdf.getPageCount(),500);
                        main.post(()->{processingBar.setIndeterminate(false);processingBar.setMax(count);processingBar.setProgress(0);});
                        for(int n=0;n<count;n++){
                            if(cancelRequested) throw new InterruptedException("OCR stopped.");
                            try(PdfRenderer.Page page=pdf.openPage(n)){
                                float scale=Math.min(3.0f,216f/72f);
                                Bitmap bitmap=Bitmap.createBitmap(Math.max(1,(int)(page.getWidth()*scale)),Math.max(1,(int)(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                                bitmap.eraseColor(Color.WHITE);
                                page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                                final int progress=n+1, total=count;
                                main.post(()->status.setText("Preparing page "+progress+" of "+total+" for Gemini Flash-Lite…"));
                                OcrResult aiResult;
                                try { aiResult=requestAiOcrWithRetry(bitmap); }
                                finally { bitmap.recycle(); }
                                if(cancelRequested) throw new InterruptedException("OCR stopped.");
                                String pageText=aiResult.text;
                                modelUsed=aiResult.model;
                                all.append("[Page ").append(n+1).append("]\n").append(pageText).append("\n\n");
                                final String partialText=all.toString().trim();
                                getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",partialText).apply();
                                final String modelLabel=modelUsed;
                                main.post(()->{processingBar.setProgress(progress);status.setText("Gemini "+modelLabel+": completed page "+progress+" of "+total+". Saved progress.");result.setText(partialText);pdfButton.setEnabled(true);});
                                
                            }
                        }
                        if(pdf.getPageCount()>500)all.append("\n[Only the first 500 pages were processed. Import the remaining pages separately.]");
                    }
                } else {
                    Bitmap bitmap;
                    int orientation=ExifInterface.ORIENTATION_NORMAL;
                    try(InputStream exifStream=getContentResolver().openInputStream(input)){
                        if(exifStream!=null) orientation=new ExifInterface(exifStream).getAttributeInt(
                            ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
                    } catch(Exception exifError){android.util.Log.w("PageForgeOCR","Could not read image orientation metadata.",exifError);}
                    try(InputStream in=getContentResolver().openInputStream(input)){bitmap=BitmapFactory.decodeStream(in);}
                    if(bitmap==null)throw new IllegalStateException("Could not decode the selected image.");
                    Matrix orientationMatrix=new Matrix();
                    boolean transform=true;
                    switch(orientation){
                        case ExifInterface.ORIENTATION_ROTATE_90: orientationMatrix.setRotate(90); break;
                        case ExifInterface.ORIENTATION_ROTATE_180: orientationMatrix.setRotate(180); break;
                        case ExifInterface.ORIENTATION_ROTATE_270: orientationMatrix.setRotate(270); break;
                        case ExifInterface.ORIENTATION_FLIP_HORIZONTAL: orientationMatrix.setScale(-1,1); break;
                        case ExifInterface.ORIENTATION_FLIP_VERTICAL: orientationMatrix.setScale(1,-1); break;
                        case ExifInterface.ORIENTATION_TRANSPOSE: orientationMatrix.setRotate(90); orientationMatrix.postScale(-1,1); break;
                        case ExifInterface.ORIENTATION_TRANSVERSE: orientationMatrix.setRotate(270); orientationMatrix.postScale(-1,1); break;
                        default: transform=false; break;
                    }
                    if(transform){
                        Bitmap oriented=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),orientationMatrix,true);
                        if(oriented!=bitmap){bitmap.recycle();bitmap=oriented;}
                    }
                    main.post(()->{processingBar.setIndeterminate(true);status.setText("Uploading image to Gemini Flash-Lite. Waiting for OCR…");});
                    OcrResult aiResult;
                    try { aiResult=requestAiOcrWithRetry(bitmap); }
                    finally { bitmap.recycle(); }
                    if(cancelRequested) throw new InterruptedException("OCR stopped.");
                    modelUsed=aiResult.model;
                    all.append("[Page 1]\n").append(aiResult.text);
                    getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",all.toString().trim()).apply();
                    main.post(()->{processingBar.setIndeterminate(false);processingBar.setProgress(1);processingBar.setMax(1);result.setText(all.toString().trim());});
                }
                final String finalModel=modelUsed;
                String extracted=all.toString().trim();
                if(extracted.isEmpty())throw new IllegalStateException("No readable text found. Try a clearer scan or image.");
                getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",extracted).apply();
                main.post(()->{if(cancelRequested)return;result.setText(extracted);status.setText("Done. Gemini "+finalModel+" returned "+extracted.length()+" characters. You can now reconstruct the text as a PDF.");processingBar.setIndeterminate(false);processingBar.setProgress(processingBar.getMax());runButton.setText("Extract again");runButton.setEnabled(true);stopButton.setEnabled(false);askButton.setEnabled(true);pdfButton.setEnabled(true);running=false;ocrThread=null;});
            } catch(Exception e) {
                main.post(()->{if(cancelRequested){status.setText("OCR stopped. Completed pages are kept. You can resume by pressing Extract again.");}else{status.setText("OCR failed: "+(e.getMessage()==null?"Unknown error":e.getMessage()));}processingBar.setIndeterminate(false);runButton.setText("Try again");runButton.setEnabled(true);stopButton.setEnabled(false);askButton.setEnabled(!getSharedPreferences("pageforge",MODE_PRIVATE).getString("last_ocr_text","").trim().isEmpty());pdfButton.setEnabled(!getSharedPreferences("pageforge",MODE_PRIVATE).getString("last_ocr_text","").trim().isEmpty());running=false;ocrThread=null;});
            }
        });
    }



    // Build the PDF directly in Downloads. Do not route this action to the
    // in-app PDF renderer or show a document-picker instead of creating it.
    private void createReconstructedPdf() {
        String extracted=getSharedPreferences("pageforge",MODE_PRIVATE).getString("last_ocr_text","");
        if(extracted.trim().isEmpty()){
            Toast.makeText(this,"Extract text first.",Toast.LENGTH_SHORT).show();
            return;
        }
        pdfButton.setEnabled(false);
        pdfButton.setText("Creating PDF…");
        status.setText("Reconstructing your OCR text into a formatted PDF…");
        worker.execute(()->{
            Uri destination=null;
            try {
                ContentValues values=new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME,"PageForge-Reconstructed-"+System.currentTimeMillis()+".pdf");
                values.put(MediaStore.MediaColumns.MIME_TYPE,"application/pdf");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/PageForge");
                values.put(MediaStore.MediaColumns.IS_PENDING,1);
                destination=getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
                if(destination==null) throw new IOException("Android could not create the PDF in Downloads.");
                ReconstructedPdf.write(this,destination,extracted);
                ContentValues ready=new ContentValues();
                ready.put(MediaStore.MediaColumns.IS_PENDING,0);
                getContentResolver().update(destination,ready,null,null);
                Uri completed=destination;
                main.post(()->{
                    pdfButton.setEnabled(true);
                    pdfButton.setText("Reconstruct into PDF");
                    status.setText("Beautiful reconstructed PDF saved in Downloads/PageForge.");
                    Toast.makeText(this,"PDF created in Downloads/PageForge.",Toast.LENGTH_LONG).show();
                    Intent open=new Intent(Intent.ACTION_VIEW);
                    open.setDataAndType(completed,"application/pdf");
                    open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    try {
                        startActivity(Intent.createChooser(open,"Open reconstructed PDF"));
                    } catch(android.content.ActivityNotFoundException noViewer) {
                        status.setText("PDF saved in Downloads/PageForge. Install or choose a PDF viewer to open it.");
                    }
                });
            } catch(Exception error) {
                if(destination!=null) {
                    try { getContentResolver().delete(destination,null,null); } catch(Exception ignored) {}
                }
                String message=error.getMessage()==null?"Unknown error":error.getMessage();
                main.post(()->{
                    pdfButton.setEnabled(true);
                    pdfButton.setText("Reconstruct into PDF");
                    status.setText("PDF export failed: "+message);
                    Toast.makeText(this,"PDF export failed: "+message,Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private static final class OcrResult {
        final String text;
        final String provider;
        final String model;
        OcrResult(String text,String provider,String model){this.text=text;this.provider=provider;this.model=model;}
    }

    // Never leave users waiting through a one-minute quota backoff.
    // Retry one fast empty/temporary response only; surface quota and timeout errors immediately.
    private OcrResult requestAiOcrWithRetry(Bitmap bitmap) throws Exception {
        try {
            return requestAiOcr(bitmap);
        } catch (Exception error) {
            String message = error.getMessage() == null ? "" : error.getMessage().toLowerCase(java.util.Locale.ROOT);
            boolean rateLimited = message.contains("429") || message.contains("rate limit")
                || message.contains("request limit") || message.contains("quota") || message.contains("retry after the limit");
            boolean timedOut = message.contains("timed out") || message.contains("timeout");
            boolean retryable = !timedOut && (rateLimited || message.contains("empty ocr result")
                || message.contains("empty server response") || message.contains("502")
                || message.contains("503") || message.contains("no ocr return"));
            if (!retryable) throw error;
            long waitMs=rateLimited?60000L:1200L;
            long deadline=android.os.SystemClock.elapsedRealtime()+waitMs;
            while(android.os.SystemClock.elapsedRealtime()<deadline){
                if(cancelRequested || Thread.currentThread().isInterrupted())
                    throw new IOException("OCR stopped while waiting to retry.");
                try { Thread.sleep(Math.min(250L,deadline-android.os.SystemClock.elapsedRealtime())); }
                catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException("OCR retry was interrupted.", interrupted);
                }
            }
            return requestAiOcr(bitmap);
        }
    }

    private OcrResult requestAiOcr(Bitmap bitmap) throws Exception {
        HttpURLConnection connection=null;
        try {
            Bitmap scaled=bitmap;
            int max=2600;
            if(bitmap.getWidth()>max||bitmap.getHeight()>max){
                float factor=Math.min(max/(float)bitmap.getWidth(),max/(float)bitmap.getHeight());
                scaled=Bitmap.createScaledBitmap(bitmap,Math.max(1,Math.round(bitmap.getWidth()*factor)),Math.max(1,Math.round(bitmap.getHeight()*factor)),true);
            }
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            int[] qualities={84,78,72,66};
            for(int quality:qualities){
                bytes.reset();
                scaled.compress(Bitmap.CompressFormat.JPEG,quality,bytes);
                if(bytes.size()<=2100000)break;
            }
            if(scaled!=bitmap)scaled.recycle();
            if(bytes.size()>2100000)throw new IOException("This page image is too large for cloud OCR. Try a lower-resolution scan.");
            String encoded=Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
            JSONObject body=new JSONObject();body.put("image","data:image/jpeg;base64,"+encoded);body.put("mimeType","image/jpeg");
            if(cancelRequested) throw new IOException("OCR stopped.");
            connection=(HttpURLConnection)new URL(PageForgeApi.OCR_URL).openConnection();
            activeConnection=connection;
            connection.setRequestMethod("POST");connection.setConnectTimeout(15000);connection.setReadTimeout(55000);connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
            try(OutputStream out=connection.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            int code=connection.getResponseCode();InputStream stream=code>=200&&code<300?connection.getInputStream():connection.getErrorStream();
            if(stream==null)throw new IOException("Gemini OCR returned an empty server response.");
            StringBuilder raw=new StringBuilder();try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null)raw.append(line);}
            if(code<200||code>=300){android.util.Log.w("PageForgeOCR","Gemini OCR failed ("+code+"): "+raw);String message;try{message=new JSONObject(raw.toString()).optString("error","Gemini OCR failed (HTTP "+code+").");}catch(Exception ignored){message="PageForge OCR endpoint returned a non-JSON response (HTTP "+code+"). Check the deployment URL and protection settings.";}throw new IOException("HTTP "+code+": "+message);}
            JSONObject response=new JSONObject(raw.toString());
            String text=response.optString("text",null);
            if(text==null||text.trim().isEmpty())throw new IOException("Gemini returned an empty OCR result.");
            return new OcrResult(text,response.optString("provider","gemini"),response.optString("model","gemini-3.5-flash-lite"));
        } catch(Exception error){android.util.Log.w("PageForgeOCR","Gemini OCR failed.",error);throw error;}
        finally{if(connection!=null)connection.disconnect();if(activeConnection==connection)activeConnection=null;}
    }

    private void stopOcr() {
        if(!running) return;
        cancelRequested=true;
        HttpURLConnection connection=activeConnection;
        if(connection!=null) connection.disconnect();
        Thread thread=ocrThread;
        if(thread!=null) thread.interrupt();
        stopButton.setEnabled(false);
        runButton.setText("Stopping…");
        status.setText("Stopping OCR. Any pages already processed will be kept.");
        processingBar.setIndeterminate(false);
    }

    @Override protected void onDestroy(){cancelRequested=true;HttpURLConnection connection=activeConnection;if(connection!=null)connection.disconnect();Thread thread=ocrThread;if(thread!=null)thread.interrupt();super.onDestroy();worker.shutdownNow();}
    private Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(PageForgeStyle.font(this,14));b.setTextColor(primary?Color.WHITE:0xffb14d1d);b.setBackground(round(primary?0xffe65b1f:0xffffead9,dp(15)));return b;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(PageForgeStyle.font(this,size));t.setTextColor(color==0xff30251d?PageForgeStyle.primaryText(this):color==0xff7e6c5e?PageForgeStyle.mutedText(this):color);t.setTypeface(PageForgeStyle.typeface(this,bold?1:0));t.setLineSpacing(dp(3),1f);return t;}
    private LinearLayout card(){LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(16),dp(16),dp(16),dp(16));c.setBackground(round(PageForgeStyle.surface(this),dp(18)));return c;}
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);d.setStroke(dp(1),PageForgeStyle.stroke(this));return d;}
    private LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(-1,-2);}
    private LinearLayout.LayoutParams withBottom(int n){LinearLayout.LayoutParams p=wrap();p.bottomMargin=dp(n);return p;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
}