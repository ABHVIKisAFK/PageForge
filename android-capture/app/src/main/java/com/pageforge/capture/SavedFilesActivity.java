package com.pageforge.capture;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class SavedFilesActivity extends Activity {
    private static final int BG=Color.rgb(12,14,18), SURFACE=Color.rgb(22,25,32),
            ALT=Color.rgb(29,33,42), TEXT=Color.rgb(244,246,250),
            MUTED=Color.rgb(157,165,179), ACCENT=Color.rgb(137,157,255);
    private LinearLayout fileList;
    private TextView summary;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        LinearLayout header=new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(22),dp(24),dp(22),dp(14));
        TextView eyebrow=text("PAGEFORGE  /  LIBRARY",11,ACCENT,true);
        eyebrow.setLetterSpacing(.12f);
        header.addView(eyebrow);
        TextView title=text("Saved files",30,TEXT,true);
        LinearLayout.LayoutParams tp=wrap(); tp.topMargin=dp(10);
        header.addView(title,tp);
        summary=text("Your PDFs and captured pages appear here.",13,MUTED,false);
        LinearLayout.LayoutParams sp=wrap(); sp.topMargin=dp(6);
        header.addView(summary,sp);
        Button refresh=actionButton("Refresh");
        LinearLayout.LayoutParams rp=wrap(); rp.topMargin=dp(14);
        header.addView(refresh,rp);
        refresh.setOnClickListener(v->loadFiles());
        root.addView(header,wrap());
        ScrollView scroll=new ScrollView(this);
        fileList=new LinearLayout(this);
        fileList.setOrientation(LinearLayout.VERTICAL);
        fileList.setPadding(dp(22),dp(8),dp(22),dp(28));
        scroll.addView(fileList);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        setContentView(root);
    }

    @Override protected void onResume() { super.onResume(); loadFiles(); }

    private void loadFiles() {
        if(fileList==null) return;
        fileList.removeAllViews();
        List<Entry> pdfs=query(MediaStore.Files.getContentUri("external"),
                MediaStore.MediaColumns.MIME_TYPE+"=? AND "+MediaStore.MediaColumns.RELATIVE_PATH+" LIKE ?",
                new String[]{"application/pdf","Documents/PageForge/%"});
        List<Entry> images=query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Images.Media.MIME_TYPE+"=? AND "+MediaStore.Images.Media.RELATIVE_PATH+" LIKE ?",
                new String[]{"image/png","Pictures/PageForge/Captures/%"});
        summary.setText(pdfs.size()+" PDFs  ·  "+images.size()+" captured images");
        addSection("PDF DOCUMENTS",pdfs);
        addSection("CAPTURED IMAGES",images);
        if(pdfs.isEmpty()&&images.isEmpty()) {
            LinearLayout empty=card();
            TextView message=text("Nothing saved yet. Complete a capture session and its files will appear here.",14,MUTED,false);
            message.setLineSpacing(dp(4),1f);
            empty.addView(message,wrap());
            fileList.addView(empty,wrap());
        }
    }

    private List<Entry> query(Uri collection,String selection,String[] args) {
        List<Entry> result=new ArrayList<>();
        String[] projection={MediaStore.MediaColumns._ID,MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,MediaStore.MediaColumns.DATE_ADDED};
        try(Cursor cursor=getContentResolver().query(collection,projection,selection,args,
                MediaStore.MediaColumns.DATE_ADDED+" DESC")) {
            if(cursor==null) return result;
            int id=cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID);
            int name=cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME);
            int size=cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE);
            int date=cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED);
            while(cursor.moveToNext()) {
                Uri uri=Uri.withAppendedPath(collection,Long.toString(cursor.getLong(id)));
                result.add(new Entry(uri,cursor.getString(name),cursor.getLong(size),cursor.getLong(date)));
            }
        } catch(Exception e) {
            Toast.makeText(this,"Couldn't load files: "+e.getMessage(),Toast.LENGTH_LONG).show();
        }
        return result;
    }

    private void addSection(String heading,List<Entry> entries) {
        TextView label=text(heading,11,MUTED,true);
        label.setLetterSpacing(.1f);
        LinearLayout.LayoutParams lp=wrap(); lp.topMargin=dp(12); lp.bottomMargin=dp(10);
        fileList.addView(label,lp);
        if(entries.isEmpty()) {
            TextView empty=text("No files in this section yet.",13,MUTED,false);
            LinearLayout.LayoutParams ep=wrap(); ep.bottomMargin=dp(12);
            fileList.addView(empty,ep); return;
        }
        for(Entry entry:entries) addFileCard(entry);
    }

    private void addFileCard(Entry e) {
        LinearLayout box=card();
        TextView name=text(e.name,14,TEXT,true); name.setMaxLines(2);
        box.addView(name,wrap());
        String meta=formatSize(e.size)+"  ·  "+DateFormat.getDateTimeInstance(
                DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(e.date*1000L));
        LinearLayout.LayoutParams mp=wrap(); mp.topMargin=dp(5);
        box.addView(text(meta,11,MUTED,false),mp);
        LinearLayout actions=new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL); actions.setGravity(Gravity.END);
        Button open=actionButton("Open"), share=actionButton("Share");
        LinearLayout.LayoutParams ap=wrap(); ap.leftMargin=dp(8); actions.addView(open,ap);
        LinearLayout.LayoutParams shp=wrap(); shp.leftMargin=dp(8); actions.addView(share,shp);
        LinearLayout.LayoutParams actp=wrap(); actp.topMargin=dp(10);
        box.addView(actions,actp);
        open.setOnClickListener(v->openFile(e));
        share.setOnClickListener(v->shareFile(e));
        LinearLayout.LayoutParams bp=wrap(); bp.bottomMargin=dp(10);
        fileList.addView(box,bp);
    }

    private String mime(Entry e) {
        return e.name.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf")
                ?"application/pdf":"image/png";
    }
    private void openFile(Entry e) {
        Intent i=new Intent(Intent.ACTION_VIEW); i.setDataAndType(e.uri,mime(e));
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivity(i); }
        catch(Exception ex) { Toast.makeText(this,"No compatible app found to open this file.",Toast.LENGTH_LONG).show(); }
    }
    private void shareFile(Entry e) {
        Intent i=new Intent(Intent.ACTION_SEND); i.setType(mime(e));
        i.putExtra(Intent.EXTRA_STREAM,e.uri); i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(i,"Share "+e.name));
    }
    private Button actionButton(String value) {
        Button b=new Button(this); b.setText(value); b.setAllCaps(false); b.setTextSize(12);
        b.setTextColor(TEXT); b.setTypeface(Typeface.create(getResources().getFont(R.font.inter_variable),Typeface.BOLD));
        b.setBackground(roundRect(ALT,dp(13))); return b;
    }
    private LinearLayout card() {
        LinearLayout b=new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(dp(16),dp(15),dp(16),dp(13)); b.setBackground(roundRect(SURFACE,dp(18)));
        return b;
    }
    private TextView text(String value,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setTypeface(Typeface.create(getResources().getFont(R.font.inter_variable),bold?Typeface.BOLD:Typeface.NORMAL)); return t;
    }
    private GradientDrawable roundRect(int color,int radius) {
        GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); return d;
    }
    private String formatSize(long bytes) {
        if(bytes<1024) return bytes+" B";
        if(bytes<1024*1024) return String.format(java.util.Locale.US,"%.1f KB",bytes/1024f);
        return String.format(java.util.Locale.US,"%.1f MB",bytes/(1024f*1024f));
    }
    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
    }
    private int dp(int value) { return Math.round(value*getResources().getDisplayMetrics().density); }
    private static class Entry {
        final Uri uri; final String name; final long size,date;
        Entry(Uri u,String n,long s,long d) { uri=u; name=n; size=s; date=d; }
    }
}