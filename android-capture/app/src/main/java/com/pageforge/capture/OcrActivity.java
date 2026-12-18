package com.pageforge.capture;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.graphics.pdf.PdfRenderer;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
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

import java.io.ByteArrayOutputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class OcrActivity extends Activity {
    private static final int PICK_DOCUMENT = 7301;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextView source, result, status;
    private Button runButton, askButton;
    private CheckBox enhancedOcr;
    private Uri selected;
    private volatile boolean running;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18),dp(20),dp(18),dp(18));
        root.setBackground(PageForgeStyle.backgroundDrawable(this));
        TextView eyebrow = text("PAGEFORGE  /  OCR",11,0xffe66725,true);
        root.addView(eyebrow);
        TextView title = text("Turn pages into text.",28,0xff30251d,true);
        LinearLayout.LayoutParams tp=wrap(); tp.topMargin=dp(8); root.addView(title,tp);
        TextView intro=text("Import a PDF or image. PageForge reads it on this device and keeps page labels for the AI Reader.",14,0xff7e6c5e,false);
        LinearLayout.LayoutParams ip=wrap(); ip.topMargin=dp(7); ip.bottomMargin=dp(16); root.addView(intro,ip);
        LinearLayout sourceCard=card();
        source=text("No document selected.",13,0xff7e6c5e,false);
        Button choose=button("Choose PDF or image",false);
        sourceCard.addView(choose,wrap()); LinearLayout.LayoutParams sp=wrap();sp.topMargin=dp(9);sourceCard.addView(source,sp);
        choose.setOnClickListener(v->pick());
        root.addView(sourceCard,withBottom(12));
        runButton=button("Extract text",true); root.addView(runButton,withBottom(10));
        status=text("Supports PDFs and common image formats. Handwriting recognition varies with image quality and writing style.",12,0xff7e6c5e,false);
        root.addView(status,withBottom(8));
        enhancedOcr=new CheckBox(this);
        enhancedOcr.setText("Enhanced handwriting OCR (uses PageForge AI)");
        enhancedOcr.setTextColor(PageForgeStyle.primaryText(this));
        enhancedOcr.setTextSize(PageForgeStyle.font(this,13));
        enhancedOcr.setButtonTintList(android.content.res.ColorStateList.valueOf(0xffe66725));
        root.addView(enhancedOcr,withBottom(2));
        TextView cloudNote=text("Optional: sends each page image over HTTPS to PageForge's Groq vision service. Leave unchecked for fully on-device OCR.",11,0xff7e6c5e,false);
        root.addView(cloudNote,withBottom(10));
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
            status.setText("Ready to extract. Processing stays on this device.");
            askButton.setEnabled(false);
        }
    }

    private void startOcr() {
        if(running)return;
        if(selected==null){Toast.makeText(this,"Choose a PDF or image first.",Toast.LENGTH_SHORT).show();return;}
        running=true;runButton.setEnabled(false);runButton.setText("Reading…");askButton.setEnabled(false);
        status.setText(enhancedOcr.isChecked()?"Sending page images to PageForge AI for enhanced recognition.":"Enhancing pages and extracting text on this device.");
        Uri input=selected;
        final boolean useEnhanced=enhancedOcr.isChecked();
        worker.execute(()->{
            TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            StringBuilder all=new StringBuilder();
            try {
                String type=getContentResolver().getType(input);
                if("application/pdf".equals(type) || input.toString().toLowerCase().endsWith(".pdf")) {
                    try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(input,"r");
                        PdfRenderer pdf=fd==null?null:new PdfRenderer(fd)) {
                        if(pdf==null)throw new IllegalStateException("Android could not open this PDF.");
                        int count=Math.min(pdf.getPageCount(),40);
                        for(int n=0;n<count;n++){
                            try(PdfRenderer.Page page=pdf.openPage(n)){
                                float scale=Math.min(240f/72f,Math.min(2600f/page.getWidth(),3400f/page.getHeight()));
                                Bitmap bitmap=Bitmap.createBitmap(Math.max(1,(int)(page.getWidth()*scale)),Math.max(1,(int)(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                                bitmap.eraseColor(Color.WHITE);
                                page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                                Bitmap enhanced=enhanceForOcr(bitmap);
                                String pageText;
                                if(useEnhanced) pageText=recognizeWithVision(enhanced,n+1);
                                else pageText=Tasks.await(recognizer.process(InputImage.fromBitmap(enhanced,0))).getText();
                                enhanced.recycle();
                                all.append("[Page ").append(n+1).append("]\n").append(pageText).append("\n\n");
                                bitmap.recycle();
                                final int progress=n+1, total=count;
                                main.post(()->status.setText("Reading page "+progress+" of "+total+"…"));
                            }
                        }
                        if(pdf.getPageCount()>40)all.append("\n[Only the first 40 pages were processed. Split the PDF to process the rest.]");
                    }
                } else {
                    Bitmap original=decodeImage(input);
                    if(original==null)throw new IllegalStateException("Could not decode this image. Try PNG or JPEG.");
                    Bitmap enhanced=enhanceForOcr(original);
                    String pageText;
                    if(useEnhanced) pageText=recognizeWithVision(enhanced,1);
                    else pageText=Tasks.await(recognizer.process(InputImage.fromBitmap(enhanced,0))).getText();
                    enhanced.recycle();
                    original.recycle();
                    all.append("[Page 1]\n").append(pageText);
                }
                String extracted=all.toString().trim();
                if(extracted.isEmpty())throw new IllegalStateException("No readable text found. Try a clearer scan or image.");
                getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",extracted).apply();
                main.post(()->{result.setText(extracted);status.setText(useEnhanced?"Enhanced extraction complete. Page images were processed by PageForge AI.":"Extraction complete. Text saved locally for the AI Reader.");runButton.setText("Extract again");runButton.setEnabled(true);askButton.setEnabled(true);running=false;});
            } catch(Exception e) {
                main.post(()->{status.setText("OCR failed: "+(e.getMessage()==null?"Unknown error":e.getMessage()));runButton.setText("Try again");runButton.setEnabled(true);running=false;});
            } finally { recognizer.close(); }
        });
    }

    private Bitmap decodeImage(Uri uri) throws Exception {
        BitmapFactory.Options bounds=new BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
            if(in==null)return null;
            BitmapFactory.decodeStream(in,null,bounds);
        }
        if(bounds.outWidth<=0||bounds.outHeight<=0)return null;
        int sample=1;
        while(bounds.outWidth/sample>2800||bounds.outHeight/sample>3600)sample*=2;
        BitmapFactory.Options options=new BitmapFactory.Options();
        options.inSampleSize=sample;
        options.inPreferredConfig=Bitmap.Config.ARGB_8888;
        try(java.io.InputStream in=getContentResolver().openInputStream(uri)){
            return in==null?null:BitmapFactory.decodeStream(in,null,options);
        }
    }

    private String recognizeWithVision(Bitmap bitmap,int pageNumber) throws Exception {
        String saved=getSharedPreferences("pageforge",MODE_PRIVATE).getString("ai_endpoint","");
        String endpoint=(saved.isEmpty()?BuildConfig.PAGEFORGE_AI_URL:saved).trim().replaceAll("/+$","");
        if(!endpoint.startsWith("https://"))throw new IllegalStateException("Set the PageForge AI Worker URL in the AI tab before using enhanced OCR.");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG,76,bytes);
        String dataUrl="data:image/jpeg;base64,"+Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP);
        HttpURLConnection connection=(HttpURLConnection)new URL(endpoint+"/v1/ocr").openConnection();
        try{
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(90000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
            JSONObject body=new JSONObject();
            body.put("imageData",dataUrl);
            body.put("pageNumber",pageNumber);
            try(OutputStream output=connection.getOutputStream()){
                output.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
            int code=connection.getResponseCode();
            java.io.InputStream stream=code>=200&&code<300?connection.getInputStream():connection.getErrorStream();
            StringBuilder response=new StringBuilder();
            try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){
                String line;while((line=reader.readLine())!=null)response.append(line);
            }
            JSONObject result=new JSONObject(response.toString());
            if(code<200||code>=300)throw new IllegalStateException(result.optString("error","Enhanced OCR failed (HTTP "+code+")."));
            String text=result.optString("text","").trim();
            if(text.isEmpty())throw new IllegalStateException("The enhanced OCR service returned no text.");
            return text;
        }finally{connection.disconnect();}
    }

    // Normalises paper/background contrast without hard-thresholding thin pen strokes.
    private Bitmap enhanceForOcr(Bitmap source) {
        int width=source.getWidth(),height=source.getHeight();
        int[] pixels=new int[width*height];
        source.getPixels(pixels,0,width,0,0,width,height);
        int[] histogram=new int[256];
        for(int color:pixels){
            int gray=(int)(0.299*Color.red(color)+0.587*Color.green(color)+0.114*Color.blue(color));
            histogram[Math.max(0,Math.min(255,gray))]++;
        }
        int total=pixels.length, lowTarget=(int)(total*0.02), highTarget=(int)(total*0.98);
        int cumulative=0,low=0,high=255;
        for(int i=0;i<256;i++){cumulative+=histogram[i];if(cumulative>=lowTarget){low=i;break;}}
        cumulative=0;
        for(int i=0;i<256;i++){cumulative+=histogram[i];if(cumulative>=highTarget){high=i;break;}}
        if(high-low<24){low=0;high=255;}
        float range=Math.max(1,high-low);
        for(int i=0;i<pixels.length;i++){
            int color=pixels[i];
            int gray=(int)(0.299*Color.red(color)+0.587*Color.green(color)+0.114*Color.blue(color));
            int adjusted=Math.max(0,Math.min(255,Math.round((gray-low)*255f/range)));
            pixels[i]=Color.rgb(adjusted,adjusted,adjusted);
        }
        Bitmap output=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        output.setPixels(pixels,0,width,0,0,width,height);
        return output;
    }

    @Override protected void onDestroy(){super.onDestroy();worker.shutdownNow();}
    private Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(PageForgeStyle.font(this,14));b.setTextColor(primary?Color.WHITE:(PageForgeStyle.dark(this)?0xffffc49d:0xffb14d1d));b.setTypeface(PageForgeStyle.typeface(this,android.graphics.Typeface.BOLD));b.setBackground(round(primary?0xffe65b1f:(PageForgeStyle.dark(this)?0xff493326:0xffffead9),dp(15)));return b;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(PageForgeStyle.font(this,size));t.setTextColor(color==0xff30251d?PageForgeStyle.primaryText(this):color==0xff7e6c5e?PageForgeStyle.mutedText(this):color);t.setTypeface(PageForgeStyle.typeface(this,bold?1:0));t.setLineSpacing(dp(3),1f);return t;}
    private LinearLayout card(){LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(16),dp(16),dp(16),dp(16));c.setBackground(round(PageForgeStyle.surface(this),dp(18)));return c;}
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);d.setStroke(dp(1),PageForgeStyle.stroke(this));return d;}
    private LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(-1,-2);}
    private LinearLayout.LayoutParams withBottom(int n){LinearLayout.LayoutParams p=wrap();p.bottomMargin=dp(n);return p;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
}