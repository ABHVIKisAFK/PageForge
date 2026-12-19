package com.pageforge.capture;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.widget.EditText;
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
        TextView intro=text("Import a PDF or image. Gemini visual OCR reads handwriting, equations and scanned pages, with Groq and offline ML Kit fallbacks.",14,0xff7e6c5e,false);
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
        Button reviewText=button("Review / edit extracted text",false);
        LinearLayout.LayoutParams reviewParams=wrap();reviewParams.topMargin=dp(10);root.addView(reviewText,reviewParams);
        reviewText.setOnClickListener(v->reviewExtractedText());
        Button exportStyled=button("Export organised PDF",false);
        LinearLayout.LayoutParams exportParams=wrap();exportParams.topMargin=dp(8);root.addView(exportStyled,exportParams);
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
            status.setText("Ready. Gemini visual OCR is primary, Groq is the server fallback, and ML Kit works offline.");
            askButton.setEnabled(false);
        }
    }

    private void startOcr() {
        if(running)return;
        if(selected==null){Toast.makeText(this,"Choose a PDF or image first.",Toast.LENGTH_SHORT).show();return;}
        running=true;runButton.setEnabled(false);runButton.setText("Reading…");askButton.setEnabled(false);
        status.setText("Sending each page to Gemini for visual OCR. Groq and offline ML Kit are automatic fallbacks.");
        Uri input=selected;
        worker.execute(()->{
            TextRecognizer recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            StringBuilder all=new StringBuilder();
            boolean aiUsed=false;
            boolean geminiUsed=false;
            boolean groqUsed=false;
            try {
                String type=getContentResolver().getType(input);
                if("application/pdf".equals(type) || input.toString().toLowerCase().endsWith(".pdf")) {
                    try(ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(input,"r");
                        PdfRenderer pdf=fd==null?null:new PdfRenderer(fd)) {
                        if(pdf==null)throw new IllegalStateException("Android could not open this PDF.");
                        int count=Math.min(pdf.getPageCount(),MAX_PDF_PAGES);
                        for(int n=0;n<count;n++){
                            try(PdfRenderer.Page page=pdf.openPage(n)){
                                float scale=Math.min(3.0f,216f/72f);
                                Bitmap bitmap=Bitmap.createBitmap(Math.max(1,(int)(page.getWidth()*scale)),Math.max(1,(int)(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
                                bitmap.eraseColor(Color.WHITE);
                                page.render(bitmap,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                                OcrResult aiResult=requestAiOcr(bitmap);
                                String pageText=aiResult==null?null:aiResult.text;
                                if(pageText!=null&&!pageText.trim().isEmpty()){
                                    aiUsed=true;
                                    if("gemini".equals(aiResult.provider))geminiUsed=true;
                                    if("groq".equals(aiResult.provider))groqUsed=true;
                                }
                                if(pageText==null||pageText.trim().isEmpty()){
                                    Text local=Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap,0)));
                                    pageText=formatLocalText(local);
                                }
                                all.append("## Page ").append(n+1).append("\n\n").append(pageText).append("\n\n");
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
                    OcrResult aiResult=requestAiOcr(bitmap);
                    String pageText=aiResult==null?null:aiResult.text;
                    if(pageText!=null&&!pageText.trim().isEmpty()){
                        aiUsed=true;
                        if("gemini".equals(aiResult.provider))geminiUsed=true;
                        if("groq".equals(aiResult.provider))groqUsed=true;
                    }
                    if(pageText==null||pageText.trim().isEmpty()){
                        Text local=Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap,0)));
                        pageText=local.getText();
                    }
                    all.append("## Page 1\n\n").append(pageText);
                    bitmap.recycle();
                }
                final boolean usedAi=aiUsed;
                final boolean usedGemini=geminiUsed;
                final boolean usedGroq=groqUsed;
                String extracted=all.toString().trim();
                if(extracted.isEmpty())throw new IllegalStateException("No readable text found. Try a clearer scan or image.");
                getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",extracted).apply();
                main.post(()->{result.setText(extracted);String provider=usedGemini&&usedGroq?"Gemini and Groq":usedGemini?"Gemini":usedGroq?"Groq":"on-device ML Kit";status.setText("Extraction complete using "+provider+" OCR, with offline fallback. Text saved locally.");runButton.setText("Extract again");runButton.setEnabled(true);askButton.setEnabled(true);running=false;});
            } catch(Exception e) {
                main.post(()->{status.setText("OCR failed: "+(e.getMessage()==null?"Unknown error":e.getMessage()));runButton.setText("Try again");runButton.setEnabled(true);running=false;});
            } finally { recognizer.close(); }
        });
    }


    private String formatLocalText(Text recognized) {
        StringBuilder formatted=new StringBuilder();
        for(Text.TextBlock block:recognized.getTextBlocks()) {
            StringBuilder paragraph=new StringBuilder();
            for(Text.Line line:block.getLines()) {
                String value=line.getText()==null?"":line.getText().trim();
                if(value.isEmpty())continue;
                if(paragraph.length()>0)paragraph.append(' ');
                paragraph.append(value);
            }
            String value=paragraph.toString().trim();
            if(value.isEmpty())continue;
            if(formatted.length()>0)formatted.append("\n\n");
            String upper=value.toUpperCase(java.util.Locale.ROOT);
            if(value.length()<75 && value.length()>2 && upper.equals(value) && value.matches(".*[A-Z].*")) {
                formatted.append("### ").append(value);
            } else if(value.matches("^[-•▪]\\s+.*")) {
                formatted.append("- ").append(value.replaceFirst("^[-•▪]\\s+",""));
            } else if(value.matches("^\\d+[.)]\\s+.*")) {
                formatted.append(value);
            } else {
                formatted.append(value);
            }
        }
        return formatted.toString();
    }

    private void reviewExtractedText() {
        String current=result.getText().toString();
        if(current.isEmpty() || current.equals("Your extracted text will appear here.")) {
            Toast.makeText(this,"Extract a page first.",Toast.LENGTH_SHORT).show();return;
        }
        EditText editor=new EditText(this);
        editor.setText(current);
        editor.setTextSize(14);
        editor.setTextColor(PageForgeStyle.primaryText(this));
        editor.setTypeface(PageForgeStyle.typeface(this,0));
        editor.setGravity(android.view.Gravity.TOP);
        editor.setMinLines(12);
        editor.setPadding(dp(12),dp(12),dp(12),dp(12));
        editor.setBackground(round(PageForgeStyle.surface(this),dp(12)));
        ScrollView scroll=new ScrollView(this);
        scroll.setPadding(dp(4),dp(4),dp(4),dp(4));
        scroll.addView(editor);
        new AlertDialog.Builder(this)
                .setTitle("Review extracted text")
                .setMessage("Correct any uncertain words or layout before exporting.")
                .setView(scroll)
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Save corrections",(dialog,which)->{
                    String corrected=editor.getText().toString();
                    result.setText(corrected);
                    getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("last_ocr_text",corrected).apply();
                    status.setText("Corrections saved locally. Export when ready.");
                }).show();
    }

    private void exportStyledPdf() {
        String content=result.getText().toString().trim();
        if(content.isEmpty() || content.equals("Your extracted text will appear here.")) {
            Toast.makeText(this,"Extract some text first.",Toast.LENGTH_SHORT).show();return;
        }
        PdfDocument document=new PdfDocument();
        String fontPath=getSharedPreferences("pageforge",MODE_PRIVATE).getString("ocr_font_path",
                getSharedPreferences("pageforge",MODE_PRIVATE).getString("custom_font_path",""));
        try {
            android.graphics.Typeface regular=fontPath.isEmpty()?PageForgeStyle.typeface(this,0):android.graphics.Typeface.createFromFile(fontPath);
            android.graphics.Typeface bold=fontPath.isEmpty()?PageForgeStyle.typeface(this,1):android.graphics.Typeface.create(regular,android.graphics.Typeface.BOLD);
            final int pageWidth=595,pageHeight=842,left=48,right=48,top=54,bottom=790;
            Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(Color.BLACK);paint.setTypeface(regular);paint.setTextSize(10.5f);
            int pageNumber=1;
            PdfDocument.Page page=document.startPage(new PdfDocument.PageInfo.Builder(pageWidth,pageHeight,pageNumber).create());
            Canvas canvas=page.getCanvas();
            float y=top;
            String[] sourceLines=content.replace("\r","").split("\n",-1);
            for(String raw:sourceLines) {
                String line=raw.trim();
                if(line.isEmpty()){y+=7f;continue;}
                if(line.matches("\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?"))continue;
                boolean h1=line.startsWith("# ");
                boolean h2=line.startsWith("## ");
                boolean h3=line.startsWith("### ");
                boolean heading=h1||h2||h3;
                boolean bullet=line.matches("^[-*+]\\s+.*");
                boolean numbered=line.matches("^\\d+[.)]\\s+.*");
                boolean table=line.startsWith("|")&&line.endsWith("|");
                String text=line;
                if(h1)text=line.substring(2).trim();
                else if(h2)text=line.substring(3).trim();
                else if(h3)text=line.substring(4).trim();
                else if(bullet)text="•  "+line.substring(2).trim();
                if(heading){paint.setTypeface(bold);paint.setTextSize(h1?19f:h2?15f:12.5f);y+=5f;}
                else {paint.setTypeface(regular);paint.setTextSize(table?8.5f:10.5f);}
                float indent=bullet?12f:numbered?10f:0f;
                if(table) {
                    String[] cells=text.substring(1,text.length()-1).split("\\|",-1);
                    float cellWidth=(pageWidth-left-right)/Math.max(1,cells.length);
                    float rowHeight=23f;
                    if(y+rowHeight>bottom){document.finishPage(page);pageNumber++;page=document.startPage(new PdfDocument.PageInfo.Builder(pageWidth,pageHeight,pageNumber).create());canvas=page.getCanvas();y=top;}
                    paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(0.5f);
                    canvas.drawRect(left,y-14,left+pageWidth-left-right,y+rowHeight-7,paint);
                    paint.setStyle(Paint.Style.FILL);
                    for(int i=0;i<cells.length;i++){
                        float x=left+i*cellWidth;
                        canvas.drawText(cells[i].trim(),x+5,y+3,paint);
                        if(i>0){paint.setStyle(Paint.Style.STROKE);canvas.drawLine(x,y-14,x,y+rowHeight-7,paint);paint.setStyle(Paint.Style.FILL);}
                    }
                    y+=rowHeight;
                    continue;
                }
                float available=pageWidth-left-right-indent;
                java.util.ArrayList<String> wrapped=new java.util.ArrayList<>();
                StringBuilder current=new StringBuilder();
                for(String word:text.split("\\s+")) {
                    String candidate=current.length()==0?word:current+" "+word;
                    if(paint.measureText(candidate)>available && current.length()>0){wrapped.add(current.toString());current.setLength(0);current.append(word);}
                    else {if(current.length()>0)current.append(' ');current.append(word);}
                }
                if(current.length()>0)wrapped.add(current.toString());
                float lineHeight=paint.getFontSpacing()+2f;
                for(String visualLine:wrapped) {
                    if(y+lineHeight>bottom){document.finishPage(page);pageNumber++;page=document.startPage(new PdfDocument.PageInfo.Builder(pageWidth,pageHeight,pageNumber).create());canvas=page.getCanvas();y=top;}
                    canvas.drawText(visualLine,left+indent,y,paint);y+=lineHeight;
                }
                if(heading)y+=7f;else y+=3f;
            }
            document.finishPage(page);
            String filename="PageForge-Organised-"+System.currentTimeMillis()+".pdf";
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
            Toast.makeText(this,"Organised PDF saved in Documents/PageForge/Styled and the PDF Viewer library.",Toast.LENGTH_LONG).show();
        } catch(Exception error) {
            Toast.makeText(this,"PDF export failed: "+error.getMessage(),Toast.LENGTH_LONG).show();
        } finally { document.close(); }
    }

    private static final class OcrResult {
        final String text;
        final String provider;
        OcrResult(String text,String provider){this.text=text;this.provider=provider;}
    }

    private OcrResult requestAiOcr(Bitmap bitmap){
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
            for(int attempt=0;attempt<2;attempt++){
                HttpURLConnection connection=null;
                try {
                    connection=(HttpURLConnection)new URL(PageForgeApi.OCR_URL).openConnection();
                    connection.setRequestMethod("POST");connection.setConnectTimeout(15000);connection.setReadTimeout(60000);connection.setDoOutput(true);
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
                    JSONObject response=new JSONObject(raw.toString());
                    String text=response.optString("text",null);
                    if(text==null||text.trim().isEmpty())return null;
                    return new OcrResult(text,response.optString("provider","gemini"));
                } finally {
                    if(connection!=null)connection.disconnect();
                }
            }
            return null;
        } catch(Exception error){android.util.Log.w("PageForgeOCR","Cloud OCR failed; using on-device OCR.",error);return null;}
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