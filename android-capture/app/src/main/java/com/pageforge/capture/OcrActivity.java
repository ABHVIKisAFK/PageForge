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

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.InputStream;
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
        TextView intro=text("Import a PDF or image. AI-assisted OCR handles handwriting and scanned pages when connected, with page labels preserved for the AI Reader.",14,0xff7e6c5e,false);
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
            status.setText("Ready. PageForge AI will assist with handwriting and difficult pages. On-device OCR is the fallback.");
            askButton.setEnabled(false);
        }
    }

    private void startOcr() {
        if(running)return;
        if(selected==null){Toast.makeText(this,"Choose a PDF or image first.",Toast.LENGTH_SHORT).show();return;}
        running=true;runButton.setEnabled(false);runButton.setText("Reading…");askButton.setEnabled(false);
        status.setText("Connecting to PageForge AI for handwriting OCR. On-device OCR is the fallback if the service is unavailable.");
        Uri input=selected;
        worker.execute(()->{
            TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            StringBuilder all=new StringBuilder();
            boolean geminiUsed=false;
            boolean groqUsed=false;
            try {
                String type=getContentResolver().getType(input);
                if("application/pdf".equals(type) || input.toString().toLowerCase().endsWith(".pdf")) {
                    try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(input,"r");
                        PdfRenderer pdf=fd==null?null:new PdfRenderer(fd)) {
                        if(pdf==null)throw new IllegalStateException("Android could not open this PDF.");
                        int count=Math.min(pdf.getPageCount(),40);
                        for(int n=0;n<count;n++){
                            try(PdfRenderer.Page page=pdf.openPage(n)){
                                float scale=Math.min(3.0f,216f/72f);
                                Bitmap bitmap=Bitmap.createBitmap(Math.max(1,(int)(page.getWidth()*scale)),Math.max(1,(int)(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                                bitmap.eraseColor(Color.WHITE);
                                page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                                OcrResult aiResult=requestAiOcr(bitmap);
                                String pageText=aiResult==null?null:aiResult.text;
                                if(pageText!=null&&!pageText.trim().isEmpty()){
                                    if("gemini".equals(aiResult.provider))geminiUsed=true;
                                    if("groq".equals(aiResult.provider))groqUsed=true;
                                }
                                if(pageText==null||pageText.trim().isEmpty()){
                                    Text local=Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap,0)));
                                    pageText=local.getText();
                                }
                                all.append("[Page ").append(n+1).append("]\n").append(pageText).append("\n\n");
                                bitmap.recycle();
                                final int progress=n+1, total=count;
                                main.post(()->status.setText("Reading page "+progress+" of "+total+"…"));
                            }
                        }
                        if(pdf.getPageCount()>40)all.append("\n[Only the first 40 pages were processed. Split the PDF to process the rest.]");
                    }
                } else {
                    Bitmap bitmap;
                    try(InputStream in=getContentResolver().openInputStream(input)){bitmap=BitmapFactory.decodeStream(in);}
                    if(bitmap==null)throw new IllegalStateException("Could not decode the selected image.");
                    OcrResult aiResult=requestAiOcr(bitmap);
                    String pageText=aiResult==null?null:aiResult.text;
                    if(pageText!=null&&!pageText.trim().isEmpty()){
                        if("gemini".equals(aiResult.provider))geminiUsed=true;
                        if("groq".equals(aiResult.provider))groqUsed=true;
                    }
                    if(pageText==null||pageText.trim().isEmpty()){
                        Text local=Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap,0)));
                        pageText=local.getText();
                    }
                    all.append("[Page 1]\n").append(pageText);
                    bitmap.recycle();
                }
                final boolean usedGemini=geminiUsed;
                final boolean usedGroq=groqUsed;
                String extracted=all.toString().trim();
                if(extracted.isEmpty())throw new IllegalStateException("No readable text found. Try a clearer scan or image.");
                getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",extracted).apply();
                main.post(()->{result.setText(extracted);String provider=usedGemini&&usedGroq?"Gemini and Groq":usedGemini?"Gemini":usedGroq?"Groq":"on-device ML Kit";
                status.setText("Extraction complete using "+provider+" OCR. Text saved locally.");runButton.setText("Extract again");runButton.setEnabled(true);askButton.setEnabled(true);running=false;});
            } catch(Exception e) {
                main.post(()->{status.setText("OCR failed: "+(e.getMessage()==null?"Unknown error":e.getMessage()));runButton.setText("Try again");runButton.setEnabled(true);running=false;});
            } finally { recognizer.close(); }
        });
    }


    private static final class OcrResult {
        final String text;
        final String provider;
        OcrResult(String text,String provider){this.text=text;this.provider=provider;}
    }

    private OcrResult requestAiOcr(Bitmap bitmap){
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
            if(bytes.size()>2700000)return null;
            String encoded=Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
            JSONObject body=new JSONObject();body.put("image","data:image/jpeg;base64,"+encoded);body.put("mimeType","image/jpeg");
            connection=(HttpURLConnection)new URL(PageForgeApi.OCR_URL).openConnection();
            connection.setRequestMethod("POST");connection.setConnectTimeout(20000);connection.setReadTimeout(65000);connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
            try(OutputStream out=connection.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            int code=connection.getResponseCode();InputStream stream=code>=200&&code<300?connection.getInputStream():connection.getErrorStream();
            if(stream==null)return null;
            StringBuilder raw=new StringBuilder();try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null)raw.append(line);}
            if(code<200||code>=300){android.util.Log.w("PageForgeOCR","AI OCR unavailable ("+code+"): "+raw);return null;}
            JSONObject response=new JSONObject(raw.toString());
            String text=response.optString("text",null);
            if(text==null||text.trim().isEmpty())return null;
            return new OcrResult(text,response.optString("provider","gemini"));
        } catch(Exception error){android.util.Log.w("PageForgeOCR","AI OCR failed; using on-device OCR.",error);return null;}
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