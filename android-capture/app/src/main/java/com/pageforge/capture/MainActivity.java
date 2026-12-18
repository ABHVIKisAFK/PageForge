package com.pageforge.capture;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private static final int ACCENT = Color.rgb(230,103,37);
    private static final int PICK_FONT = 8401;
    private static final int PICK_HOME_PDF = 8402;
    private static final String PREFS = "pageforge";
    private int bg(){return PageForgeStyle.background(this);}
    private int surface(){return PageForgeStyle.surface(this);}
    private int textColor(){return PageForgeStyle.primaryText(this);}
    private int mutedColor(){return PageForgeStyle.mutedText(this);}
    private boolean darkMode(){return PageForgeStyle.dark(this);}
    private float fontScale(){return getSharedPreferences(PREFS,MODE_PRIVATE).getFloat("font_scale",1.0f);}
    private int font(int base){return PageForgeStyle.font(this,base);}
    private LinearLayout root, content, nav;
    private CheckBox authorizationCheck;
    private TextView statusText;
    private int selectedTab = 0;
    private boolean onboarding;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(PageForgeStyle.backgroundDrawable(this));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content);
        nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setPadding(dp(8),dp(8),dp(8),dp(8));
        nav.setBackground(round(surface(),dp(16)));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        root.addView(nav,new LinearLayout.LayoutParams(-1,dp(64)));
        setContentView(root);
        getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("onboarding_complete",true).apply();
        showTab(0);
    }

    private void showOnboarding(int step) {
        onboarding=true;
        content.removeAllViews();
        nav.setVisibility(View.GONE);
        content.setPadding(dp(24),dp(30),dp(24),dp(30));
        TextView brand = new TextView(this);
        brand.setText("PageForge");
        brand.setTextSize(font(32));
        brand.setTextColor(textColor());
        brand.setGravity(Gravity.CENTER);
        brand.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD));
        content.addView(brand,new LinearLayout.LayoutParams(-1,dp(66)));
        TextView intro = body("Your PDF viewer and document extraction workspace are ready.");
        intro.setGravity(Gravity.CENTER);
        content.addView(intro,params(0,24));
        Button open = button("Open PageForge",true);
        content.addView(open,new LinearLayout.LayoutParams(-1,dp(52)));
        open.setOnClickListener(v->{
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("onboarding_complete",true).apply();
            showTab(0);
        });
    }

    private void showTab(int tab) {
        PageForgeStyle.applyBars(this);
        root.setBackground(PageForgeStyle.backgroundDrawable(this));
        nav.setBackground(round(surface(),dp(16)));
        onboarding=false;
        selectedTab=tab;
        nav.setVisibility(View.VISIBLE);
        content.removeAllViews();
        content.setPadding(dp(20),dp(20),dp(20),dp(20));
        switch(tab) {
            case 0: buildHome(); break;
            case 1: buildOcr(); break;
            case 2: buildAi(); break;
            case 3: buildSettings(); break;
            default: buildHome(); selectedTab=0; break;
        }
        buildNav();
    }

    private void buildHome() {
        TextView brand = new TextView(this);
        brand.setText("PageForge");
        brand.setTextSize(font(30));
        brand.setTextColor(textColor());
        brand.setGravity(Gravity.CENTER);
        brand.setTypeface(PageForgeStyle.typeface(this, Typeface.BOLD));
        brand.setLetterSpacing(-.02f);
        content.addView(brand, new LinearLayout.LayoutParams(-1, dp(54)));

        TextView welcome = body("Your documents, ready to read or extract.");
        welcome.setGravity(Gravity.CENTER);
        content.addView(welcome, params(0, 18));

        LinearLayout workspaces = new LinearLayout(this);
        workspaces.setOrientation(LinearLayout.HORIZONTAL);
        workspaces.setGravity(Gravity.TOP);

        LinearLayout viewer = card();
        viewer.setMinimumHeight(dp(252));
        viewer.addView(label("PDF VIEWER"));
        TextView viewerDescription = body("Open a PDF and read it page by page.");
        viewerDescription.setTextSize(font(12));
        viewer.addView(viewerDescription, params(0, 14));
        Button openPdf = button("Open PDF", true);
        viewer.addView(openPdf, new LinearLayout.LayoutParams(-1, dp(44)));
        openPdf.setOnClickListener(v -> chooseHomePdf());
        Button converter = button("Convert pages", false);
        LinearLayout.LayoutParams converterParams = new LinearLayout.LayoutParams(-1, dp(42));
        converterParams.topMargin = dp(8);
        viewer.addView(converter, converterParams);
        converter.setOnClickListener(v -> startActivity(new Intent(this, PdfSnapPageActivity.class)));

        LinearLayout extraction = card();
        extraction.setMinimumHeight(dp(252));
        extraction.addView(label("EXTRACTION"));
        TextView extractionDescription = body("Capture pages you are allowed to reproduce.");
        extractionDescription.setTextSize(font(12));
        extraction.addView(extractionDescription, params(0, 8));

        authorizationCheck = new CheckBox(this);
        authorizationCheck.setText("I have permission to reproduce this document.");
        authorizationCheck.setTextColor(textColor());
        authorizationCheck.setTextSize(font(11));
        authorizationCheck.setPadding(0, 0, 0, dp(4));
        authorizationCheck.setButtonTintList(ColorStateList.valueOf(ACCENT));
        extraction.addView(authorizationCheck, params(0, 5));

        Button accessibility = button("Set up auto-scroll", false);
        extraction.addView(accessibility, new LinearLayout.LayoutParams(-1, dp(42)));
        accessibility.setTextSize(font(12));
        accessibility.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));

        Button enable = button("Start extraction", true);
        LinearLayout.LayoutParams enableParams = new LinearLayout.LayoutParams(-1, dp(44));
        enableParams.topMargin = dp(8);
        extraction.addView(enable, enableParams);
        enable.setTextSize(font(12));
        enable.setOnClickListener(v -> enablePill());

        LinearLayout.LayoutParams viewerParams = new LinearLayout.LayoutParams(0, -2, 1f);
        viewerParams.rightMargin = dp(7);
        LinearLayout.LayoutParams extractionParams = new LinearLayout.LayoutParams(0, -2, 1f);
        extractionParams.leftMargin = dp(7);
        workspaces.addView(viewer, viewerParams);
        workspaces.addView(extraction, extractionParams);
        content.addView(workspaces, params(0, 14));

        statusText = body("Choose a workspace to get started. Captured pages and converted files stay in your library.");
        content.addView(statusText, params(0, 12));

        addCard("YOUR LIBRARY", "Browse PDFs, converted pages and saved captures.", "Open saved files",
                () -> startActivity(new Intent(this, SavedFilesActivity.class)));
    }

    private void chooseHomePdf() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("application/pdf");
        picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(picker, PICK_HOME_PDF);
    }

    private void buildCapture() {
        addEyebrow("WORKSPACE  /  CAPTURE");
        addTitle("Viewer capture");
        addBody("Use the built-in scrolling controls with a document you are authorised to reproduce.");
        LinearLayout c=card();
        c.addView(label("PERMISSION CHECK"));
        authorizationCheck=new CheckBox(this);
        authorizationCheck.setText("I own this document or have permission to capture and reproduce it.");
        authorizationCheck.setTextColor(textColor()); authorizationCheck.setTextSize(font(14));
        authorizationCheck.setButtonTintList(ColorStateList.valueOf(ACCENT));
        c.addView(authorizationCheck);
        content.addView(c,params(0,14));
        addCard("AUTO-SCROLL ACCESS","Enable PageForge's accessibility service for the built-in automatic scrolling controls.","Accessibility settings",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addCard("FLOATING CONTROLS","Enable the extraction controls after confirming permission.","Enable extraction tool",()->enablePill());
        statusText=body("Capture status and permission guidance will appear here.");
        content.addView(statusText,params(0,12));
    }

    private void buildOcr() {
        addEyebrow("WORKSPACE  /  OCR");
        addTitle("Extract readable text.");
        addBody("Import a PDF or image and run on-device OCR. Extracted text stays on your phone and can be sent to the AI Reader when you choose.");
        addCard("OCR DOCUMENTS","Recognise printed text in PDF pages and images. Handwriting may need manual correction.","Open OCR workspace",()->startActivity(new Intent(this,OcrActivity.class)));
        addCard("PDF CONVERTER","Render a local PDF into ordered images and optionally rebuild a visual PDF.","Open converter",()->startActivity(new Intent(this,PdfSnapPageActivity.class)));
    }

    private void buildAi() {
        addEyebrow("WORKSPACE  /  AI READER");
        addTitle("Ask your document.");
        addBody("PageForge's built-in Groq-powered assistant answers questions about text extracted in the OCR workspace. No personal API key setup is required.");
        addCard("PAGEFORGE AI","Import a document in OCR, then ask questions here. Relevant excerpts are sent to PageForge's hosted service.","Open AI Reader",()->startActivity(new Intent(this,AiReaderActivity.class)));
    }

    private void buildSettings() {
        addEyebrow("PAGEFORGE  /  SETTINGS");
        addTitle("Preferences");
        addBody("Choose how PageForge looks and reads. After each change, the app returns to Home.");
        addCard("APPEARANCE","Switch between the warm orange light theme and low-glare dark theme.",darkMode()?"Use light theme":"Use dark theme",()->{
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("dark_mode",!darkMode()).apply();
            returnHomeAfterSetting();
        });
        addCard("CUSTOM FONT","Current font: "+PageForgeStyle.fontFamilyLabel(this)+". Import your own .ttf or .otf file.",PageForgeStyle.hasCustomFont(this)?"Choose another font":"Import .ttf / .otf font",()->pickFont());
        if(PageForgeStyle.hasCustomFont(this)) addCard("FONT RESET","Remove the imported font and return to the system sans-serif font.","Use default font",()->{
            PageForgeStyle.clearCustomFont(this);
            returnHomeAfterSetting();
        });
        addCard("FONT SIZE","Current text scale: "+Math.round(fontScale()*100)+"%.", "Change text size",()->{
            float next=fontScale()>=1.25f?0.9f:fontScale()+0.1f;
            getSharedPreferences(PREFS,MODE_PRIVATE).edit().putFloat("font_scale",next).apply();
            returnHomeAfterSetting();
        });
        addCard("ACCESSIBILITY","Enable or disable the auto-scroll service in Android settings.","Accessibility settings",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addCard("DISPLAY OVER OTHER APPS","Required for the floating capture controls.","Overlay permission",()->startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))));
        addCard("GITHUB","View the PageForge source code and release notes.","Open repository",()->{Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/ABHVIKisAFK/PageForge"));startActivity(i);});
        addBody("Captured pages are saved in Pictures/PageForge/Captures. Finished PDFs go to Documents/PageForge.");
    }

    private void pickFont(){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"font/ttf","font/otf","application/x-font-ttf","application/x-font-opentype","application/octet-stream"});
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivityForResult(i,PICK_FONT);
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==PICK_HOME_PDF && resultCode==RESULT_OK && data!=null && data.getData()!=null){
            Uri pdf = data.getData();
            try { getContentResolver().takePersistableUriPermission(pdf, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch(Exception ignored) {}
            Intent viewer = new Intent(this, PdfViewerActivity.class);
            viewer.setData(pdf);
            viewer.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(viewer);
            return;
        }
        if(requestCode==PICK_FONT && resultCode==RESULT_OK && data!=null && data.getData()!=null){
            Uri uri=data.getData();
            String name=fontDisplayName(uri);
            String lower=name==null?"":name.toLowerCase(java.util.Locale.ROOT);
            if(!lower.endsWith(".ttf")&&!lower.endsWith(".otf")){
                Toast.makeText(this,"Choose a .ttf or .otf font file.",Toast.LENGTH_LONG).show();
                showTab(0);return;
            }
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IllegalStateException("Could not open the selected font.");
                File target=new File(getFilesDir(),"pageforge-custom-font"+(lower.endsWith(".otf")?".otf":".ttf"));
                try(OutputStream out=openFileOutput(target.getName(),MODE_PRIVATE)){
                    byte[] buffer=new byte[8192];int read;long total=0;
                    while((read=in.read(buffer))!=-1){total+=read;if(total>20L*1024*1024)throw new IllegalArgumentException("Font file is larger than 20 MB.");out.write(buffer,0,read);}
                }
                Typeface.createFromFile(target);
                getSharedPreferences(PREFS,MODE_PRIVATE).edit().putString("custom_font_path",target.getAbsolutePath()).putString("custom_font_name",name).apply();
                Toast.makeText(this,"Font imported. PageForge is applying it.",Toast.LENGTH_SHORT).show();
            }catch(Exception e){
                Toast.makeText(this,"Could not use that font. Choose a valid TTF or OTF file.",Toast.LENGTH_LONG).show();
            }
            returnHomeAfterSetting();
        }
    }

    private String fontDisplayName(Uri uri){
        android.database.Cursor cursor=null;
        try{
            cursor=getContentResolver().query(uri,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null);
            if(cursor!=null&&cursor.moveToFirst()){
                int index=cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                if(index>=0){String value=cursor.getString(index);if(value!=null&&!value.isEmpty())return value;}
            }
        }catch(Exception ignored){}finally{if(cursor!=null)cursor.close();}
        String segment=uri.getLastPathSegment();
        return segment==null?"":segment;
    }

    private void returnHomeAfterSetting(){
        PageForgeStyle.applyBars(this);
        sendBroadcast(new Intent(PillService.ACTION_THEME_CHANGED));
        showTab(0);
        Toast.makeText(this,"Setting updated. Returned to Home.",Toast.LENGTH_SHORT).show();
    }

    private void buildNav() {
        nav.removeAllViews();
        String[] labels={"Home","OCR","AI","Settings"};
        for(int i=0;i<labels.length;i++) {
            final int target=i;
            TextView item=new TextView(this);
            item.setText(labels[i]);
            item.setTextSize(font(11));
            item.setGravity(Gravity.CENTER);
            item.setTypeface(PageForgeStyle.typeface(this,i==selectedTab?Typeface.BOLD:Typeface.NORMAL));
            item.setTextColor(i==selectedTab?ACCENT:mutedColor());
            item.setBackground(round(i==selectedTab?(darkMode()?Color.rgb(75,48,35):Color.rgb(255,239,226)):Color.TRANSPARENT,dp(13)));
            item.setOnClickListener(v->showTab(target));
            nav.addView(item,new LinearLayout.LayoutParams(0,-1,1f));
        }
    }

    private void addEyebrow(String s){TextView v=label(s);v.setLetterSpacing(.08f);content.addView(v);}
    private void addTitle(String s){TextView v=new TextView(this);v.setText(s);v.setTextSize(font(29));v.setTextColor(textColor());v.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD));v.setLineSpacing(0,.98f);content.addView(v,params(0,8));}
    private void addBody(String s){content.addView(body(s),params(0,16));}
    private TextView label(String s){TextView v=new TextView(this);v.setText(s);v.setTextSize(font(11));v.setTextColor(ACCENT);v.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD));return v;}
    private TextView body(String s){TextView v=new TextView(this);v.setText(s);v.setTextSize(font(14));v.setTextColor(mutedColor());v.setTypeface(PageForgeStyle.typeface(this,Typeface.NORMAL));v.setLineSpacing(dp(3),1f);return v;}

    private void addCard(String heading,String detail,String action,Runnable click) {
        LinearLayout c=card();c.addView(label(heading));
        TextView d=body(detail);c.addView(d,params(0,12));
        Button b=button(action+"  →",true);c.addView(b,new LinearLayout.LayoutParams(-1,dp(48)));
        b.setOnClickListener(v->click.run());
        content.addView(c,params(0,14));
    }

    private Button button(String s,boolean primary){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(font(14));b.setTextColor(primary?Color.WHITE:ACCENT);
        b.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD));
        b.setBackground(round(primary?Color.rgb(226,91,31):(darkMode()?Color.rgb(67,48,38):Color.rgb(255,239,226)),dp(14)));
        return b;
    }
    private LinearLayout card(){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(17),dp(17),dp(17),dp(17));c.setBackground(round(surface(),dp(18)));return c;}
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);d.setStroke(dp(1),PageForgeStyle.stroke(this));return d;}
    private LinearLayout.LayoutParams params(int top,int bottom){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);p.bottomMargin=dp(bottom);return p;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}

    private void enablePill() {
        if(authorizationCheck==null || !authorizationCheck.isChecked()) {
            Toast.makeText(this,"Confirm that you have permission to reproduce this document.",Toast.LENGTH_LONG).show();return;
        }
        getSharedPreferences(PREFS,MODE_PRIVATE).edit().putBoolean("authorized_use_confirmed",true).apply();
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},4202);return;
        }
        if(!Settings.canDrawOverlays(this)){
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName())));return;
        }
        Intent service=new Intent(this,PillService.class);
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O)startForegroundService(service);else startService(service);
        Toast.makeText(this,"PageForge capture controls enabled",Toast.LENGTH_SHORT).show();
    }
}
