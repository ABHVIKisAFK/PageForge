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
    private TextView source, result, status;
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
        root.addView(status,withBottom(12));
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
        status.setText("Sending pages to Gemini 3.5 Flash-Lite. Each page is processed as soon as the previous page finishes.");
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
                        for(int n=0;n<count;n++){
                            try(PdfRenderer.Page page=pdf.openPage(n)){
                                float scale=Math.min(3.0f,216f/72f);
                                Bitmap bitmap=Bitmap.createBitmap(Math.max(1,(int)(page.getWidth()*scale)),Math.max(1,(int)(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                                bitmap.eraseColor(Color.WHITE);
                                page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                                final int current=n+1;
                                main.post(()->status.setText("Gemini: processing page "+current+" of "+count+"…"));
                                OcrResult aiResult;
                                try { aiResult=requestAiOcr(bitmap); }
                                finally { bitmap.recycle(); }
                                String pageText=aiResult.text;
                                modelUsed=aiResult.model;
                                all.append("[Page ").append(n+1).append("]\n").append(pageText).append("\n\n");
                                final int progress=n+1, total=count;
                                final String modelLabel=modelUsed;
                                main.post(()->status.setText("Gemini "+modelLabel+": reading page "+progress+" of "+total+"…"));
                                
                            }
                        }
                        if(pdf.getPageCount()>500)all.append("\n[Only the first 500 pages were processed. Import the remaining pages separately.]");
                    }
                } else {
                    Bitmap bitmap;
                    try(InputStream in=getContentResolver().openInputStream(input)){bitmap=BitmapFactory.decodeStream(in);}
                    if(bitmap==null)throw new IllegalStateException("Could not decode the selected image.");
                    OcrResult aiResult=requestAiOcr(bitmap);
                    modelUsed=aiResult.model;
                    all.append("[Page 1]\n").append(aiResult.text);
                    bitmap.recycle();
                }
                final String finalModel=modelUsed;
                String extracted=all.toString().trim();
                if(extracted.isEmpty())throw new IllegalStateException("No readable text found. Try a clearer scan or image.");
                getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",extracted).apply();
                main.post(()->{result.setText(extracted);status.setText("Extraction complete using Gemini "+finalModel+". Text saved locally for the AI Reader.");runButton.setText("Extract again");runButton.setEnabled(true);askButton.setEnabled(true);running=false;});
            } catch(Exception e) {
                main.post(()->{status.setText("OCR failed: "+(e.getMessage()==null?"Unknown error":e.getMessage()));runButton.setText("Try again");runButton.setEnabled(true);running=false;});
            }
        });
    }


    private static final class OcrResult {
        final String text;
        final String provider;
        final String model;
        OcrResult(String text,String provider,String model){this.text=text;this.provider=provider;this.model=model;}
    }

    private OcrResult requestAiOcr(Bitmap bitmap) throws Exception {
        Bitmap scaled=bitmap;
        int max=2400;
        if(bitmap.getWidth()>max||bitmap.getHeight()>max){
            float factor=Math.min(max/(float)bitmap.getWidth(),max/(float)bitmap.getHeight());
            scaled=Bitmap.createScaledBitmap(bitmap,Math.max(1,Math.round(bitmap.getWidth()*factor)),Math.max(1,Math.round(bitmap.getHeight()*factor)),true);
        }
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try {
            int[] qualities={84,78,72,66,60};
            for(int quality:qualities){
                bytes.reset();
                scaled.compress(Bitmap.CompressFormat.JPEG,quality,bytes);
                if(bytes.size()<=2700000)break;
            }
        } finally {
            if(scaled!=bitmap)scaled.recycle();
        }
        if(bytes.size()>2700000)throw new IOException("This page image is too large for cloud OCR. Try a lower-resolution scan.");
        String encoded=Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
        JSONObject body=new JSONObject();
        body.put("image","data:image/jpeg;base64,"+encoded);
        body.put("mimeType","image/jpeg");

        IOException lastError=null;
        for(int attempt=0;attempt<3;attempt++){
            HttpURLConnection connection=null;
            try {
                connection=(HttpURLConnection)new URL(PageForgeApi.OCR_URL).openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(40000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
                try(OutputStream out=connection.getOutputStream()){
                    out.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
                int code=connection.getResponseCode();
                InputStream stream=code>=200&&code<300?connection.getInputStream():connection.getErrorStream();
                StringBuilder raw=new StringBuilder();
                if(stream!=null){
                    try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){
                        String line;
                        while((line=reader.readLine())!=null)raw.append(line);
                    }
                }
                if(code<200||code>=300){
                    String message;
                    try {
                        message=new JSONObject(raw.toString()).optString("error","Gemini OCR failed (HTTP "+code+").");
                    } catch(Exception ignored) {
                        message="PageForge OCR returned HTTP "+code+".";
                    }
                    if((code==429||code==502||code==503||code==504)&&attempt<2){
                        lastError=new IOException(message);
                        String retry=connection.getHeaderField("Retry-After");
                        long waitMs=1200L*(attempt+1);
                        try {
                            if(retry!=null)waitMs=Math.min(60000L,Math.max(waitMs,Long.parseLong(retry.trim())*1000L));
                        } catch(NumberFormatException ignored) {}
                        Thread.sleep(waitMs);
                        continue;
                    }
                    throw new IOException(message);
                }
                if(raw.length()==0)throw new IOException("Gemini OCR returned an empty server response.");
                JSONObject response=new JSONObject(raw.toString());
                String extracted=response.optString("text",null);
                if(extracted==null||extracted.trim().isEmpty())throw new IOException("Gemini returned an empty OCR result.");
                return new OcrResult(extracted,response.optString("provider","gemini"),response.optString("model","gemini-3.5-flash-lite"));
            } catch(IOException error){
                lastError=error;
                if(attempt<2 && (error.getMessage()==null || error.getMessage().contains("timeout") || error.getMessage().contains("Could not reach"))){
                    Thread.sleep(1200L*(attempt+1));
                    continue;
                }
                throw error;
            } finally {
                if(connection!=null)connection.disconnect();
            }
        }
        throw lastError==null?new IOException("Gemini OCR failed after retries."):lastError;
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