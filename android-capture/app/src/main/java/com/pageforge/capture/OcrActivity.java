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
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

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
        TextView intro=text("Import a PDF or image. Recognise pages privately on this device, or connect your own Gemini Vision or compatible OCR provider.",14,0xff7e6c5e,false);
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
            int onlineProviderPages=0;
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
                            prefs.edit().putInt("ocr_current_page",batchStart+1).putInt("ocr_total_pages",count)
                                .putString("ocr_status","Preparing pages "+(batchStart+1)+"–"+(batchStart+batchCount)+" of "+count+"…").apply();
                            final int progressStart = batchStart;
                            final int progressCount = batchCount;
                            main.post(()->status.setText("Preparing pages "+(progressStart+1)+"–"+(progressStart+progressCount)+" for OCR…"));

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

                            for(int offset=0;offset<batchCount;offset++){
                if(pageErrors.get(offset)!=null){pageResults.add(null);continue;}
                if(isStopRequested())throw new IOException("OCR stopped by you.");
                try{pageResults.add(requestAiOcrWithFallback(pageBitmaps.get(offset)));}
                catch(Exception individualError){pageResults.add(null);pageErrors.set(offset,individualError);}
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
                                        if(!"On-device".equals(aiResult.provider))onlineProviderPages++;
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
                    prefs.edit().putInt("ocr_total_pages",1).putInt("ocr_current_page",1).apply();
                    if(stopRequested) throw new IOException("OCR stopped by you.");
                    Bitmap bitmap=decodeImageSampled(input);
                    if(bitmap==null)throw new IllegalStateException("Could not decode the selected image. Try a standard JPEG or PNG photo.");
                    OcrResult aiResult;
                    try { aiResult=requestAiOcrWithFallback(bitmap); }
                    finally { bitmap.recycle(); }
                    if(!"On-device".equals(aiResult.provider)) onlineProviderPages++;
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
                final int failedTotalForSummary=failedPages, retakeTotalForSummary=retakePages, onlineProviderTotalForSummary=onlineProviderPages;
                String extracted=all.toString().trim();
                if(extracted.isEmpty())throw new IllegalStateException("No readable text found. Try a clearer scan or image.");
                getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",extracted)
                    .putBoolean("ocr_background_running",false).putBoolean("ocr_complete",true).putBoolean("ocr_interrupted",false)
                    .putString("ocr_status","Extraction complete.").putInt("ocr_next_page",1).putInt("ocr_current_page",prefs.getInt("ocr_total_pages",1)).apply();
                running=false;
                stopService(new Intent(this,OcrKeepAliveService.class));
                workerThread=null;
                main.post(()->{result.setText(extracted);status.setText("Extraction complete. "+failedTotalForSummary+" page(s) could not be read; "+retakeTotalForSummary+" page(s) need clearer photos; your online OCR provider was used on "+onlineProviderTotalForSummary+" page(s). Your text is saved in PageForge.");runButton.setText("Extract again");runButton.setEnabled(true);askButton.setEnabled(true);stopButton.setEnabled(false);progressBar.setProgress(100);running=false;});
            } catch(Exception e) {
                workerThread=null;
                String partial=all.toString().trim();
                if(!partial.isEmpty()) savePartial(partial);
                String backendError=e.getMessage()==null?"Unknown backend error":e.getMessage();
                String terminalMessage=stopRequested
                    ? "Stopped. Completed pages are saved."
                    : "OCR couldn't finish. Error: "+backendError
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

    private OcrResult requestAiOcrWithFallback(Bitmap bitmap) throws Exception {
        String selected = getSharedPreferences("pageforge", MODE_PRIVATE).getString("ocr_provider", "device");
        if ("cloud".equals(selected)) selected = "device"; // Migrate settings from older versions.
        if ("device".equals(selected)) return requestOnDeviceOcr(bitmap);
        if ("ocrspace".equals(selected)) return requestOcrSpace(bitmap);
        if ("custom".equals(selected)) return requestCustomVisionOcr(bitmap);
        if ("gemini".equals(selected)) return requestGeminiOcr(bitmap);
        throw new IOException("Choose an OCR provider in Settings → API keys.");
    }

    private OcrResult requestOnDeviceOcr(Bitmap bitmap) throws Exception {
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try {
            com.google.mlkit.vision.text.Text result =
                Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)));
            String extracted = result.getText() == null ? "" : result.getText().trim();
            if (extracted.isEmpty()) throw new IOException("On-device OCR found no readable text on this page.");
            return new OcrResult(extracted, "On-device", "ML Kit");
        } finally {
            recognizer.close();
        }
    }

    // OCR.space accepts images up to 1 MB. Compress a copy so the
    // source image and its original resolution are left untouched.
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
            throw new IOException("The page is too large for OCR.space after compression. Try a lower-resolution scan.");
        } finally {
            if (ownsCurrent && !current.isRecycled()) current.recycle();
        }
    }

    private OcrResult requestOcrSpace(Bitmap bitmap) throws Exception {
        String key = ApiKeyStore.get(this, "ocrspace_key");
        if (key.isEmpty()) throw new IOException("Add your OCR.space API key in Settings → API keys.");
        byte[] imageBytes = compressForOcrSpace(bitmap);
        String encoded = Base64.encodeToString(imageBytes, Base64.NO_WRAP);
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL("https://api.ocr.space/parse/image").openConnection();
            connection.setInstanceFollowRedirects(false);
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
                URL customEndpoint = new URL(endpoint);
                if (!"https".equalsIgnoreCase(customEndpoint.getProtocol()) || customEndpoint.getHost().isEmpty()) throw new IOException("Custom OCR endpoint must use HTTPS.");
                connection = (HttpURLConnection)customEndpoint.openConnection();
                connection.setInstanceFollowRedirects(false);
                activeConnection = connection;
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
        String key = ApiKeyStore.get(this, "gemini_ocr_key");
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
                connection.setInstanceFollowRedirects(false);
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
                    if (code == 429 || code == 503) throw new IOException(message);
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