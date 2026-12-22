package com.pageforge.capture;

import android.app.Activity;
import android.content.Intent;
import android.content.ContentValues;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.DateFormat;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

public class SavedFilesActivity extends Activity {
    private static final int ACCENT=Color.rgb(230,103,37);
    private int bgColor(){return PageForgeStyle.background(this);}
    private int surfaceColor(){return PageForgeStyle.surface(this);}
    private int textColor(){return PageForgeStyle.primaryText(this);}
    private int mutedColor(){return PageForgeStyle.mutedText(this);}
    private LinearLayout fileList, tabs;
    private TextView summary, pdfTab, photoTab, textTab;
    private View pdfIndicator, photoIndicator, textIndicator;
    private int selectedTab=0;
    private List<Entry> pdfs=new ArrayList<>(), photos=new ArrayList<>(), texts=new ArrayList<>();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(bgColor());
        getWindow().setNavigationBarColor(bgColor());
        PageForgeStyle.applyBars(this);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bgColor());

        LinearLayout header=new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(22),dp(18),dp(22),dp(12));
        TextView brand=text("PageForge",26,textColor(),true); brand.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams brandParams=wrap(); brandParams.bottomMargin=dp(14); header.addView(brand,brandParams);
        TextView eyebrow=text("PAGEFORGE  /  VIEWER",11,ACCENT,true);
        eyebrow.setLetterSpacing(.08f);
        header.addView(eyebrow);
        TextView title=text("Viewer",29,textColor(),true);
        LinearLayout.LayoutParams tp=wrap(); tp.topMargin=dp(9);
        header.addView(title,tp);
        summary=text("Browse PDFs, saved text files and captured pages.",13,mutedColor(),false);
        LinearLayout.LayoutParams sp=wrap(); sp.topMargin=dp(5);
        header.addView(summary,sp);
        Button refresh=actionButton("Refresh");
        LinearLayout.LayoutParams rp=wrap(); rp.topMargin=dp(12);
        header.addView(refresh,rp);
        refresh.setOnClickListener(v->loadFiles());
        root.addView(header,wrap());

        tabs=new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(dp(22),0,dp(22),0);
        tabs.addView(makeTab("PDFs",0),new LinearLayout.LayoutParams(0,dp(49),1f));
        tabs.addView(makeTab("Photos",1),new LinearLayout.LayoutParams(0,dp(49),1f));
        tabs.addView(makeTab("Text",2),new LinearLayout.LayoutParams(0,dp(49),1f));
        root.addView(tabs,wrap());

        ViewGroup divider=new ViewGroup(this) {
            @Override protected void onMeasure(int w,int h) {
                setMeasuredDimension(MeasureSpec.getSize(w),dp(1));
            }
            @Override protected void onLayout(boolean c,int l,int t,int r,int b) {}
        };
        divider.setBackgroundColor(PageForgeStyle.stroke(this));
        root.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));

        ScrollView scroll=new ScrollView(this);
        fileList=new LinearLayout(this);
        fileList.setOrientation(LinearLayout.VERTICAL);
        fileList.setPadding(dp(22),dp(20),dp(22),dp(28));
        scroll.addView(fileList);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        setContentView(root);
        PageForgeMotion.apply(root);
        loadFiles();
    }

    @Override protected void onResume() { super.onResume(); loadFiles(); }

    private LinearLayout makeTab(String label,int index) {
        LinearLayout cell=new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        TextView tab=text(label,14,mutedColor(),true);
        tab.setGravity(Gravity.CENTER);
        cell.addView(tab,new LinearLayout.LayoutParams(-1,dp(46)));
        View indicator=new View(this);
        indicator.setBackgroundColor(Color.TRANSPARENT);
        cell.addView(indicator,new LinearLayout.LayoutParams(-1,dp(3)));
        if(index==0) { pdfTab=tab; pdfIndicator=indicator; }
        else if(index==1) { photoTab=tab; photoIndicator=indicator; } else { textTab=tab; textIndicator=indicator; }
        cell.setOnClickListener(v->{ selectedTab=index; renderTabs(); renderList(); });
        return cell;
    }

    private void renderTabs() {
        pdfTab.setText("PDFs  ·  "+pdfs.size());
        photoTab.setText("Photos  ·  "+photos.size());
        textTab.setText("Text  ·  "+texts.size());
        pdfTab.setTextColor(selectedTab==0?textColor():mutedColor());
        photoTab.setTextColor(selectedTab==1?textColor():mutedColor());
        textTab.setTextColor(selectedTab==2?textColor():mutedColor());
        pdfIndicator.setBackgroundColor(selectedTab==0?ACCENT:Color.TRANSPARENT);
        photoIndicator.setBackgroundColor(selectedTab==1?ACCENT:Color.TRANSPARENT);
        textIndicator.setBackgroundColor(selectedTab==2?ACCENT:Color.TRANSPARENT);
    }

    private void loadFiles() {
        if(fileList==null) return;
        pdfs=query(MediaStore.Files.getContentUri("external"),
                MediaStore.MediaColumns.MIME_TYPE+"=? AND "+MediaStore.MediaColumns.RELATIVE_PATH+" LIKE ?",
                new String[]{"application/pdf","Documents/PageForge/%"});
        photos=query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                MediaStore.Images.Media.MIME_TYPE+" LIKE ? AND "+MediaStore.MediaColumns.RELATIVE_PATH+" LIKE ?",
                new String[]{"image/%","Pictures/PageForge/%"});
        addPrivatePhotos(new File(getFilesDir(), "captures"));
        texts=query(MediaStore.Files.getContentUri("external"),
                MediaStore.MediaColumns.MIME_TYPE+"=? AND "+MediaStore.MediaColumns.RELATIVE_PATH+" LIKE ?",
                new String[]{"text/plain","Documents/PageForge/%"});
        summary.setText(pdfs.size()+" PDFs  ·  "+photos.size()+" photos  ·  "+texts.size()+" text files");
        renderTabs();
        renderList();
    }

    private void renderList() {
        fileList.removeAllViews();
        List<Entry> entries=selectedTab==0?pdfs:selectedTab==1?photos:texts;
        String heading=selectedTab==0?"PDF DOCUMENTS":selectedTab==1?"CAPTURED PHOTOS":"SAVED TEXT FILES";
        TextView label=text(heading,11,ACCENT,true);
        label.setLetterSpacing(.1f);
        LinearLayout.LayoutParams lp=wrap(); lp.bottomMargin=dp(12);
        fileList.addView(label,lp);
        if(entries.isEmpty()) {
            LinearLayout empty=card();
            TextView message=text(selectedTab==0
                    ?"No PDFs saved yet. Finish a capture session or create a visual PDF from the converter."
                    :selectedTab==1?"No page images saved yet. Capture a viewer or convert a local PDF into images.":"No TXT files saved yet. Export extracted text from PDF Reconstruction to see it here.",
                    14,mutedColor(),false);
            message.setLineSpacing(dp(4),1f);
            empty.addView(message,wrap());
            fileList.addView(empty,wrap());
            PageForgeMotion.refresh(fileList);
            return;
        }
        for(Entry entry:entries) addFileCard(entry);
        PageForgeMotion.refresh(fileList);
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

    private void addFileCard(Entry e) {
        LinearLayout box=card();
        TextView name=text(e.name,14,textColor(),true); name.setMaxLines(2);
        box.addView(name,wrap());
        String meta=formatSize(e.size)+"  ·  "+DateFormat.getDateTimeInstance(
                DateFormat.MEDIUM,DateFormat.SHORT).format(new Date(e.date*1000L));
        LinearLayout.LayoutParams mp=wrap(); mp.topMargin=dp(5);
        box.addView(text(meta,11,mutedColor(),false),mp);
        LinearLayout actions=new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL); actions.setGravity(Gravity.END);
        Button open=actionButton("Open");
        Button share=actionButton(e.file!=null?"Save to Gallery":"Share");
        LinearLayout.LayoutParams ap=wrap(); ap.leftMargin=dp(8); actions.addView(open,ap);
        LinearLayout.LayoutParams shp=wrap(); shp.leftMargin=dp(8); actions.addView(share,shp);
        LinearLayout.LayoutParams actp=wrap(); actp.topMargin=dp(10);
        box.addView(actions,actp);
        open.setOnClickListener(v->openFile(e));
        share.setOnClickListener(v->{ if(e.file!=null) savePrivatePhoto(e); else shareFile(e); });
        LinearLayout.LayoutParams bp=wrap(); bp.bottomMargin=dp(10);
        fileList.addView(box,bp);
    }

    private String mime(Entry e) {
        String lower = e.name.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".pdf")) return "application/pdf";
        if (lower.endsWith(".txt")) return "text/plain";
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") ? "image/jpeg" : "image/png";
    }
    private void openFile(Entry e) {
        if(mime(e).startsWith("image/")) {
            List<Entry> allPhotos=new ArrayList<>();
            for(Entry photo:photos) if(photo.file==null || photo.file.exists()) allPhotos.add(photo);
            Collections.sort(allPhotos,(a,b)->Long.compare(b.date,a.date));
            String[] uris=new String[allPhotos.size()];
            int selected=0;
            for(int i=0;i<allPhotos.size();i++) {
                Entry photo=allPhotos.get(i);
                uris[i]=(photo.file!=null?Uri.fromFile(photo.file):photo.uri).toString();
                boolean matches=e.file!=null?photo.file!=null && photo.file.equals(e.file):photo.uri!=null && photo.uri.equals(e.uri);
                if(matches) selected=i;
            }
            Intent preview=new Intent(this,PhotoPreviewActivity.class);
            preview.putExtra(PhotoPreviewActivity.EXTRA_PHOTO_URIS,uris);
            preview.putExtra(PhotoPreviewActivity.EXTRA_POSITION,selected);
            startActivity(preview);
            return;
        }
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
        b.setTextColor(PageForgeStyle.dark(this)?0xffffc49c:Color.rgb(177,77,29)); b.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD));
        b.setBackground(roundRect(PageForgeStyle.dark(this)?0xff302b29:Color.rgb(255,239,226),dp(13))); return b;
    }
    private LinearLayout card() {
        LinearLayout b=new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(dp(17),dp(16),dp(17),dp(15));
        GradientDrawable surface=roundRect(surfaceColor(),dp(17));
        surface.setStroke(dp(1),PageForgeStyle.stroke(this));
        b.setBackground(surface);
        return b;
    }
    private TextView text(String value,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(value); t.setTextSize(PageForgeStyle.font(this,size));
        int resolved=color==Color.rgb(48,37,29)?textColor():color==Color.rgb(126,108,94)?mutedColor():color;
        t.setTextColor(resolved); t.setTypeface(PageForgeStyle.typeface(this,bold?Typeface.BOLD:Typeface.NORMAL)); return t;
    }
    private GradientDrawable gradient(int[] colors) { return new GradientDrawable(GradientDrawable.Orientation.TL_BR,colors); }
    private GradientDrawable gradientRound(int[] colors,int radius) { GradientDrawable d=gradient(colors); d.setCornerRadius(radius); return d; }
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
    private void addPrivatePhotos(File directory) {
        if(directory==null || !directory.exists()) return;
        File[] children=directory.listFiles();
        if(children==null) return;
        for(File child:children) {
            if(child.isDirectory()) addPrivatePhotos(child);
            else if(child.isFile() && (child.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".png") || child.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".jpg") || child.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".jpeg") || child.getName().toLowerCase(java.util.Locale.ROOT).endsWith(".webp"))) {
                photos.add(new Entry(child,child.getName(),child.length(),child.lastModified()/1000L));
            }
        }
    }

    private void savePrivatePhoto(Entry entry) {
        if(entry.file==null || !entry.file.exists()) return;
        Uri outputUri=null;
        try {
            ContentValues values=new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME,entry.name);
            values.put(MediaStore.Images.Media.MIME_TYPE,"image/png");
            values.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_PICTURES+"/PageForge/Saved/");
            values.put(MediaStore.Images.Media.IS_PENDING,1);
            outputUri=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
            if(outputUri==null) throw new IllegalStateException("Gallery destination could not be created.");
            try(FileInputStream input=new FileInputStream(entry.file);
                OutputStream output=getContentResolver().openOutputStream(outputUri,"w")) {
                if(output==null) throw new IllegalStateException("Gallery destination could not be opened.");
                byte[] buffer=new byte[32768]; int count;
                while((count=input.read(buffer))!=-1) output.write(buffer,0,count);
                output.flush();
            }
            ContentValues ready=new ContentValues();
            ready.put(MediaStore.Images.Media.IS_PENDING,0);
            getContentResolver().update(outputUri,ready,null,null);
            Toast.makeText(this,"Photo saved to your gallery.",Toast.LENGTH_SHORT).show();
        } catch(Exception error) {
            if(outputUri!=null) getContentResolver().delete(outputUri,null,null);
            Toast.makeText(this,"Could not save photo: "+error.getMessage(),Toast.LENGTH_LONG).show();
        }
    }

    private static class Entry {
        final Uri uri; final File file; final String name; final long size,date;
        Entry(Uri u,String n,long s,long d) { uri=u; file=null; name=n; size=s; date=d; }
        Entry(File f,String n,long s,long d) { uri=null; file=f; name=n; size=s; date=d; }
    }
}