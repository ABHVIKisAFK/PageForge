package com.pageforge.capture;

import android.app.Activity;
import android.content.ContentValues;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfDocument;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class TextPdfReconstructionActivity extends Activity {
    private static final int PAGE_W=595, PAGE_H=842, LEFT=54, RIGHT=54, TOP=58, BOTTOM=58;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private TextView preview,status;
    private Button exportButton;
    private Spinner fontSpinner;
    private String extracted="";

    private static final class Block {
        static final int TITLE=0, HEADING=1, PARAGRAPH=2, NUMBERED=3, BULLET=4, EQUATION=5, TABLE=6, RULE=7;
        final int type;
        final String text;
        final List<String[]> rows;
        Block(int type,String text){this.type=type;this.text=text;this.rows=null;}
        Block(List<String[]> rows){this.type=TABLE;this.text="";this.rows=rows;}
    }
    private static final class PageState {
        PdfDocument.Page page;
        Canvas canvas;
        float y;
        int number;
    }

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        extracted=getSharedPreferences("pageforge",MODE_PRIVATE).getString("last_ocr_text","");
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(PageForgeStyle.backgroundDrawable(this));
        root.setPadding(dp(18),dp(12),dp(18),dp(14));

        TextView brand=text("PageForge",22,PageForgeStyle.primaryText(this),true);
        brand.setGravity(Gravity.CENTER);
        root.addView(brand,new LinearLayout.LayoutParams(-1,dp(38)));
        TextView title=text("Reconstruct PDF",25,PageForgeStyle.primaryText(this),true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp=wrap();tp.topMargin=dp(4);root.addView(title,tp);
        TextView intro=text("Turn extracted text into a clean, searchable PDF with proper headings, lists, spacing and mathematical notation.",13,PageForgeStyle.mutedText(this),false);
        intro.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ip=wrap();ip.topMargin=dp(6);ip.bottomMargin=dp(12);root.addView(intro,ip);

        LinearLayout fontRow=new LinearLayout(this);
        fontRow.setOrientation(LinearLayout.HORIZONTAL);
        fontRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView fontLabel=text("Extracted text font",13,PageForgeStyle.primaryText(this),true);
        fontRow.addView(fontLabel,new LinearLayout.LayoutParams(0,dp(44),1f));
        List<String> fonts=new ArrayList<>();
        fonts.add("Hubhead");
        fonts.add("Serif");
        fonts.add("Sans");
        fonts.add("Monospace");
        if(PageForgeStyle.hasCustomFont(this))fonts.add("Imported font");
        fontSpinner=new Spinner(this);
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_spinner_item,fonts){
            @Override public android.view.View getView(int position,android.view.View convert,android.view.ViewGroup parent){
                TextView v=(TextView)super.getView(position,convert,parent);
                v.setTextColor(PageForgeStyle.primaryText(TextPdfReconstructionActivity.this));
                v.setTypeface(PageForgeStyle.typeface(TextPdfReconstructionActivity.this,Typeface.NORMAL));
                return v;
            }
            @Override public android.view.View getDropDownView(int position,android.view.View convert,android.view.ViewGroup parent){
                TextView v=(TextView)super.getDropDownView(position,convert,parent);
                v.setTextColor(PageForgeStyle.primaryText(TextPdfReconstructionActivity.this));
                v.setBackgroundColor(PageForgeStyle.surface(TextPdfReconstructionActivity.this));
                v.setTypeface(PageForgeStyle.typeface(TextPdfReconstructionActivity.this,Typeface.NORMAL));
                v.setPadding(dp(12),dp(10),dp(12),dp(10));
                return v;
            }
        };
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        fontSpinner.setBackground(round(PageForgeStyle.surface(this),dp(12)));
        fontSpinner.setAdapter(adapter);
        fontRow.addView(fontSpinner,new LinearLayout.LayoutParams(dp(150),dp(44)));
        root.addView(fontRow,withBottom(10));
        String saved=getSharedPreferences("pageforge",MODE_PRIVATE).getString("extracted_font","hubhead");
        int selected=saved.equals("serif")?1:saved.equals("sans")?2:saved.equals("mono")?3:saved.equals("custom")&&fonts.size()>4?4:0;
        fontSpinner.setSelection(Math.min(selected,fonts.size()-1));

        ScrollView scroll=new ScrollView(this);
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18),dp(18),dp(18),dp(18));
        card.setBackground(round(PageForgeStyle.surface(this),dp(18)));
        TextView previewLabel=text("DOCUMENT PREVIEW",10,0xffe66725,true);
        card.addView(previewLabel,wrap());
        preview=text(extracted.isEmpty()?"No extracted text is saved yet. Run OCR first, then return here.":prettyPreview(extracted),14,PageForgeStyle.primaryText(this),false);
        preview.setTypeface(PageForgeStyle.extractedTypeface(this,Typeface.NORMAL));
        preview.setLineSpacing(dp(7),1.12f);
        LinearLayout.LayoutParams pp=wrap();pp.topMargin=dp(12);card.addView(preview,pp);
        scroll.addView(card);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));

        status=text(extracted.trim().isEmpty()?"Nothing to reconstruct.":"Ready to create a clean, text-based PDF.",12,PageForgeStyle.mutedText(this),false);
        LinearLayout.LayoutParams sp=wrap();sp.topMargin=dp(10);root.addView(status,sp);
        exportButton=button("Create reconstructed PDF",true);
        exportButton.setEnabled(!extracted.trim().isEmpty());
        LinearLayout.LayoutParams ep=wrap();ep.topMargin=dp(8);root.addView(exportButton,ep);
        Button renderer=button("Open page-image renderer",false);
        LinearLayout.LayoutParams rp=wrap();rp.topMargin=dp(7);root.addView(renderer,rp);
        renderer.setOnClickListener(v->startActivity(new android.content.Intent(this,PdfSnapPageActivity.class)));
        fontSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,android.view.View view,int position,long id){
                String key=position==1?"serif":position==2?"sans":position==3?"mono":position==4?"custom":"hubhead";
                getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("extracted_font",key).apply();
                preview.setTypeface(PageForgeStyle.extractedTypeface(TextPdfReconstructionActivity.this,Typeface.NORMAL));
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        exportButton.setOnClickListener(v->export(extracted));
        setContentView(root);
    }

    private String prettyPreview(String source){
        String clean=cleanText(source);
        return clean.replaceAll("(?m)^\\s*(Objective|Aim|Materials? Required|Material Required|Pre-required knowledge|Prerequisite|Procedure|Observation|Result|Conclusion|Topic)\\s*:", "\\n\\n$1:\\n");
    }

    private void export(String source){
        if(source==null||source.trim().isEmpty())return;
        exportButton.setEnabled(false);
        status.setText("Reconstructing document structure and laying out readable pages…");
        final String fontKey=getSharedPreferences("pageforge",MODE_PRIVATE).getString("extracted_font","hubhead");
        worker.execute(()->{
            String name="PageForge_Reconstructed_"+new SimpleDateFormat("yyyyMMdd_HHmmss",Locale.US).format(new Date())+".pdf";
            PdfDocument document=new PdfDocument();
            android.net.Uri uri=null;
            try{
                Typeface face=fontForKey(fontKey);
                Paint body=paint(face,11.4f,0xff292722);
                Paint heading=paint(Typeface.create("sans-serif",Typeface.BOLD),15f,0xffb34f20);
                Paint titlePaint=paint(Typeface.create("sans-serif",Typeface.BOLD),19f,0xff30251d);
                Paint equation=paint(Typeface.create("serif",Typeface.BOLD_ITALIC),12.5f,0xff24344f);
                Paint table=paint(face,9.2f,0xff292722);
                PageState page=startPage(document,1);
                List<Block> blocks=parseBlocks(source);
                for(Block block:blocks){
                    if(block.type==Block.TABLE){page=drawTable(document,page,block.rows,table);continue;}
                    if(block.type==Block.RULE){
                        page=ensure(document,page,18);
                        Paint line=paint(Typeface.DEFAULT,1f,0xffd8d0c9);
                        page.canvas.drawLine(LEFT,page.y,PAGE_W-RIGHT,page.y,line);
                        page.y+=13;continue;
                    }
                    if(block.type==Block.TITLE){
                        page=drawTextBlock(document,page,block.text,titlePaint,25,0,10,true);
                        continue;
                    }
                    if(block.type==Block.HEADING){
                        page=ensure(document,page,32);
                        page.y+=8;
                        page=drawTextBlock(document,page,block.text,heading,18,0,8,true);
                        continue;
                    }
                    if(block.type==Block.EQUATION){
                        page=drawEquation(document,page,formatInline(block.text),equation);continue;
                    }
                    if(block.type==Block.NUMBERED||block.type==Block.BULLET){
                        String item=block.text;
                        String prefix="";
                        if(block.type==Block.NUMBERED){
                            java.util.regex.Matcher m=java.util.regex.Pattern.compile("^(\\d+[.)])\\s*(.*)$").matcher(item);
                            if(m.find()){prefix=m.group(1);item=m.group(2);}
                        }else{prefix="•";}
                        page=drawListItem(document,page,prefix,item,body);
                        continue;
                    }
                    page=drawTextBlock(document,page,formatInline(block.text),body,17,0,7,false);
                }
                finishPage(document,page);
                ContentValues values=new ContentValues();
                values.put(MediaStore.MediaColumns.DISPLAY_NAME,name);
                values.put(MediaStore.MediaColumns.MIME_TYPE,"application/pdf");
                values.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOCUMENTS+"/PageForge/Reconstructed/");
                values.put(MediaStore.MediaColumns.IS_PENDING,1);
                uri=getContentResolver().insert(MediaStore.Files.getContentUri("external"),values);
                if(uri==null)throw new IllegalStateException("Could not create the output PDF.");
                try(OutputStream out=getContentResolver().openOutputStream(uri,"w")){
                    if(out==null)throw new IllegalStateException("Could not write the output PDF.");
                    document.writeTo(out);
                }
                ContentValues ready=new ContentValues();ready.put(MediaStore.MediaColumns.IS_PENDING,0);
                getContentResolver().update(uri,ready,null,null);
                final String saved=name;
                runOnUiThread(()->{status.setText("Saved to Documents/PageForge/Reconstructed/\\n"+saved);exportButton.setEnabled(true);Toast.makeText(this,"Reconstructed PDF saved.",Toast.LENGTH_LONG).show();});
            }catch(Exception e){
                if(uri!=null)try{getContentResolver().delete(uri,null,null);}catch(Exception ignored){}
                final String message=e.getMessage()==null?"Unknown error":e.getMessage();
                runOnUiThread(()->{status.setText("Reconstruction failed: "+message);exportButton.setEnabled(true);});
            }finally{document.close();}
        });
    }

    private Typeface fontForKey(String key){
        if("serif".equals(key))return Typeface.create("serif",Typeface.NORMAL);
        if("sans".equals(key))return Typeface.create("sans-serif",Typeface.NORMAL);
        if("mono".equals(key))return Typeface.create("monospace",Typeface.NORMAL);
        if("custom".equals(key)&&PageForgeStyle.hasCustomFont(this))return PageForgeStyle.extractedTypeface(this,Typeface.NORMAL);
        return PageForgeStyle.typeface(this,Typeface.NORMAL);
    }
    private Paint paint(Typeface face,float size,int color){Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setTypeface(face);p.setTextSize(size);p.setColor(color);return p;}

    private PageState startPage(PdfDocument doc,int number){
        PageState s=new PageState();s.number=number;
        s.page=doc.startPage(new PdfDocument.PageInfo.Builder(PAGE_W,PAGE_H,number).create());
        s.canvas=s.page.getCanvas();s.canvas.drawColor(Color.WHITE);s.y=TOP;
        Paint line=paint(Typeface.DEFAULT,1f,0xffe9e0d8);
        s.canvas.drawLine(LEFT,38,PAGE_W-RIGHT,38,line);
        Paint label=paint(Typeface.create("sans-serif",Typeface.BOLD),7.5f,0xff9a6a4d);
        s.canvas.drawText("PAGEFORGE  /  RECONSTRUCTED",LEFT,27,label);
        return s;
    }
    private void finishPage(PdfDocument doc,PageState s){
        Paint footer=paint(Typeface.DEFAULT,8f,0xff8c8985);
        s.canvas.drawLine(LEFT,PAGE_H-39,PAGE_W-RIGHT,PAGE_H-39,footer);
        s.canvas.drawText("Reconstructed from extracted text",LEFT,PAGE_H-23,footer);
        String n=String.valueOf(s.number);s.canvas.drawText(n,PAGE_W-RIGHT-footer.measureText(n),PAGE_H-23,footer);
        doc.finishPage(s.page);
    }
    private PageState ensure(PdfDocument doc,PageState s,float height){
        if(s.y+height<=PAGE_H-BOTTOM)return s;
        finishPage(doc,s);return startPage(doc,s.number+1);
    }
    private List<String> wrap(String value,Paint paint,float width){
        List<String> out=new ArrayList<>();
        for(String para:value.split("\\n",-1)){
            String rest=para.trim();
            if(rest.isEmpty()){out.add("");continue;}
            while(!rest.isEmpty()){
                int fit=paint.breakText(rest,true,width,null);if(fit<=0)fit=1;
                int cut=fit;
                if(fit<rest.length()){int space=rest.lastIndexOf(' ',fit-1);if(space>Math.max(1,fit/2))cut=space;}
                out.add(rest.substring(0,cut).trim());rest=rest.substring(cut).trim();
            }
        }
        return out;
    }
    private PageState drawTextBlock(PdfDocument doc,PageState s,String value,Paint p,float lineHeight,float indent,float gap,boolean heading){
        List<String> lines=wrap(value,p,PAGE_W-LEFT-RIGHT-indent);
        for(String line:lines){
            s=ensure(doc,s,lineHeight);
            if(!line.isEmpty())s.canvas.drawText(line,LEFT+indent,s.y,p);
            s.y+=lineHeight;
        }
        s.y+=gap;return s;
    }
    private PageState drawListItem(PdfDocument doc,PageState s,String prefix,String value,Paint p){
        float indent=20;
        List<String> lines=wrap(value,p,PAGE_W-LEFT-RIGHT-indent);
        s=ensure(doc,s,lines.size()*17f+7);
        Paint marker=new Paint(p);marker.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));
        s.canvas.drawText(prefix,LEFT,s.y,marker);
        for(int i=0;i<lines.size();i++){
            if(i>0)s=ensure(doc,s,17);
            s.canvas.drawText(lines.get(i),LEFT+indent,s.y,p);s.y+=17;
        }
        s.y+=8;return s;
    }
    private PageState drawEquation(PdfDocument doc,PageState s,String value,Paint p){
        List<String> lines=wrap(value,p,PAGE_W-LEFT-RIGHT-24);
        float height=lines.size()*19f+18f;
        s=ensure(doc,s,height+8);
        Paint fill=paint(Typeface.DEFAULT,1f,0xfff4f6fa);
        Paint stroke=paint(Typeface.DEFAULT,0.8f,0xffdce3ed);
        s.canvas.drawRoundRect(LEFT,s.y-13,PAGE_W-RIGHT,s.y-13+height,8,8,fill);
        s.canvas.drawRoundRect(LEFT,s.y-13,PAGE_W-RIGHT,s.y-13+height,8,8,stroke);
        s.y+=4;
        for(String line:lines){
            float x=Math.max(LEFT+12,(PAGE_W-p.measureText(line))/2f);
            s.canvas.drawText(line,x,s.y,p);s.y+=19;
        }
        s.y+=16;return s;
    }
    private PageState drawTable(PdfDocument doc,PageState s,List<String[]> rows,Paint p){
        if(rows==null||rows.isEmpty())return s;
        int cols=0;for(String[] row:rows)cols=Math.max(cols,row.length);if(cols==0)return s;
        float available=PAGE_W-LEFT-RIGHT,cellWidth=available/cols;
        Paint grid=paint(Typeface.DEFAULT,0.7f,0xffd8dfe8);
        Paint header=paint(Typeface.create("sans-serif",Typeface.BOLD),9.2f,0xff24344f);
        for(int r=0;r<rows.size();r++){
            String[] row=rows.get(r);List<List<String>> cells=new ArrayList<>();int max=1;
            for(int c=0;c<cols;c++){String v=c<row.length?formatInline(row[c]):"";List<String> lines=wrap(v,r==0?header:p,cellWidth-12);cells.add(lines);max=Math.max(max,lines.size());}
            float rowHeight=Math.max(25,max*13+10);s=ensure(doc,s,rowHeight+5);
            float top=s.y-14;Paint bg=paint(Typeface.DEFAULT,1f,r==0?0xffe9edf4:(r%2==0?0xfffafbfc:Color.WHITE));
            s.canvas.drawRect(LEFT,top,PAGE_W-RIGHT,top+rowHeight,bg);
            for(int c=0;c<cols;c++){
                Paint cp=r==0?header:p;float baseline=top+16;
                for(String line:cells.get(c)){if(!line.isEmpty())s.canvas.drawText(line,LEFT+c*cellWidth+6,baseline,cp);baseline+=13;}
                s.canvas.drawLine(LEFT+(c+1)*cellWidth,top,LEFT+(c+1)*cellWidth,top+rowHeight,grid);
            }
            s.canvas.drawLine(LEFT,top,PAGE_W-RIGHT,top,grid);s.canvas.drawLine(LEFT,top+rowHeight,PAGE_W-RIGHT,top+rowHeight,grid);
            s.y=top+rowHeight+9;
        }
        return s;
    }

    private List<Block> parseBlocks(String source){
        String normalized=cleanText(source);
        normalized=normalized.replaceAll("(?m)\\s+(?=\\d+[.)]\\s+)", "\\n");
        String[] lines=normalized.split("\\n",-1);
        List<Block> blocks=new ArrayList<>();StringBuilder paragraph=new StringBuilder();
        boolean materialSection=false;
        java.util.regex.Pattern section=java.util.regex.Pattern.compile("(?i)^(topic|objective|aim|materials? required|material required|pre[- ]required knowledge|prerequisite knowledge|procedure|observation|result|conclusion|activity|experiment|formula|theory)\\s*:?\\s*(.*)$");
        for(int i=0;i<lines.length;){
            String line=lines[i].trim();
            if(line.isEmpty()){flush(blocks,paragraph);i++;continue;}
            java.util.regex.Matcher heading=section.matcher(line);
            if(heading.matches()){
                flush(blocks,paragraph);
                String label=heading.group(1).trim();
                String remainder=heading.group(2).trim();
                materialSection=label.toLowerCase(Locale.ROOT).contains("material");
                if("topic".equalsIgnoreCase(label) && !remainder.isEmpty()) {
                    blocks.add(new Block(Block.TITLE,remainder));
                } else {
                    blocks.add(new Block(Block.HEADING,label+":"));
                    if(!remainder.isEmpty()) {
                        if(materialSection) {
                            String[] items=remainder.split("\\s+(?=[A-Z][a-z])|\\s*[,;]\\s*");
                            for(String item:items)if(!item.trim().isEmpty())blocks.add(new Block(Block.BULLET,item.trim()));
                        } else blocks.add(new Block(Block.PARAGRAPH,remainder));
                    }
                }
                i++;continue;
            }
            if(line.matches("^[-_=*]{3,}$")){flush(blocks,paragraph);blocks.add(new Block(Block.RULE,""));i++;continue;}
            if(line.startsWith("#")){flush(blocks,paragraph);String h=line.replaceFirst("^#{1,6}\\s*","");blocks.add(new Block(Block.HEADING,h));i++;continue;}
            if(line.startsWith("- ")||line.startsWith("• ")||line.startsWith("* ")){flush(blocks,paragraph);blocks.add(new Block(Block.BULLET,line.substring(2).trim()));i++;continue;}
            if(line.matches("^\\d+[.)]\\s+.+")){flush(blocks,paragraph);blocks.add(new Block(Block.NUMBERED,line));i++;continue;}
            if((line.contains("|")||line.contains("│"))&&line.split("[|│]",-1).length>=3){
                flush(blocks,paragraph);List<String[]> rows=new ArrayList<>();
                while(i<lines.length){
                    String candidate=lines[i].trim();
                    if(!(candidate.contains("|")||candidate.contains("│")))break;
                    String[] cells=candidate.split("[|│]",-1);
                    for(int c=0;c<cells.length;c++)cells[c]=cells[c].trim();
                    boolean separator=true;for(String cell:cells)if(!cell.matches(":?-{3,}:?"))separator=false;
                    if(!separator)rows.add(cells);i++;
                }
                if(!rows.isEmpty())blocks.add(new Block(rows));continue;
            }
            if(line.startsWith("$$")||line.startsWith("\\[")||looksLikeEquation(line)){
                flush(blocks,paragraph);String eq=line;
                if((eq.startsWith("$$")&&!eq.endsWith("$$"))||(eq.startsWith("\\[")&&!eq.endsWith("\\]"))){
                    String end=eq.startsWith("$$")?"$$":"\\]";
                    while(i+1<lines.length&&!eq.endsWith(end)){i++;eq+=" "+lines[i].trim();}
                }
                blocks.add(new Block(Block.EQUATION,eq));i++;continue;
            }
            if(line.equalsIgnoreCase("arrow")||line.matches("^[→←↑↓]+$")){i++;continue;}
            if(paragraph.length()>0)paragraph.append(' ');
            paragraph.append(line);i++;
        }
        flush(blocks,paragraph);return blocks;
    }
    private boolean looksLikeEquation(String s){
        return s.contains("\\frac")||s.contains("\\theta")||s.contains("\\pi")||s.contains("²")||s.contains("√")
            ||s.matches(".*[=÷×±≤≥∠].*")&&s.length()<150;
    }
    private void flush(List<Block> blocks,StringBuilder p){
        if(p.length()==0)return;
        String value=p.toString().trim();
        blocks.add(new Block(looksLikeEquation(value)?Block.EQUATION:Block.PARAGRAPH,value));
        p.setLength(0);
    }
    private String cleanText(String source){
        String value=source==null?"":source.replaceAll("(?i)<br\\s*/?>","\\n");
        value=android.text.Html.fromHtml(value,android.text.Html.FROM_HTML_MODE_LEGACY).toString();
        value=value.replace("\r","").replaceAll("(?i)\\[\\s*page\\s+\\d+[^]]*\\]","")
            .replaceAll("(?im)^\\s*(arrow|pageforge\\s*/\\s*reconstructed)\\s*$","")
            .replaceAll("(?im)^\\s*[-_=]{3,}\\s*$","")
            .replaceAll("[ \\t]+"," ").trim();
        return value;
    }
    private String formatInline(String input){
        String v=input.replaceAll("^#{1,6}\\s*","").replace("**","").replace("__","").replace("~~","");
        v=v.replaceAll("(?<!\\*)\\*(?!\\*)","").replaceAll("\\$\\$?","")
            .replaceAll("\\\\text\\s*\\{([^{}]*)\\}","$1")
            .replaceAll("\\\\mathrm\\s*\\{([^{}]*)\\}","$1")
            .replaceAll("\\\\mathbf\\s*\\{([^{}]*)\\}","$1")
            .replaceAll("\\\\left\\s*","").replaceAll("\\\\right\\s*","");
        v=v.replaceAll("\\\\frac\\s*\\{([^{}]+)\\}\\s*\\{([^{}]+)\\}","$1⁄$2");
        v=v.replace("\\,"," ").replace("\\;"," ").replace("\\!","").replace("\\cdot"," · ")
            .replace("\\times"," × ").replace("\\div"," ÷ ").replace("\\pi","π").replace("\\theta","θ")
            .replace("\\angle","∠").replace("\\circ","°").replace("\\sqrt","√")
            .replaceAll("\\\\widehat\\s*\\{([^{}]+)\\}","$1̂")
            .replaceAll("\\\\hat\\s*\\{([^{}]+)\\}","$1̂")
            .replaceAll("\\\\overline\\s*\\{([^{}]+)\\}","$1̅")
            .replace("\\pm","±").replace("\\leq","≤").replace("\\geq","≥").replace("\\neq","≠")
            .replace("\\alpha","α").replace("\\beta","β").replace("\\gamma","γ").replace("\\Delta","Δ")
            .replace("\\leq"," ≤ ").replace("\\geq"," ≥ ").replace("\\neq"," ≠ ")
            .replace("\\sin","sin").replace("\\cos","cos").replace("\\tan","tan")
            .replace("\\%","%").replace("\\_","_").replace("\\{","{").replace("\\}","}");
        v=mapScriptGroups(v,true);
        v=mapScriptGroups(v,false);
        v=v.replace("1/2","½").replace("1/3","⅓").replace("2/3","⅔").replace("1/4","¼").replace("3/4","¾");
        return v.replaceAll("\\s{2,}"," ").trim();
    }
    private String mapScriptGroups(String value,boolean raised){
        String normal="0123456789+-=()in";
        String upper="⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁱⁿ";
        String lower="₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎ᵢₙ";
        String target=raised?upper:lower;
        String marker=raised?"^":"_";
        java.util.regex.Matcher m=java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(marker)+"\\{([^{}]+)\\}").matcher(value);
        StringBuffer out=new StringBuffer();
        while(m.find()){
            StringBuilder converted=new StringBuilder();
            String group=m.group(1);
            for(int i=0;i<group.length();i++){int at=normal.indexOf(group.charAt(i));converted.append(at>=0?target.charAt(at):group.charAt(i));}
            m.appendReplacement(out,java.util.regex.Matcher.quoteReplacement(converted.toString()));
        }
        m.appendTail(out);
        return out.toString();
    }
    private String prettyPreviewText(String value){return cleanText(value);}
    private TextView text(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(PageForgeStyle.font(this,size));t.setTextColor(color);
        t.setTypeface(PageForgeStyle.typeface(this,bold?Typeface.BOLD:Typeface.NORMAL));t.setLineSpacing(dp(4),1f);return t;
    }
    private Button button(String value,boolean primary){
        Button b=new Button(this);b.setText(value);b.setAllCaps(false);b.setTextSize(PageForgeStyle.font(this,14));
        b.setTextColor(primary?Color.WHITE:(PageForgeStyle.dark(this)?0xffffc49d:0xffb14d1d));
        b.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD));
        b.setBackground(round(primary?0xffe65b1f:(PageForgeStyle.dark(this)?0xff493326:0xffffead9),dp(14)));return b;
    }
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);d.setStroke(dp(1),PageForgeStyle.stroke(this));return d;}
    private LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(-1,-2);}
    private LinearLayout.LayoutParams withBottom(int margin){LinearLayout.LayoutParams p=wrap();p.bottomMargin=dp(margin);return p;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override protected void onDestroy(){super.onDestroy();worker.shutdownNow();}
}
