package com.pageforge.capture;

import android.app.Activity;
import android.content.Intent;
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
import android.widget.ProgressBar;
import android.widget.LinearLayout;
import android.widget.ScrollView;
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
    private final Runnable statePoll = new Runnable() {
        @Override public void run() {
            if (isFinishing()) return;
            android.content.SharedPreferences p = getSharedPreferences("pageforge", MODE_PRIVATE);
            String saved = p.getString("last_ocr_text", "");
            if (!saved.trim().isEmpty() && result != null && !saved.equals(result.getText().toString())) result.setText(saved);
            if (p.getBoolean("ocr_background_running", false)) {
                running = true;
                int current = p.getInt("ocr_current_page", 1), total = Math.max(1, p.getInt("ocr_total_pages", 1));
                progressBar.setProgress(Math.max(0, Math.min(100, Math.round((current - 1) * 100f / total))));
                status.setText(p.getString("ocr_status", "OCR is processing in the background…"));
                runButton.setEnabled(false); runButton.setText("Reading in background…"); stopButton.setEnabled(true);
                main.postDelayed(this, 900);
            } else {
                boolean wasRunning = running;
                running = false;
                boolean complete = p.getBoolean("ocr_complete", false);
                boolean interrupted = p.getBoolean("ocr_interrupted", false);
                runButton.setEnabled(true);
                runButton.setText(complete ? "Extract again" : "Continue extraction");
                stopButton.setEnabled(false);
                askButton.setEnabled(!saved.trim().isEmpty());
                if (wasRunning || complete || interrupted || p.getBoolean("ocr_job_started", false)) {
                    status.setText(p.getString("ocr_status", complete ? "Extraction complete." : "OCR is no longer running."));
                }
                if (complete) progressBar.setProgress(100);
            }
        }
    };
    private TextView source, result, status;
    private Button runButton, askButton, stopButton, reconstructButton;
    private ProgressBar progressBar;
    private static volatile boolean stopRequested;
    private static volatile HttpURLConnection activeConnection;
    private static volatile Thread workerThread;
    private Uri selected;
    private static volatile boolean running;
    private static volatile long lastPrimaryOcrRequestAt;
    private static volatile int batchCurrentPage = 1;
    private static volatile int batchTotalPages = 1;
    private static volatile boolean batchOcrDisabled;
    private static final long PRIMARY_OCR_MIN_INTERVAL_MS = 6_100L;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(20),dp(18),dp(18));
        root.setBackgroundColor(PageForgeStyle.background(this));
        TextView brand=text("PageForge",26,PageForgeStyle.primaryText(this),true);
        brand.setGravity(android.view.Gravity.CENTER);
        root.addView(brand,withBottom(14));
        TextView eyebrow = text("OCR",11,0xffe66725,true);
        root.addView(eyebrow);
        TextView title = text("Turn pages into text.",28,0xff30251d,true);
        LinearLayout.LayoutParams tp=wrap(); tp.topMargin=dp(8); root.addView(title,tp);
        TextView intro=text("Import a PDF or image. PageForge cloud OCR reads scanned pages and handwriting, preserves page labels and saves progress as it works.",14,0xff7e6c5e,false);
        LinearLayout.LayoutParams ip=wrap(); ip.topMargin=dp(7); ip.bottomMargin=dp(16); root.addView(intro,ip);
        LinearLayout sourceCard=card();
        source=text("No document selected.",13,0xff7e6c5e,false);
        String restoredUri=getSharedPreferences("pageforge",MODE_PRIVATE).getString("ocr_source_uri","");
        if(!restoredUri.isEmpty()) {
            try { selected=Uri.parse(restoredUri); source.setText(selected.getLastPathSegment()==null?"Previously selected document":selected.getLastPathSegment()); }
            catch(Exception ignored) { selected=null; }
        }
        Button choose=button("Choose PDF or image",false);
        sourceCard.addView(choose,wrap()); LinearLayout.LayoutParams sp=wrap();sp.topMargin=dp(9);sourceCard.addView(source,sp);
        choose.setOnClickListener(v->pick());
        root.addView(sourceCard,withBottom(12));
        runButton=button("Extract text",true); root.addView(runButton,withBottom(8));
        progressBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100); progressBar.setProgress(0);
        if(android.os.Build.VERSION.SDK_INT>=21) progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(0xffe66725));
        root.addView(progressBar,withBottom(8));
        LinearLayout actionRow=new LinearLayout(this); actionRow.setOrientation(LinearLayout.HORIZONTAL);
        stopButton=button("Stop",false); stopButton.setEnabled(false);
        reconstructButton=button("Reconstruct PDF",false);
        actionRow.addView(stopButton,new LinearLayout.LayoutParams(0,dp(48),1f));
        LinearLayout.LayoutParams rebuildParams=new LinearLayout.LayoutParams(0,dp(48),1f); rebuildParams.leftMargin=dp(8); actionRow.addView(reconstructButton,rebuildParams);
        root.addView(actionRow,withBottom(10));
        stopButton.setOnClickListener(v->stopOcr());
        reconstructButton.setOnClickListener(v->startActivity(new Intent(this,TextPdfReconstructionActivity.class)));
        status=text("Supports PDFs and common image formats. Handwriting recognition varies with image quality and writing style.",12,0xff7e6c5e,false);
        root.addView(status,withBottom(12));
        ScrollView previewScroll=new ScrollView(this);
        LinearLayout preview=card();
        preview.addView(text("EXTRACTED TEXT",10,0xffe66725,true),wrap());
        result=text("Your extracted text will appear here.",13,0xff30251d,false);
        String previous=getSharedPreferences("pageforge",MODE_PRIVATE).getString("last_ocr_text","");
        if(!previous.trim().isEmpty()) result.setText(previous);
        LinearLayout.LayoutParams rp=wrap();rp.topMargin=dp(10);preview.addView(result,rp);
        previewScroll.addView(preview);
        root.addView(previewScroll,new LinearLayout.LayoutParams(-1,0,1f));
        askButton=button("Ask AI about this document",true); askButton.setEnabled(false);
        LinearLayout.LayoutParams ap=wrap();ap.topMargin=dp(12);root.addView(askButton,ap);
        askButton.setOnClickListener(v->startActivity(new Intent(this,AiReaderActivity.class)));
        runButton.setOnClickListener(v->startOcr());
        if(!previous.trim().isEmpty()) askButton.setEnabled(true);
        setContentView(root);
        PageForgeMotion.apply(root);
        restoreBackgroundJobState();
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
            android.content.SharedPreferences prefs=getSharedPreferences("pageforge",MODE_PRIVATE);
            String oldUri=prefs.getString("ocr_source_uri","");
            if(!selected.toString().equals(oldUri)) {
                prefs.edit().putString("ocr_source_uri",selected.toString()).putString("last_ocr_text","")
                     .putInt("ocr_next_page",1).putBoolean("ocr_complete",false).putBoolean("ocr_job_started",false).putString("ocr_status","").apply();
                result.setText("Your extracted text will appear here.");
            }
            status.setText("Ready. PageForge OCR will process the selected document.");
            askButton.setEnabled(false);
        }
    }

    private void restoreBackgroundJobState() {
        android.content.SharedPreferences prefs = getSharedPreferences("pageforge", MODE_PRIVATE);
        String saved = prefs.getString("last_ocr_text", "");
        if (!saved.trim().isEmpty()) {
            result.setText(saved);
            askButton.setEnabled(true);
        }
        if (prefs.getBoolean("ocr_background_running", false) && !prefs.getBoolean("ocr_complete", false)) {
            running = true;
            stopRequested = prefs.getBoolean("ocr_stop_requested", false);
            int current = prefs.getInt("ocr_current_page", 1);
            int total = Math.max(1, prefs.getInt("ocr_total_pages", 1));
            progressBar.setProgress(Math.max(0, Math.min(100, Math.round((current - 1) * 100f / total))));
            runButton.setEnabled(false);
            runButton.setText("Reading in background…");
            stopButton.setEnabled(true);
            status.setText(prefs.getString("ocr_status", "OCR is continuing in the background. Completed pages are saved."));
        } else if (prefs.getBoolean("ocr_interrupted", false)) {
            status.setText(prefs.getString("ocr_status", "The previous OCR run was interrupted. Completed pages are saved. Tap Extract text to continue."));
        } else if (prefs.getBoolean("ocr_complete", false)) {
            progressBar.setProgress(100);
            status.setText(prefs.getString("ocr_status", "Extraction complete. Your text is saved in PageForge."));
            runButton.setText("Extract again");
            askButton.setEnabled(!saved.trim().isEmpty());
        } else if (prefs.getBoolean("ocr_job_started", false)) {
            status.setText(prefs.getString("ocr_status", "OCR stopped. Completed pages are saved."));
            runButton.setText("Continue extraction");
        }
    }

    private void startOcr() {
        if(running)return;
        if(selected==null){Toast.makeText(this,"Choose a PDF or image first.",Toast.LENGTH_SHORT).show();return;}
        running=true;stopRequested=false;
        android.content.SharedPreferences prefs=getSharedPreferences("pageforge",MODE_PRIVATE);
        boolean resume=selected.toString().equals(prefs.getString("ocr_source_uri",""))
            && !prefs.getBoolean("ocr_complete",false) && prefs.getInt("ocr_next_page",1)>1;
        if(!resume) {
            prefs.edit().putString("ocr_source_uri",selected.toString()).putString("last_ocr_text","")
                .putInt("ocr_next_page",1).putBoolean("ocr_complete",false).apply();
        }
        prefs.edit().putBoolean("ocr_background_running",true).putBoolean("ocr_stop_requested",false)
             .putBoolean("ocr_interrupted",false).putBoolean("ocr_job_started",true).putInt("ocr_current_page",resume ? Math.max(1,prefs.getInt("ocr_next_page",1)) : 1)
            .putString("ocr_status",resume ? "Continuing from the last saved page…" : "Starting PageForge OCR…").apply();
        Intent keepAlive=new Intent(this,OcrKeepAliveService.class);
        try { startForegroundService(keepAlive); } catch(Exception serviceError) { running=false; getSharedPreferences("pageforge",MODE_PRIVATE).edit().putBoolean("ocr_background_running",false).apply(); Toast.makeText(this,"Could not start background OCR service: "+serviceError.getMessage(),Toast.LENGTH_LONG).show(); return; }
        runButton.setEnabled(false);runButton.setText("Reading…");askButton.setEnabled(false);stopButton.setEnabled(true);progressBar.setProgress(0);
        status.setText(resume ? "Continuing from the last saved page…" : "Starting PageForge OCR. Completed pages are saved as processing continues.");
        Uri input=selected;
        worker.execute(()->{
            workerThread=Thread.currentThread();
            StringBuilder all=new StringBuilder(resume ? prefs.getString("last_ocr_text","") : "");
            int startPage=resume ? Math.max(1,prefs.getInt("ocr_next_page",1)) : 1;
            int failedPages=0;
            int retakePages=0;
            int fallbackPages=0;
            try {
                String type=getContentResolver().getType(input);
                if("application/pdf".equals(type) || input.toString().toLowerCase().endsWith(".pdf")) {
                    try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(input,"r");
                        PdfRenderer pdf=fd==null?null:new PdfRenderer(fd)) {
                        if(pdf==null)throw new IllegalStateException("Android could not open this PDF.");
                        int count=Math.min(pdf.getPageCount(),500);
                        for(int groupStart=startPage-1;groupStart<count;groupStart+=20){
                            int groupEnd=Math.min(count,groupStart+20);
                            for(int batchStart=groupStart;batchStart<groupEnd;batchStart+=2){
                            if(isStopRequested()) throw new IOException("OCR stopped by you.");
                            int batchCount=Math.min(2,count-batchStart);
                            batchCurrentPage=batchStart+1;
                            batchTotalPages=count;
                            prefs.edit().putInt("ocr_current_page",batchStart+1).putInt("ocr_total_pages",count)
                                .putString("ocr_status","Preparing pages "+(batchStart+1)+"–"+(batchStart+batchCount)+" of "+count+"…").apply();
                            main.post(()->status.setText("Preparing the next "+batchCount+"-page OCR batch…"));

                            java.util.ArrayList<Bitmap> pageBitmaps=new java.util.ArrayList<>();
                            java.util.ArrayList<Exception> pageErrors=new java.util.ArrayList<>();
                            java.util.ArrayList<Integer> pageNumbers=new java.util.ArrayList<>();
                            java.util.ArrayList<OcrResult> pageResults=new java.util.ArrayList<>();
                            for(int offset=0;offset<batchCount;offset++){
                                int pageIndex=batchStart+offset;
                                pageNumbers.add(pageIndex+1);
                                Bitmap bitmap=null;
                                Exception renderError=null;
                                try(PdfRenderer.Page page=pdf.openPage(pageIndex)){
                                    float scale=Math.min(3.0f,2400f/Math.max(page.getWidth(),page.getHeight()));
                                    bitmap=Bitmap.createBitmap(Math.max(1,(int)(page.getWidth()*scale)),Math.max(1,(int)(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                                    bitmap.eraseColor(Color.WHITE);
                                    page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                                }catch(Exception error){renderError=error;}
                                pageBitmaps.add(bitmap);
                                pageErrors.add(renderError);
                            }

                            boolean canBatch="cloud".equals(prefs.getString("ocr_provider","cloud")) && batchCount==2 && !batchOcrDisabled && pageErrors.get(0)==null && pageErrors.get(1)==null;
                            if(canBatch){
                                try{
                                    pageResults.addAll(requestAiOcrBatch(pageBitmaps));
                                    pageErrors.set(0,null);
                                    pageErrors.set(1,null);
                                }catch(Exception batchError){
                                    // A batch is an optimisation only. If the response is too large,
                                    // malformed, overloaded or otherwise unusable, retain the
                                    // original per-page OCR path for both pages.
                                    pageResults.clear();
                                    for(int offset=0;offset<batchCount;offset++){
                                        if(isStopRequested())throw new IOException("OCR stopped by you.");
                                        try{pageResults.add(requestAiOcrWithFallback(pageBitmaps.get(offset)));}
                                        catch(Exception individualError){pageResults.add(null);pageErrors.set(offset,individualError);}
                                    }
                                }
                            }else{
                                for(int offset=0;offset<batchCount;offset++){
                                    if(pageErrors.get(offset)!=null){pageResults.add(null);continue;}
                                    if(isStopRequested())throw new IOException("OCR stopped by you.");
                                    try{pageResults.add(requestAiOcrWithFallback(pageBitmaps.get(offset)));}
                                    catch(Exception individualError){pageResults.add(null);pageErrors.set(offset,individualError);}
                                }
                            }

                            try{
                                for(int offset=0;offset<batchCount;offset++){
                                    int currentPage=pageNumbers.get(offset);
                                    Exception pageError=pageErrors.get(offset);
                                    OcrResult aiResult=pageResults.get(offset);
                                    if(pageError==null && aiResult==null)pageError=new IOException("The OCR batch returned no text for this page.");
                                    if(pageError!=null){
                                        if(stopRequested || isFatalBatchError(pageError))throw pageError;
                                        failedPages++;
                                        String reason=pageError.getMessage()==null?"The page could not be read.":pageError.getMessage();
                                        all.append("[Page ").append(currentPage).append(" - OCR failed]\n")
                                            .append("This page could not be recognised: ").append(reason)
                                            .append("\nPlease retake this page with sharp focus, bright even lighting, the whole page visible and the camera held straight.\n\n");
                                    }else{
                                        String pageText=aiResult.text;
                                        if("ocr.space".equals(aiResult.provider))fallbackPages++;
                                        if(pageText.startsWith("[IMAGE_QUALITY: RETAKE]")){
                                            retakePages++;
                                            pageText=pageText.substring("[IMAGE_QUALITY: RETAKE]".length()).trim();
                                            if(pageText.isEmpty())pageText="The photo is too blurred, dark, angled or cropped for reliable reading.";
                                        }
                                        all.append("[Page ").append(currentPage).append("]\n").append(pageText).append("\n\n");
                                    }
                                    savePartial(all.toString());
                                    prefs.edit().putInt("ocr_next_page",currentPage+1).putBoolean("ocr_complete",false).apply();
                                    final int completed=currentPage, failed=failedPages, retakes=retakePages, totalPages=count;
                                    String progressMessage=pageError==null
                                        ? "Page "+completed+" of "+totalPages+" processed. "+failed+" failed, "+retakes+" need a clearer photo."
                                        : "Skipped unreadable page "+completed+" of "+totalPages+". Continuing… ("+failed+" page(s) skipped)";
                                    prefs.edit().putInt("ocr_current_page",completed+1).putInt("ocr_total_pages",totalPages).putString("ocr_status",progressMessage).apply();
                                    main.post(()->{progressBar.setProgress(Math.round(completed*100f/totalPages));result.setText(all.toString());status.setText(progressMessage);});
                                }
                            }finally{
                                for(Bitmap bitmap:pageBitmaps)if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();
                            }
                        }
                        }
                        main.post(()->progressBar.setProgress(100));
                        if(pdf.getPageCount()>500)all.append("\n[Only the first 500 pages were processed. Import the remaining pages separately.]");
                    }
                } else {
                    if(stopRequested) throw new IOException("OCR stopped by you.");
                    Bitmap bitmap=decodeImageSampled(input);
                    if(bitmap==null)throw new IllegalStateException("Could not decode the selected image. Try a standard JPEG or PNG photo.");
                    OcrResult aiResult;
                    try { aiResult=requestAiOcrWithFallback(bitmap); }
                    finally { bitmap.recycle(); }
                    if("ocr.space".equals(aiResult.provider)) fallbackPages++;
                    String pageText=aiResult.text;
                    if(pageText.startsWith("[IMAGE_QUALITY: RETAKE]")){
                        retakePages++;
                        pageText=pageText.substring("[IMAGE_QUALITY: RETAKE]".length()).trim();
                        if(pageText.isEmpty()) pageText="The photo is too blurred, dark, angled or cropped for reliable reading.";
                        final String retakeReason=pageText;
                        main.post(()->status.setText("Photo needs to be retaken. Use sharp focus, bright even lighting, show all page edges and hold the camera straight. "+retakeReason));
                    }
                    all.append("[Page 1]\n").append(pageText);
                    savePartial(all.toString());
                    prefs.edit().putBoolean("ocr_complete",true).putInt("ocr_next_page",1).apply();
                    main.post(()->{progressBar.setProgress(100);result.setText(all.toString());});
                }
                final int failedTotalForSummary=failedPages, retakeTotalForSummary=retakePages, fallbackTotalForSummary=fallbackPages;
                String extracted=all.toString().trim();
                if(extracted.isEmpty())throw new IllegalStateException("No readable text found. Try a clearer scan or image.");
                getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",extracted)
                    .putBoolean("ocr_background_running",false).putBoolean("ocr_complete",true).putBoolean("ocr_interrupted",false)
                    .putString("ocr_status","Extraction complete.").putInt("ocr_next_page",1).putInt("ocr_current_page",batchTotalPages).apply();
                running=false;
                stopService(new Intent(this,OcrKeepAliveService.class));
                workerThread=null;
                main.post(()->{result.setText(extracted);status.setText("Extraction complete. "+failedTotalForSummary+" page(s) could not be read; "+retakeTotalForSummary+" page(s) need clearer photos; backup recognition was used on "+fallbackTotalForSummary+" page(s). Your text is saved in PageForge.");runButton.setText("Extract again");runButton.setEnabled(true);askButton.setEnabled(true);stopButton.setEnabled(false);progressBar.setProgress(100);running=false;});
            } catch(Exception e) {
                workerThread=null;
                String partial=all.toString().trim();
                if(!partial.isEmpty()) savePartial(partial);
                String backendError=e.getMessage()==null?"Unknown backend error":e.getMessage();
                String terminalMessage=stopRequested
                    ? "Stopped. Completed pages are saved."
                    : "OCR couldn't finish after retries and backup recognition. Backend error: "+backendError
                        +" Looks like the OCR service's day is over. Your completed pages are safe; try again later.";
                running=false;
                getSharedPreferences("pageforge",MODE_PRIVATE).edit().putBoolean("ocr_background_running",false)
                    .putString("ocr_status",terminalMessage).putBoolean("ocr_interrupted",false).apply();
                stopService(new Intent(this,OcrKeepAliveService.class));
                main.post(()->{if(!partial.isEmpty()){result.setText(partial);askButton.setEnabled(true);}status.setText(terminalMessage+(partial.isEmpty()?"":" Completed pages were kept."));runButton.setText("Continue extraction");runButton.setEnabled(true);stopButton.setEnabled(false);running=false;});
            }
        });
    }


    private void savePartial(String value) { getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",value.trim()).apply(); }

    private boolean isFatalBatchError(Exception error) {
        String message=error.getMessage()==null?"":error.getMessage().toLowerCase(java.util.Locale.ROOT);
        // If both OCR providers failed after retries, stop the batch instead of
        // silently recording a temporary backend outage as an unreadable page.
        return message.contains("both recognition services failed")
            || message.contains("429") || message.contains("quota") || message.contains("rate limit")
            || message.contains("401") || message.contains("403") || message.contains("permission denied")
            || message.contains("not configured") || message.contains("app check") || message.contains("billing")
            || message.contains("503") || message.contains("502") || message.contains("504")
            || message.contains("service unavailable") || message.contains("temporarily unavailable")
            || message.contains("high demand") || message.contains("backend error")
            || message.contains("internal server error") || message.contains("bad gateway")
            || message.contains("gateway timeout");
    }

    private Bitmap decodeImageSampled(Uri uri) throws Exception {
        BitmapFactory.Options bounds=new BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,bounds);}
        int sample=1;
        int largest=Math.max(bounds.outWidth,bounds.outHeight);
        while(largest/sample>3000) sample*=2;
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inSampleSize=sample;
        options.inPreferredConfig=Bitmap.Config.ARGB_8888;
        try(InputStream in=getContentResolver().openInputStream(uri)){return BitmapFactory.decodeStream(in,null,options);}
    }

    private boolean isStopRequested() { return stopRequested || getSharedPreferences("pageforge",MODE_PRIVATE).getBoolean("ocr_stop_requested",false); }

    static void requestStopFromService(android.content.Context context) {
        stopRequested = true;
        context.getSharedPreferences("pageforge", MODE_PRIVATE).edit()
            .putBoolean("ocr_stop_requested", true)
            .putString("ocr_status", "Stopping OCR. Completed pages are being kept.").apply();
        HttpURLConnection connection = activeConnection;
        if (connection != null) connection.disconnect();
        Thread thread = workerThread;
        if (thread != null) thread.interrupt();
    }

    private void stopOcr() {
        if(!running)return;
        requestStopFromService(this);
        stopButton.setEnabled(false);
        status.setText("Stopping OCR now. Completed pages are kept.");
        getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("ocr_status","Stopping OCR now. Completed pages are kept.").apply();
    }

    private static final class OcrResult {
        final String text;
        final String provider;
        final String model;
        OcrResult(String text,String provider,String model){this.text=text;this.provider=provider;this.model=model;}
    }

    private static final class RateLimitException extends IOException {
        final long retryAfterMs;
        RateLimitException(String message, long retryAfterMs) {
            super(message);
            this.retryAfterMs = Math.max(1_000L, Math.min(retryAfterMs, 180_000L));
        }
    }

    // Respect the server's Retry-After header instead of terminating a long PDF
    // after the server's 12-requests-per-minute OCR window is exhausted.
    // The OCR endpoint allows 10 requests per minute per IP. Start requests
    // at least 6.1 seconds apart, but let the OCR processing time count toward
    // that interval instead of sleeping a fixed amount after every page.
    private void waitForPrimaryOcrSlot() throws IOException {
        // A batch of up to nine pages fits inside the server's ten-request
        // minute window, so do not slow down short PDFs unnecessarily.
        if (batchTotalPages <= 9) {
            lastPrimaryOcrRequestAt = System.currentTimeMillis();
            return;
        }
        long remaining = PRIMARY_OCR_MIN_INTERVAL_MS - (System.currentTimeMillis() - lastPrimaryOcrRequestAt);
        while (remaining > 0 && !isStopRequested()) {
            long seconds = Math.max(1L, (remaining + 999L) / 1000L);
            final int page = batchCurrentPage;
            final int total = batchTotalPages;
            main.post(() -> status.setText("Balancing OCR speed · page " + page + " of " + total
                + " · next request in about " + seconds + "s"));
            try {
                long slice = Math.min(remaining, 250L);
                Thread.sleep(slice);
            } catch (InterruptedException interrupted) {
                if (isStopRequested()) throw new IOException("OCR stopped by you.", interrupted);
                Thread.currentThread().interrupt();
                throw new IOException("OCR pacing was interrupted.", interrupted);
            }
            remaining = PRIMARY_OCR_MIN_INTERVAL_MS - (System.currentTimeMillis() - lastPrimaryOcrRequestAt);
        }
        if (isStopRequested()) throw new IOException("OCR stopped by you.");
        lastPrimaryOcrRequestAt = System.currentTimeMillis();
    }

    private java.util.List<OcrResult> requestAiOcrBatch(java.util.List<Bitmap> bitmaps) throws Exception {
        if(bitmaps==null||bitmaps.size()!=2)throw new IOException("A batch must contain exactly two pages.");
        waitForPrimaryOcrSlot();
        org.json.JSONArray images=new org.json.JSONArray();
        int totalEncodedLength=0;
        for(Bitmap bitmap:bitmaps){
            Bitmap scaled=bitmap;
            try{
                if(bitmap.getWidth()>2400||bitmap.getHeight()>2400){
                    float factor=Math.min(2400f/bitmap.getWidth(),2400f/bitmap.getHeight());
                    scaled=Bitmap.createScaledBitmap(bitmap,Math.max(1,Math.round(bitmap.getWidth()*factor)),Math.max(1,Math.round(bitmap.getHeight()*factor)),true);
                }
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                int[] qualities={82,76,68,60};
                for(int quality:qualities){
                    bytes.reset();
                    scaled.compress(Bitmap.CompressFormat.JPEG,quality,bytes);
                    if(bytes.size()<=2_700_000)break;
                }
                if(bytes.size()>2_700_000)throw new IOException("A page is too large for a safe OCR batch.");
                String data="data:image/jpeg;base64,"+Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
                totalEncodedLength+=data.length();
                if(totalEncodedLength>3_650_000)throw new IOException("The two-page batch exceeds the safe request size. Using individual OCR.");
                JSONObject item=new JSONObject();
                item.put("image",data);
                item.put("mimeType","image/jpeg");
                images.put(item);
            }finally{
                if(scaled!=bitmap)scaled.recycle();
            }
        }
        JSONObject body=new JSONObject();
        body.put("images",images);
        HttpURLConnection connection=null;
        try{
            connection=(HttpURLConnection)new URL(PageForgeApi.OCR_BATCH_URL).openConnection();
            activeConnection=connection;
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(65000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
            try(OutputStream out=connection.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            int code=connection.getResponseCode();
            InputStream stream=code>=200&&code<300?connection.getInputStream():connection.getErrorStream();
            if(stream==null)throw new IOException("PageForge batch OCR returned an empty server response.");
            StringBuilder raw=new StringBuilder();
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){
                String line;while((line=reader.readLine())!=null)raw.append(line);
            }
            if(code<200||code>=300){
                if(code==404)batchOcrDisabled=true;
                String message;
                try{message=new JSONObject(raw.toString()).optString("error","Batch OCR failed (HTTP "+code+").");}
                catch(Exception ignored){message="Batch OCR endpoint returned a non-JSON response (HTTP "+code+").";}
                String retry=connection.getHeaderField("Retry-After");
                if(code==429||(code==503&&retry!=null)){
                    long seconds=60L;
                    try{if(retry!=null)seconds=Long.parseLong(retry.trim());}catch(NumberFormatException ignored){}
                    throw new RateLimitException(message,seconds*1000L);
                }
                throw new IOException(message);
            }
            JSONObject response=new JSONObject(raw.toString());
            org.json.JSONArray pages=response.optJSONArray("pages");
            if(pages==null||pages.length()!=2)throw new IOException("Batch OCR did not return two separate pages.");
            String provider=response.optString("provider","gemini");
            String model=response.optString("model","gemini-3.5-flash-lite");
            java.util.ArrayList<OcrResult> results=new java.util.ArrayList<>();
            for(int i=0;i<2;i++){
                String pageText=pages.optString(i,"").trim();
                if(pageText.isEmpty())throw new IOException("Batch OCR returned an empty page. Retrying individually.");
                results.add(new OcrResult(pageText,provider,model));
            }
            return results;
        }finally{
            if(connection!=null)connection.disconnect();
            if(activeConnection==connection)activeConnection=null;
        }
    }

    private OcrResult requestAiOcrWithRetry(Bitmap bitmap) throws Exception {
        int transientRetries = 0;
        int rateLimitRetries = 0;
        while (!isStopRequested()) {
            try {
                waitForPrimaryOcrSlot();
                return requestAiOcr(bitmap);
            } catch (Exception error) {
                if (isStopRequested()) throw new IOException("OCR stopped by you.", error);
                if (error instanceof RateLimitException) {
                    // Temporary overload and server rate limits are recoverable.
                    // Honour Retry-After and keep trying this same page before fallback.
                    if (rateLimitRetries >= 5) throw error;
                    long waitMs = ((RateLimitException) error).retryAfterMs + 1_000L;
                    rateLimitRetries++;
                    final int attempt = rateLimitRetries;
                    main.post(() -> status.setText("OCR service is busy. Retry " + attempt +
                        " of 5 in " + Math.max(1, (waitMs + 999L) / 1000L) + " seconds…"));
                    waitForOcrRetry(waitMs);
                    continue;
                }
                String message = error.getMessage() == null ? "" : error.getMessage().toLowerCase(java.util.Locale.ROOT);
                boolean transientFailure = message.contains("timed out")
                    || message.contains("empty ocr result") || message.contains("empty server response")
                    || message.contains("could not reach") || message.contains("502")
                    || message.contains("503") || message.contains("408") || message.contains("temporarily unavailable")
                    || message.contains("high demand") || message.contains("overload") || message.contains("try again later")
                    || message.contains("capacity") || message.contains("resource exhausted")
                    || message.contains("internal server error") || message.contains("bad gateway")
                    || message.contains("service unavailable");
                if (!transientFailure || transientRetries >= 4) throw error;
                long waitMs = Math.min(30_000L, 2_000L * (1L << transientRetries));
                transientRetries++;
                final int attempt = transientRetries;
                main.post(() -> status.setText("Temporary OCR service error. Retrying this same page (" +
                    attempt + " of 4)…"));
                waitForOcrRetry(waitMs);
            }
        }
        throw new IOException("OCR stopped by you.");
    }

    private void waitForOcrRetry(long waitMs) throws IOException {
        long remaining = Math.max(0L, waitMs);
        while (remaining > 0L && !isStopRequested()) {
            long slice = Math.min(remaining, 500L);
            try {
                Thread.sleep(slice);
            } catch (InterruptedException interrupted) {
                if (isStopRequested()) throw new IOException("OCR stopped by you.", interrupted);
                Thread.currentThread().interrupt();
                throw new IOException("OCR retry was interrupted.", interrupted);
            }
            remaining -= slice;
        }
        if (isStopRequested()) throw new IOException("OCR stopped by you.");
    }

    private OcrResult requestAiOcrWithFallback(Bitmap bitmap) throws Exception {
        String selected = getSharedPreferences("pageforge", MODE_PRIVATE).getString("ocr_provider", "cloud");
        Exception primaryError;
        try {
            if ("ocrspace".equals(selected)) return requestOcrSpace(bitmap);
            if ("custom".equals(selected)) return requestCustomVisionOcr(bitmap);
            if ("gemini".equals(selected)) return requestGeminiOcr(bitmap);
            return requestAiOcrWithRetry(bitmap);
        } catch (Exception error) {
            if (isStopRequested()) throw error;
            primaryError = error;
        }
        main.post(() -> status.setText("Selected OCR provider unavailable. Trying PageForge backup OCR…"));
        try {
            if ("cloud".equals(selected)) return requestCloudflareOcr(bitmap);
            try { return requestAiOcrWithRetry(bitmap); }
            catch (Exception cloudError) {
                try { return requestCloudflareOcr(bitmap); }
                catch (Exception backupError) {
                    throw new IOException("Selected provider and PageForge backups failed. Selected: "
                        + safeMessage(primaryError) + " PageForge: " + safeMessage(cloudError)
                        + " Backup: " + safeMessage(backupError), backupError);
                }
            }
        } catch (Exception backupError) {
            throw new IOException("OCR failed. Selected provider: " + safeMessage(primaryError)
                + " Backup: " + safeMessage(backupError), backupError);
        }
    }

    private String safeMessage(Exception error) {
        return error.getMessage() == null ? "Recognition failed." : error.getMessage();
    }

    // The backup service accepts images up to 1 MB. Compress a copy so the
    // primary OCR image and its original resolution are left untouched.
    private byte[] compressForOcrSpace(Bitmap original) throws IOException {
        Bitmap current = original;
        boolean ownsCurrent = false;
        try {
            int[] qualities = {82, 74, 66, 58, 50, 42};
            for (int pass = 0; pass < 6; pass++) {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                for (int quality : qualities) {
                    output.reset();
                    current.compress(Bitmap.CompressFormat.JPEG, quality, output);
                    if (output.size() <= 1_000_000) return output.toByteArray();
                }
                if (Math.max(current.getWidth(), current.getHeight()) <= 1100) break;
                int width = Math.max(1, Math.round(current.getWidth() * 0.82f));
                int height = Math.max(1, Math.round(current.getHeight() * 0.82f));
                Bitmap smaller = Bitmap.createScaledBitmap(current, width, height, true);
                if (ownsCurrent) current.recycle();
                current = smaller;
                ownsCurrent = true;
            }
            throw new IOException("The page is too large for backup OCR after compression. Try a lower-resolution scan.");
        } finally {
            if (ownsCurrent && !current.isRecycled()) current.recycle();
        }
    }

    private OcrResult requestCloudflareOcr(Bitmap bitmap) throws Exception {
        HttpURLConnection connection = null;
        try {
            byte[] imageBytes = compressForOcrSpace(bitmap);
            String encoded = Base64.encodeToString(imageBytes, Base64.NO_WRAP);
            JSONObject body = new JSONObject();
            body.put("image", "data:image/jpeg;base64," + encoded);
            body.put("mimeType", "image/jpeg");
            connection = (HttpURLConnection) new URL(PageForgeApi.OCR_BACKUP_URL).openConnection();
            activeConnection = connection;
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(45000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null) throw new IOException("Backup OCR returned an empty response (HTTP " + code + ").");
            StringBuilder raw = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) raw.append(line);
            }
            JSONObject response = new JSONObject(raw.toString());
            if (code < 200 || code >= 300 || !response.optBoolean("success", false)) {
                String message = response.optString("error", "Backup OCR failed (HTTP " + code + ").");
                throw new IOException(message);
            }
            String text = response.optString("text", "").trim();
            if (text.isEmpty()) throw new IOException("Backup OCR returned no readable text.");
            return new OcrResult(text, "ocr.space", "Engine 3");
        } finally {
            if (connection != null) connection.disconnect();
            if (activeConnection == connection) activeConnection = null;
        }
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
            activeConnection=connection;
            connection.setRequestMethod("POST");connection.setConnectTimeout(20000);connection.setReadTimeout(65000);connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
            try(OutputStream out=connection.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            int code=connection.getResponseCode();InputStream stream=code>=200&&code<300?connection.getInputStream():connection.getErrorStream();
            if(stream==null)throw new IOException("PageForge OCR returned an empty server response.");
            StringBuilder raw=new StringBuilder();try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null)raw.append(line);}
            if(code<200||code>=300){android.util.Log.w("PageForgeOCR","PageForge OCR failed ("+code+"): "+raw);String message;try{message=new JSONObject(raw.toString()).optString("error","PageForge OCR failed (HTTP "+code+").");}catch(Exception ignored){message="PageForge OCR endpoint returned a non-JSON response (HTTP "+code+"). Check the deployment URL and protection settings.";}String retry=connection.getHeaderField("Retry-After");if(code==429||(code==503&&retry!=null)){long seconds=code==429?60L:30L;try{if(retry!=null)seconds=Long.parseLong(retry.trim());}catch(NumberFormatException ignored){}throw new RateLimitException(message,seconds*1000L);}throw new IOException(message);}
            JSONObject response=new JSONObject(raw.toString());
            String text=response.optString("text",null);
            if(text==null||text.trim().isEmpty())throw new IOException("PageForge OCR returned an empty result.");
            return new OcrResult(text,response.optString("provider","gemini"),response.optString("model","gemini-3.5-flash-lite"));
        } catch(Exception error){android.util.Log.w("PageForgeOCR","PageForge OCR failed.",error);throw error;}
        finally{if(connection!=null)connection.disconnect();if(activeConnection==connection)activeConnection=null;}
    }

    private OcrResult requestOcrSpace(Bitmap bitmap) throws Exception {
        String key = ApiKeyStore.get(this, "ocrspace_key");
        if (key.isEmpty()) throw new IOException("Add your OCR.space API key in Settings → API keys.");
        byte[] imageBytes = compressForOcrSpace(bitmap);
        String encoded = Base64.encodeToString(imageBytes, Base64.NO_WRAP);
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL("https://api.ocr.space/parse/image").openConnection();
            activeConnection = connection;
            connection.setRequestMethod("POST"); connection.setConnectTimeout(20000); connection.setReadTimeout(60000);
            connection.setDoOutput(true); connection.setRequestProperty("apikey", key);
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            String form = "base64Image=" + java.net.URLEncoder.encode("data:image/jpeg;base64," + encoded, "UTF-8")
                + "&language=eng&OCREngine=2&scale=true&isOverlayRequired=false";
            try (OutputStream out = connection.getOutputStream()) { out.write(form.getBytes(StandardCharsets.UTF_8)); }
            int code = connection.getResponseCode();
            InputStream stream = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
            if (stream == null) throw new IOException("OCR.space returned an empty response (HTTP " + code + ").");
            StringBuilder raw = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line; while ((line = reader.readLine()) != null) raw.append(line);
            }
            JSONObject response = new JSONObject(raw.toString());
            if (code < 200 || code >= 300 || response.optBoolean("IsErroredOnProcessing", false)) {
                String message = response.optString("ErrorMessage", "OCR.space request failed (HTTP " + code + ").");
                if (message.startsWith("[")) { try { message = new org.json.JSONArray(message).optString(0, message); } catch (Exception ignored) {} }
                throw new IOException(message);
            }
            org.json.JSONArray results = response.optJSONArray("ParsedResults");
            String text = results == null || results.length() == 0 ? "" : results.optJSONObject(0).optString("ParsedText", "").trim();
            if (text.isEmpty()) throw new IOException("OCR.space returned no readable text.");
            return new OcrResult(text, "OCR.space", "Engine 2");
        } finally {
            if (connection != null) connection.disconnect();
            if (activeConnection == connection) activeConnection = null;
        }
    }

    private OcrResult requestCustomVisionOcr(Bitmap bitmap) throws Exception {
        String key = ApiKeyStore.get(this, "custom_ocr_key");
        android.content.SharedPreferences prefs = getSharedPreferences("pageforge", MODE_PRIVATE);
        String endpoint = prefs.getString("custom_ocr_endpoint", "");
        String model = prefs.getString("custom_ocr_model", "");
        if (key.isEmpty()) throw new IOException("Add your custom OCR API key in Settings → API keys.");
        if (endpoint.trim().isEmpty() || model.trim().isEmpty()) throw new IOException("Set the custom OCR endpoint and vision model in Settings → API keys.");
        Bitmap scaled = bitmap;
        try {
            int max = 1800;
            if (bitmap.getWidth() > max || bitmap.getHeight() > max) {
                float factor = Math.min(max / (float) bitmap.getWidth(), max / (float) bitmap.getHeight());
                scaled = Bitmap.createScaledBitmap(bitmap, Math.max(1, Math.round(bitmap.getWidth()*factor)), Math.max(1, Math.round(bitmap.getHeight()*factor)), true);
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, 78, bytes);
            if (bytes.size() > 5_000_000) throw new IOException("Image is too large for the custom vision API.");
            String dataUrl = "data:image/jpeg;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP);
            org.json.JSONArray content = new org.json.JSONArray()
                .put(new JSONObject().put("type","text").put("text","Transcribe all visible printed and handwritten text faithfully. Preserve reading order, headings, equations and tables. Do not summarise or invent text. Return only the transcription."))
                .put(new JSONObject().put("type","image_url").put("image_url",new JSONObject().put("url",dataUrl)));
            org.json.JSONArray messages = new org.json.JSONArray().put(new JSONObject().put("role","user").put("content",content));
            JSONObject body = new JSONObject().put("model",model).put("messages",messages).put("temperature",0.1).put("max_tokens",8192);
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection)new URL(endpoint).openConnection(); activeConnection = connection;
                connection.setRequestMethod("POST"); connection.setConnectTimeout(20000); connection.setReadTimeout(90000);
                connection.setDoOutput(true); connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
                connection.setRequestProperty("Authorization","Bearer "+key);
                try(OutputStream out=connection.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
                int code=connection.getResponseCode();
                InputStream stream=code>=200&&code<300?connection.getInputStream():connection.getErrorStream();
                if(stream==null)throw new IOException("Custom OCR returned an empty response (HTTP "+code+").");
                StringBuilder raw=new StringBuilder();
                try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null)raw.append(line);}
                JSONObject response=new JSONObject(raw.toString());
                if(code<200||code>=300){
                    JSONObject error=response.optJSONObject("error");
                    String message=error==null?"Custom OCR request failed (HTTP "+code+").":error.optString("message","Custom OCR request failed.");
                    throw new IOException(message);
                }
                org.json.JSONArray choices=response.optJSONArray("choices");
                JSONObject choice=choices==null?null:choices.optJSONObject(0);
                JSONObject message=choice==null?null:choice.optJSONObject("message");
                String extracted=message==null?"":message.optString("content","").trim();
                if(extracted.isEmpty())throw new IOException("Custom OCR returned no text. Check that the model supports image input and OpenAI-compatible vision requests.");
                return new OcrResult(extracted,"Custom vision API",model);
            } finally {if(connection!=null)connection.disconnect();if(activeConnection==connection)activeConnection=null;}
        } finally {if(scaled!=bitmap&&!scaled.isRecycled())scaled.recycle();}
    }

    private OcrResult requestGeminiOcr(Bitmap bitmap) throws Exception {
        String key = ApiKeyStore.get(this, "gemini_key");
        if (key.isEmpty()) throw new IOException("Add your Gemini API key in Settings → API keys.");
        Bitmap scaled = bitmap;
        try {
            int max = 2400;
            if (bitmap.getWidth() > max || bitmap.getHeight() > max) {
                float factor = Math.min(max / (float) bitmap.getWidth(), max / (float) bitmap.getHeight());
                scaled = Bitmap.createScaledBitmap(bitmap, Math.max(1, Math.round(bitmap.getWidth() * factor)),
                    Math.max(1, Math.round(bitmap.getHeight() * factor)), true);
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            int[] qualities = {82, 76, 68, 60};
            for (int quality : qualities) { bytes.reset(); scaled.compress(Bitmap.CompressFormat.JPEG, quality, bytes); if (bytes.size() <= 2700000) break; }
            if (bytes.size() > 2700000) throw new IOException("This page image is too large for Gemini OCR. Try a lower-resolution scan.");
            String encoded = Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP);
            JSONObject instructions = new JSONObject().put("parts", new org.json.JSONArray().put(new JSONObject().put("text",
                "You are PageForge's accurate OCR engine. Transcribe all visible printed and handwritten text, headings, equations, table cells and diagram labels. Preserve reading order and structure. Do not summarise or invent text. Mark unreadable spans as [unclear]. Return only the transcription.")));
            org.json.JSONArray parts = new org.json.JSONArray();
            parts.put(new JSONObject().put("text", "Transcribe this entire document page faithfully."));
            parts.put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "image/jpeg").put("data", encoded)));
            JSONObject body = new JSONObject();
            body.put("systemInstruction", instructions);
            body.put("contents", new org.json.JSONArray().put(new JSONObject().put("role", "user").put("parts", parts)));
            body.put("generationConfig", new JSONObject().put("temperature", 0.1).put("maxOutputTokens", 8192));
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent").openConnection();
                activeConnection = connection;
                connection.setRequestMethod("POST"); connection.setConnectTimeout(20000); connection.setReadTimeout(65000);
                connection.setDoOutput(true); connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                connection.setRequestProperty("x-goog-api-key", key);
                try (OutputStream out = connection.getOutputStream()) { out.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
                int code = connection.getResponseCode();
                InputStream stream = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
                if (stream == null) throw new IOException("Gemini OCR returned an empty response (HTTP " + code + ").");
                StringBuilder raw = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) { String line; while ((line = reader.readLine()) != null) raw.append(line); }
                JSONObject response = new JSONObject(raw.toString());
                if (code < 200 || code >= 300) {
                    JSONObject error = response.optJSONObject("error");
                    String message = error == null ? "Gemini OCR failed (HTTP " + code + ")." : error.optString("message", "Gemini OCR failed.");
                    if (code == 429 || code == 503) throw new RateLimitException(message, 30000L);
                    throw new IOException(message);
                }
                org.json.JSONArray candidates = response.optJSONArray("candidates");
                JSONObject candidate = candidates == null ? null : candidates.optJSONObject(0);
                JSONObject content = candidate == null ? null : candidate.optJSONObject("content");
                org.json.JSONArray responseParts = content == null ? null : content.optJSONArray("parts");
                StringBuilder extracted = new StringBuilder();
                if (responseParts != null) for (int i = 0; i < responseParts.length(); i++) extracted.append(responseParts.optJSONObject(i).optString("text", ""));
                String text = extracted.toString().trim();
                if (text.isEmpty()) throw new IOException("Gemini returned an empty OCR result.");
                return new OcrResult(text, "Gemini", "gemini-2.5-flash");
            } finally {
                if (connection != null) connection.disconnect();
                if (activeConnection == connection) activeConnection = null;
            }
        } finally {
            if (scaled != bitmap && !scaled.isRecycled()) scaled.recycle();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        restoreBackgroundJobState();
        main.removeCallbacks(statePoll);
        main.post(statePoll);
    }

    @Override protected void onPause() {
        main.removeCallbacks(statePoll);
        super.onPause();
    }

    @Override protected void onDestroy(){
        // The foreground service and static worker state keep OCR alive when this screen closes.
        super.onDestroy();
    }
    private Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(PageForgeStyle.font(this,14));b.setTextColor(primary?Color.WHITE:0xffb14d1d);b.setBackground(round(primary?0xffe65b1f:0xffffead9,dp(15)));return b;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(PageForgeStyle.font(this,size));t.setTextColor(color==0xff30251d?PageForgeStyle.primaryText(this):color==0xff7e6c5e?PageForgeStyle.mutedText(this):color);t.setTypeface(PageForgeStyle.typeface(this,bold?1:0));t.setLineSpacing(dp(3),1f);return t;}
    private LinearLayout card(){LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(16),dp(16),dp(16),dp(16));c.setBackground(round(PageForgeStyle.surface(this),dp(18)));return c;}
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);d.setStroke(dp(1),PageForgeStyle.stroke(this));return d;}
    private LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(-1,-2);}
    private LinearLayout.LayoutParams withBottom(int n){LinearLayout.LayoutParams p=wrap();p.bottomMargin=dp(n);return p;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
}