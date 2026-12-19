package com.pageforge.capture;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileOutputStream;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import android.content.ContentValues;
import android.os.Environment;
import android.provider.MediaStore;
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
    private static final int PICK_OCR_FONT = 7302;
    private static final int MAX_PDF_PAGES = 1000;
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
        Button fontChoose=button("Change OCR text font (.TTF / .OTF)",false);
        LinearLayout.LayoutParams fp=wrap();fp.topMargin=dp(9);sourceCard.addView(fontChoose,fp);
        fontChoose.setOnClickListener(v->pickOcrFont());
        choose.setOnClickListener(v->pick());
        root.addView(sourceCard,withBottom(12));
        runButton=button("Extract text",true); root.addView(runButton,withBottom(10));
        status=text("Supports PDFs and common image formats. Handwriting recognition varies with image quality and writing style.",12,0xff7e6c5e,false);
        root.addView(status,withBottom(12));
        ScrollView previewScroll=new ScrollView(this);
        LinearLayout preview=card();
        preview.addView(text("EXTRACTED TEXT",10,0xffe66725,true),wrap());
        result=text("Your extracted text will appear here.",13,0xff30251d,false);
        applyOcrFont();
        LinearLayout.LayoutParams rp=wrap();rp.topMargin=dp(10);preview.addView(result,rp);
        previewScroll.addView(preview);
        root.addView(previewScroll,new LinearLayout.LayoutParams(-1,0,1f));
        Button exportStyled=button("Export OCR text as styled PDF",false);
        LinearLayout.LayoutParams exportParams=wrap();exportParams.topMargin=dp(10);root.addView(exportStyled,exportParams);
        exportStyled.setOnClickListener(v->exportStyledPdf());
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


    private void pickOcrFont() {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"font/ttf","font/otf","application/x-font-ttf","application/x-font-opentype","application/octet-stream"});
        startActivityForResult(intent,PICK_OCR_FONT);
    }

    private void applyOcrFont() {
        String path=getSharedPreferences("pageforge",MODE_PRIVATE).getString("ocr_font_path","");
        if(path.isEmpty())return;
        try { result.setTypeface(android.graphics.Typeface.createFromFile(path)); }
        catch(RuntimeException ignored) { result.setTypeface(PageForgeStyle.typeface(this,0)); }
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==PICK_OCR_FONT && resultCode==RESULT_OK && data!=null && data.getData()!=null) {
            try {
                Uri uri=data.getData();String name="ocr-font.ttf";
                try(Cursor cursor=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
                    if(cursor!=null&&cursor.moveToFirst()&&cursor.getString(0)!=null)name=cursor.getString(0);
                }
                String lower=name.toLowerCase(java.util.Locale.ROOT);
                if(!lower.endsWith(".ttf")&&!lower.endsWith(".otf"))throw new IllegalArgumentException("Choose a .ttf or .otf file.");
                File target=new File(getFilesDir(),"ocr-font"+(lower.endsWith(".otf")?".otf":".ttf"));
                try(InputStream in=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(target)) {
                    if(in==null)throw new IllegalStateException("Could not read font file.");
                    byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
                }
                android.graphics.Typeface.createFromFile(target);
                getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("ocr_font_path",target.getAbsolutePath()).apply();
                applyOcrFont();status.setText("Custom OCR text font applied.");
            } catch(Exception error) { Toast.makeText(this,"Could not load font: "+error.getMessage(),Toast.LENGTH_LONG).show(); }
            return;
        }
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
            boolean aiUsed=false;
            try {
                String type=getContentResolver().getType(input);
                if("application/pdf".equals(type) || input.toString().toLowerCase().endsWith(".pdf")) {
                    try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(input,"r");
                        PdfRenderer pdf=fd==null?null:new PdfRenderer(fd)) {
                        if(pdf==null)throw new IllegalStateException("Android could not open this PDF.");
                        int count=Math.min(pdf.getPageCount(),MAX_PDF_PAGES);
                        for(int n=0;n<count;n++){
                            try(PdfRenderer.Page page=pdf.openPage(n)){
                                float scale=Math.min(2.4f,180f/72f);
                                Bitmap bitmap=Bitmap.createBitmap(Math.max(1,(int)(page.getWidth()*scale)),Math.max(1,(int)(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                                bitmap.eraseColor(Color.WHITE);
                                page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                                String pageText=requestAiOcr(bitmap);
                                if(pageText!=null&&!pageText.trim().isEmpty())aiUsed=true;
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
                        if(pdf.getPageCount()>MAX_PDF_PAGES)all.append("\n[PageForge processed the first 1000 pages. The PDF contains more pages.]");
                    }
                } else {
                    Bitmap bitmap;
                    try(InputStream in=getContentResolver().openInputStream(input)){bitmap=BitmapFactory.decodeStream(in);}
                    if(bitmap==null)throw new IllegalStateException("Could not decode the selected image.");
                    String pageText=requestAiOcr(bitmap);
                    if(pageText!=null&&!pageText.trim().isEmpty())aiUsed=true;
                    if(pageText==null||pageText.trim().isEmpty()){
                        Text local=Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap,0)));
                        pageText=local.getText();
                    }
                    all.append("[Page 1]\n").append(pageText);
                    bitmap.recycle();
                }
                final boolean usedAi=aiUsed;
                String extracted=all.toString().trim();
                if(extracted.isEmpty())throw new IllegalStateException("No readable text found. Try a clearer scan or image.");
                getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",extracted).apply();
                main.post(()->{result.setText(extracted);status.setText("Extraction complete using "+(usedAi?"AI-assisted OCR with on-device fallback.":"on-device OCR because the AI service was unavailable.")+" Text saved locally.");runButton.setText("Extract again");runButton.setEnabled(true);askButton.setEnabled(true);running=false;});
            } catch(Exception e) {
                main.post(()->{status.setText("OCR failed: "+(e.getMessage()==null?"Unknown error":e.getMessage()));runButton.setText("Try again");runButton.setEnabled(true);running=false;});
            } finally { recognizer.close(); }
        });
    }


    private void exportStyledPdf() {
        String content=result.getText().toString().trim();
        if(content.isEmpty() || content.equals("Your extracted text will appear here.")) {
            Toast.makeText(this,"Extract some text first.",Toast.LENGTH_SHORT).show();return;
        }
        PdfDocument document=new PdfDocument();
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.BLACK);paint.setTextSize(11f);
        String fontPath=getSharedPreferences("pageforge",MODE_PRIVATE).getString("ocr_font_path",
                getSharedPreferences("pageforge",MODE_PRIVATE).getString("custom_font_path",""));
        try {
            if(!fontPath.isEmpty())paint.setTypeface(android.graphics.Typeface.createFromFile(fontPath));
            else paint.setTypeface(PageForgeStyle.typeface(this,0));
            final int pageWidth=595,pageHeight=842,left=48,right=48,top=58,bottom=52;
            float lineHeight=paint.getFontSpacing()+3f;
            java.util.ArrayList<String> lines=new java.util.ArrayList<>();
            for(String paragraph:content.split("\\n",-1)) {
                if(paragraph.isEmpty()){lines.add("");continue;}
                StringBuilder line=new StringBuilder();
                for(String word:paragraph.split(" ")) {
                    String candidate=line.length()==0?word:line.toString()+" "+word;
                    if(paint.measureText(candidate)>pageWidth-left-right && line.length()>0) {
                        lines.add(line.toString());line.setLength(0);line.append(word);
                    } else { if(line.length()>0)line.append(' ');line.append(word); }
                }
                if(line.length()>0)lines.add(line.toString());
            }
            int linesPerPage=Math.max(1,(int)((pageHeight-top-bottom)/lineHeight));
            int pageCount=(lines.size()+linesPerPage-1)/linesPerPage;
            for(int p=0;p<pageCount;p++) {
                PdfDocument.PageInfo info=new PdfDocument.PageInfo.Builder(pageWidth,pageHeight,p+1).create();
                PdfDocument.Page page=document.startPage(info);
                Canvas canvas=page.getCanvas();
                float y=top;
                int end=Math.min(lines.size(),(p+1)*linesPerPage);
                for(int i=p*linesPerPage;i<end;i++){canvas.drawText(lines.get(i),left,y,paint);y+=lineHeight;}
                document.finishPage(page);
            }
            String filename="PageForge-Styled-"+System.currentTimeMillis()+".pdf";
            ContentValues values=new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME,filename);
            values.put(MediaStore.MediaColumns.MIME_TYPE,"application/pdf");
            values.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOCUMENTS+"/PageForge/Styled");
            Uri output=getContentResolver().insert(MediaStore.Files.getContentUri("external"),values);
            if(output==null)throw new IllegalStateException("Could not create the output PDF.");
            try(OutputStream stream=getContentResolver().openOutputStream(output)) {
                if(stream==null)throw new IllegalStateException("Could not write the output PDF.");
                document.writeTo(stream);
            }
            Toast.makeText(this,"Styled PDF saved in Documents/PageForge/Styled and the PDF Viewer library.",Toast.LENGTH_LONG).show();
        } catch(Exception error) {
            Toast.makeText(this,"PDF export failed: "+error.getMessage(),Toast.LENGTH_LONG).show();
        } finally { document.close(); }
    }

    private String requestAiOcr(Bitmap bitmap){
        try {
            Bitmap scaled=bitmap;
            int max=1800;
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
            for(int attempt=0;attempt<2;attempt++){
                HttpURLConnection connection=null;
                try {
                    connection=(HttpURLConnection)new URL(PageForgeApi.OCR_URL).openConnection();
                    connection.setRequestMethod("POST");connection.setConnectTimeout(15000);connection.setReadTimeout(35000);connection.setDoOutput(true);
                    connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
                    try(OutputStream out=connection.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
                    int code=connection.getResponseCode();
                    if(code==429&&attempt==0){
                        int retrySeconds=60;
                        try{String header=connection.getHeaderField("Retry-After");if(header!=null)retrySeconds=Math.max(1,Math.min(60,Integer.parseInt(header.trim())));}catch(Exception ignored){}
                        android.util.Log.i("PageForgeOCR","OCR rate limit reached; retrying after "+retrySeconds+" seconds.");
                        main.post(()->status.setText("AI is busy. Waiting briefly before retrying this page…"));
                        connection.disconnect();
                        connection=null;
                        Thread.sleep(retrySeconds*1000L);
                        continue;
                    }
                    InputStream stream=code>=200&&code<300?connection.getInputStream():connection.getErrorStream();
                    if(stream==null)return null;
                    StringBuilder raw=new StringBuilder();try(BufferedReader reader=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){String line;while((line=reader.readLine())!=null)raw.append(line);}
                    if(code<200||code>=300){android.util.Log.w("PageForgeOCR","AI OCR unavailable ("+code+"): "+raw);return null;}
                    return new JSONObject(raw.toString()).optString("text",null);
                } finally {
                    if(connection!=null)connection.disconnect();
                }
            }
            return null;
        } catch(Exception error){android.util.Log.w("PageForgeOCR","AI OCR failed; using on-device OCR.",error);return null;}
    }

    @Override protected void onDestroy(){super.onDestroy();worker.shutdownNow();}
    private Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(PageForgeStyle.font(this,14));b.setTextColor(primary?Color.WHITE:PageForgeStyle.primaryText(this));b.setBackground(round(primary?0xffe65b1f:PageForgeStyle.surface(this),dp(15)));return b;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(PageForgeStyle.font(this,size));t.setTextColor(color==0xff30251d?PageForgeStyle.primaryText(this):color==0xff7e6c5e?PageForgeStyle.mutedText(this):color);t.setTypeface(PageForgeStyle.typeface(this,bold?1:0));t.setLineSpacing(dp(3),1f);return t;}
    private LinearLayout card(){LinearLayout c=new LinearLayout(this);c.setOrientation(1);c.setPadding(dp(16),dp(16),dp(16),dp(16));c.setBackground(round(PageForgeStyle.surface(this),dp(18)));return c;}
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);d.setStroke(dp(1),PageForgeStyle.stroke(this));return d;}
    private LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(-1,-2);}
    private LinearLayout.LayoutParams withBottom(int n){LinearLayout.LayoutParams p=wrap();p.bottomMargin=dp(n);return p;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
}