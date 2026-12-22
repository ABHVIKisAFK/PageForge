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
import android.database.Cursor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Locale;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final int ACCENT = Color.rgb(230,103,37);
    private static final int PICK_APP_FONT = 7402;
    private int bg(){return darkMode()?Color.rgb(25,25,27):Color.rgb(255,248,242);}
    private int surface(){return darkMode()?Color.rgb(38,38,41):Color.WHITE;}
    private int textColor(){return darkMode()?Color.rgb(245,240,235):Color.rgb(48,37,29);}
    private int mutedColor(){return darkMode()?Color.rgb(190,180,170):Color.rgb(126,108,94);}
    private boolean darkMode(){return getSharedPreferences("pageforge",MODE_PRIVATE).getBoolean("dark_mode",false);}
    private float fontScale(){return getSharedPreferences("pageforge",MODE_PRIVATE).getFloat("font_scale",1.0f);}
    private int font(int base){return Math.round(base*fontScale());}
    private LinearLayout root, content, nav;
    private HorizontalScrollView navScroll;
    private CheckBox authorizationCheck;
    private TextView statusText;
    private int selectedTab = 0;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(bg());
        getWindow().setNavigationBarColor(bg());
        getWindow().getDecorView().setSystemUiVisibility(darkMode()?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg());
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.addView(content);
        navScroll = new HorizontalScrollView(this);
        navScroll.setHorizontalScrollBarEnabled(false);
        navScroll.setFillViewport(false);
        nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setPadding(dp(8),dp(7),dp(8),dp(7));
        nav.setBackground(round(surface(),dp(22)));
        nav.setElevation(dp(5));
        navScroll.addView(nav,new HorizontalScrollView.LayoutParams(-2,-1));
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        LinearLayout.LayoutParams navParams=new LinearLayout.LayoutParams(-1,dp(66));
        navParams.setMargins(dp(12),dp(5),dp(12),dp(10));
        root.addView(navScroll,navParams);
        setContentView(root);
        if(state!=null) selectedTab=state.getInt("selected_tab",0);
        showTab(selectedTab);
        UpdateChecker.check(this, false);
    }

    @Override protected void onResume() {
        super.onResume();
        UpdateChecker.resume(this);
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("selected_tab",selectedTab);
        super.onSaveInstanceState(outState);
    }

    private void showTab(int tab) {
        selectedTab=tab;
        content.removeAllViews();
        content.setPadding(dp(20),dp(18),dp(20),dp(28));
        addBrandHeader();
        switch(tab) {
            case 0: buildHome(); break;
            case 1: buildCapture(); break;
            case 2: buildOcr(); break;
            case 3: buildAi(); break;
            case 4: buildSettings(); break;
            case 5: buildFiles(); break;
            case 6: buildPhotoPdf(); break;
        }
        buildNav();
        PageForgeMotion.refresh(content);
        PageForgeMotion.refresh(nav);
    }

    private void addBrandHeader() {
        TextView brand=new TextView(this);
        brand.setText("PageForge");
        brand.setTextSize(font(25));
        brand.setTextColor(textColor());
        brand.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD));
        brand.setGravity(Gravity.CENTER);
        brand.setLetterSpacing(.015f);
        LinearLayout.LayoutParams p=params(0,2);
        content.addView(brand,p);
        TextView subtitle=body("DOCUMENT WORKSPACE  ·  OCR  ·  RECONSTRUCTION");
        subtitle.setGravity(Gravity.CENTER);
        subtitle.setTextSize(font(9));
        subtitle.setLetterSpacing(.11f);
        content.addView(subtitle,params(0,22));
    }

    private void buildHome() {
        addEyebrow("WORKSPACE");
        addTitle("Start here.");
        addBody("Choose one of the three main tools.");
        addCard("OCR", "Recognise text from a PDF or image, then export it as PDF or TXT.", "Open OCR", () -> startActivity(new Intent(this,OcrActivity.class)));
        addCard("EXTRACTION VIA PILL", "Use the floating extraction controls with a document viewer you can access normally.", "Open extraction", () -> showTab(1));
        addCard("PHOTOS TO PDF", "Combine photos from your phone or captured PageForge pages into a single PDF.", "Open Photos to PDF", () -> showTab(6));
        addCard("VIEWER", "Browse and open your saved PDFs, text documents and captured pages.", "Open Viewer", () -> startActivity(new Intent(this,SavedFilesActivity.class)));
    }

    private void buildCapture() {
        addEyebrow("WORKSPACE  /  CAPTURE");
        addTitle("Viewer capture");
        addBody("PageForge automatically scrolls, waits for the page to settle, then captures it. Use this with a document you are authorised to reproduce.");
        LinearLayout c=card();
        c.addView(label("PERMISSION CHECK"));
        authorizationCheck=new CheckBox(this);
        authorizationCheck.setText("I own this document or have permission to capture and reproduce it.");
        authorizationCheck.setTextColor(textColor()); authorizationCheck.setTextSize(font(14));
        authorizationCheck.setButtonTintList(ColorStateList.valueOf(ACCENT));
        c.addView(authorizationCheck);
        content.addView(c,params(0,14));
        addCard("REQUIRED: BACKGROUND BATTERY ACCESS","For reliable capture on Vivo phones, set PageForge battery usage to Unrestricted / Allow background activity and enable Autostart if available. If battery restrictions remain on, Vivo may stop PageForge in the background and automatic scrolling or capture can fail. Other PageForge tools remain available.","Open PageForge app settings",()->openBatterySettings());
        addCard("AUTO-SCROLL ACCESS","Enable PageForge's accessibility service for automatic scrolling.","Accessibility settings",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addCard("FLOATING CONTROLS","Enable the extraction controls after confirming permission.","Enable extraction tool",()->enablePill());
        addCard("STOP CAPTURE AND REMOVE PILL","Stop any active capture and remove the floating PageForge control from the screen.","Stop and remove pill",()->stopCaptureAndRemovePill());
        statusText=body("Capture status and permission guidance will appear here.");
        content.addView(statusText,params(0,12));
    }

    private void buildOcr() {
        addEyebrow("WORKSPACE  /  OCR");
        addTitle("Extract readable text.");
        addBody("Import a PDF or image. PageForge processes pages individually, saves progress automatically and can resume after temporary service limits.");
        addCard("OCR DOCUMENTS", "Recognise printed text in PDF pages and images. Handwriting may need manual correction.", "Open OCR workspace", () -> startActivity(new Intent(this,OcrActivity.class)));
        addCard("PDF CONVERTER", "The original page-to-image converter remains available.", "Open converter", () -> startActivity(new Intent(this,PdfSnapPageActivity.class)));
    }

    private void buildAi() {
        addEyebrow("WORKSPACE  /  AI READER");
        addTitle("Ask your document.");
        addBody("Ask questions about imported PDFs or text extracted in the OCR workspace. PDFs can be read directly in the AI Reader.");
        addCard("AI READER", "Import any PDF or use saved extracted text, then ask questions about its contents.", "Open AI Reader", () -> startActivity(new Intent(this,AiReaderActivity.class)));
    }

    private void buildConvert() {
        addEyebrow("WORKSPACE  /  CONVERT");
        addTitle("PDF snap-page");
        addBody("Import a PDF stored on your device. Render pages as images and optionally rebuild them into a visual PDF.");
        addCard("LOCAL PDF","Choose a file, set image resolution and quality, then export the pages.","Choose a PDF",()->startActivity(new Intent(this,PdfSnapPageActivity.class)));
        addCard("NO VIEWER REQUIRED","This workflow works independently from viewer capture and its scrolling permissions.","Open converter",()->startActivity(new Intent(this,PdfSnapPageActivity.class)));
    }

    private void buildPhotoPdf() {
        addEyebrow("WORKSPACE  /  PHOTO TO PDF");
        addTitle("Make a PDF from photos.");
        addBody("Combine multiple images into one PDF. Choose photos from your device or select extracted pages saved privately by PageForge.");
        addCard("PHOTO TO PDF", "Select multiple images, keep their chosen order, and export one PDF into the PageForge Viewer library.", "Choose photos", () -> startActivity(new Intent(this,PhotoToPdfActivity.class)));
        addCard("EXTRACTED PAGE PDF", "Turn the captured photos stored inside PageForge into a PDF without first saving them to your phone Gallery.", "Convert captured photos", () -> startActivity(new Intent(this,PhotoToPdfActivity.class)));
    }

    private void buildFiles() {
        addEyebrow("WORKSPACE  /  LIBRARY");
        addTitle("Viewer");
        addBody("Open saved PDFs, exported text files and captured pages.");
        addCard("DOCUMENT LIBRARY","Browse and open your saved documents.","Open Viewer",()->startActivity(new Intent(this,SavedFilesActivity.class)));
    }

    private void buildSettings() {
        addEyebrow("PAGEFORGE  /  SETTINGS");
        addTitle("Preferences");
        addBody("Manage the permissions, appearance and behaviour used by PageForge.");
        addCard("APPEARANCE", "Switch between the warm light theme and a low-glare dark theme.", darkMode()?"Use light theme":"Use dark theme", () -> {
            getSharedPreferences("pageforge",MODE_PRIVATE).edit().putBoolean("dark_mode",!darkMode()).apply();
            recreate();
        });
        addCard("FONT FAMILY", "Current font: "+(getSharedPreferences("pageforge",MODE_PRIVATE).getString("custom_app_font_name","").isEmpty()?PageForgeStyle.fontFamilyLabel(this):getSharedPreferences("pageforge",MODE_PRIVATE).getString("custom_app_font_name",""))+". Choose a built-in font or import your own.", "Change built-in font", () -> { getSharedPreferences("pageforge",MODE_PRIVATE).edit().remove("custom_app_font_path").remove("custom_app_font_name").apply(); PageForgeStyle.cycleFontFamily(this); recreate(); });
        addCard("CUSTOM APP FONT", "Import a .TTF or .OTF font. This changes the app interface only, not reconstructed PDF typography.", "Import TTF / OTF", () -> pickAppFont());
        LinearLayout fontCard=card();
        fontCard.addView(label("TEXT SIZE"));
        TextView sizeValue=body("Text scale: "+Math.round(fontScale()*100)+"%");
        fontCard.addView(sizeValue,params(0,8));
        SeekBar sizeSlider=new SeekBar(this);
        sizeSlider.setMax(80); sizeSlider.setProgress(Math.max(0,Math.min(80,Math.round((fontScale()-0.8f)*100))));
        sizeSlider.setProgressTintList(ColorStateList.valueOf(ACCENT));
        sizeSlider.setThumbTintList(ColorStateList.valueOf(ACCENT));
        fontCard.addView(sizeSlider,new LinearLayout.LayoutParams(-1,dp(42)));
        sizeSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar seekBar,int progress,boolean fromUser){float scale=0.8f+progress/100f;sizeValue.setText("Text scale: "+Math.round(scale*100)+"%");if(fromUser)getSharedPreferences("pageforge",MODE_PRIVATE).edit().putFloat("font_scale",scale).apply();}
            public void onStartTrackingTouch(SeekBar seekBar){}
            public void onStopTrackingTouch(SeekBar seekBar){recreate();}
        });
        content.addView(fontCard,params(0,14));
        LinearLayout storageCard=card();
        storageCard.addView(label("CAPTURE PHOTO STORAGE"));
        TextView storageHint=body("Choose the default for every new capture. PageForge-only photos stay private in the app. You can still save individual photos to your phone Gallery from Viewer.");
        storageCard.addView(storageHint,params(0,8));
        android.widget.RadioGroup storageChoices=new android.widget.RadioGroup(this);
        storageChoices.setOrientation(android.widget.RadioGroup.VERTICAL);
        android.widget.RadioButton appStorage=new android.widget.RadioButton(this);
        appStorage.setText("Keep photos in PageForge only");
        appStorage.setTextColor(textColor());
        android.widget.RadioButton galleryStorage=new android.widget.RadioButton(this);
        appStorage.setId(View.generateViewId());
        galleryStorage.setId(View.generateViewId());
        galleryStorage.setText("Save captured photos to phone Gallery");
        galleryStorage.setTextColor(textColor());
        storageChoices.addView(appStorage);
        storageChoices.addView(galleryStorage);
        String photoStorage=getSharedPreferences("pageforge",MODE_PRIVATE).getString("capture_photo_storage","app");
        appStorage.setChecked(!"gallery".equals(photoStorage));
        galleryStorage.setChecked("gallery".equals(photoStorage));
        storageChoices.setOnCheckedChangeListener((group,checkedId)->getSharedPreferences("pageforge",MODE_PRIVATE)
                .edit().putString("capture_photo_storage",checkedId==galleryStorage.getId()?"gallery":"app").apply());
        storageCard.addView(storageChoices,params(4,0));
        content.addView(storageCard,params(0,14));
        addCard("RESET DISPLAY", "Return the app to its default font size and light appearance.", "Reset appearance", () -> {
            getSharedPreferences("pageforge",MODE_PRIVATE).edit().putBoolean("dark_mode",false).putFloat("font_scale",1.0f).putString("font_family","hubhead").remove("custom_app_font_path").remove("custom_app_font_name").apply();
            recreate();
        });
        addCard("BACKGROUND BATTERY ACCESS","Recommended for reliable automatic scrolling and capture. Set PageForge to Unrestricted / Allow background activity and enable Autostart if your phone provides it. Battery restrictions can cause Vivo to stop the service in the background.","Open PageForge app settings",()->openBatterySettings());
        addCard("ACCESSIBILITY","Enable or disable the auto-scroll service in Android settings.","Accessibility settings",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addCard("DISPLAY OVER OTHER APPS","Required for the floating capture controls.","Overlay permission",()->{
            Intent i=new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:"+getPackageName()));
            startActivity(i);
        });
        addCard("API KEYS & PROVIDERS", "Connect Groq, Gemini, OCR.space or a custom compatible provider. Keys are encrypted on this device.", "Manage API settings", () -> startActivity(new Intent(this,ApiSettingsActivity.class)));
        addCard("AI READER", "Open the document assistant and ask questions about your files.", "Open AI Reader", () -> startActivity(new Intent(this,AiReaderActivity.class)));
        addCard("APP UPDATES", "Check GitHub for the latest signed PageForge release. Updates are downloaded in the background and verified against this app’s signing key.", "Check for updates", () -> UpdateChecker.check(this,true));
        addCard("GITHUB", "View the PageForge source code and release notes.", "Open repository", () -> { Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/ABHVIKisAFK/PageForge")); startActivity(i); });
        addBody("Captured photos follow your storage preference. Finished capture PDFs are saved to Documents/PageForge.");
    }

    private void buildNav() {
        nav.removeAllViews();
        String[] labels={"Home","Capture","OCR","AI","Photos","Viewer","Settings"};
        int[] targets={0,1,2,3,6,5,4};
        for(int i=0;i<labels.length;i++) {
            final int target=targets[i];
            boolean selected = selectedTab==target;
            TextView item=new TextView(this);
            item.setText(labels[i]);
            item.setTextSize(font(11));
            item.setMinWidth(dp(68));
            item.setPadding(dp(11),0,dp(11),0);
            item.setGravity(Gravity.CENTER);
            item.setTypeface(PageForgeStyle.typeface(this,selected?Typeface.BOLD:Typeface.NORMAL));
            item.setTextColor(selected?ACCENT:mutedColor());
            item.setBackground(round(selected?(darkMode()?Color.rgb(75,48,35):Color.rgb(255,239,226)):surface(),dp(14)));
            item.setOnClickListener(v->{if(target==5)startActivity(new Intent(this,SavedFilesActivity.class));else showTab(target);});
            LinearLayout.LayoutParams tabParams=new LinearLayout.LayoutParams(-2,-1);
            tabParams.setMargins(dp(4),0,dp(4),0);
            nav.addView(item,tabParams);
            if(selected) item.post(()->navScroll.smoothScrollTo(Math.max(0,item.getLeft()-dp(12)),0));
        }
    }

    private void addEyebrow(String s){ TextView v=label(s); v.setLetterSpacing(.08f); content.addView(v); }
    private void addTitle(String s){ TextView v=new TextView(this); v.setText(s); v.setTextSize(font(29)); v.setTextColor(textColor()); v.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD)); v.setLineSpacing(0,.98f); LinearLayout.LayoutParams p=params(0,8); content.addView(v,p); }
    private void addBody(String s){ TextView v=body(s); content.addView(v,params(0,16)); }
    private TextView label(String s){ TextView v=new TextView(this); v.setText(s); v.setTextSize(font(11)); v.setTextColor(ACCENT); v.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD)); return v; }
    private TextView body(String s){ TextView v=new TextView(this); v.setText(s); v.setTextSize(font(14)); v.setTextColor(mutedColor()); v.setLineSpacing(dp(3),1f); return v; }

    private void addCard(String heading,String detail,String action,Runnable click) {
        LinearLayout c=card(); c.addView(label(heading));
        TextView d=body(detail); c.addView(d,params(0,12));
        Button b=new Button(this); b.setText(action+"  →"); b.setAllCaps(false); b.setTextSize(font(14)); b.setTextColor(Color.WHITE);
        b.setTypeface(PageForgeStyle.typeface(this,Typeface.BOLD)); b.setBackground(round(Color.rgb(226,91,31),dp(14)));
        b.setOnClickListener(v->click.run()); c.addView(b,new LinearLayout.LayoutParams(-1,dp(48)));
        content.addView(c,params(0,14));
    }

    private LinearLayout card(){ LinearLayout c=new LinearLayout(this); c.setOrientation(LinearLayout.VERTICAL); c.setPadding(dp(18),dp(18),dp(18),dp(18)); c.setBackground(round(surface(),dp(20))); c.setElevation(dp(2)); return c; }
    private GradientDrawable round(int color,int radius){ GradientDrawable d=new GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); d.setStroke(dp(1),darkMode()?Color.rgb(65,58,53):Color.rgb(245,232,220)); return d; }
    private LinearLayout.LayoutParams params(int top,int bottom){ LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.topMargin=dp(top); p.bottomMargin=dp(bottom); return p; }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}


    private void pickAppFont() {
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"font/otf","font/ttf","application/x-font-otf","application/x-font-ttf"});
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent,PICK_APP_FONT);
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=PICK_APP_FONT||resultCode!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        try {
            String displayName="custom-font.ttf";
            try(Cursor cursor=getContentResolver().query(uri,null,null,null,null)) {
                if(cursor!=null&&cursor.moveToFirst()) {
                    int index=cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if(index>=0)displayName=cursor.getString(index);
                }
            }
            String lower=displayName.toLowerCase(Locale.ROOT);
            if(!lower.endsWith(".ttf")&&!lower.endsWith(".otf"))throw new IllegalArgumentException("Choose a .TTF or .OTF file.");
            File target=new File(getFilesDir(),"pageforge_app_font"+(lower.endsWith(".otf")?".otf":".ttf"));
            try(InputStream in=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(target)) {
                if(in==null)throw new IllegalStateException("Could not read the font.");
                byte[] buffer=new byte[8192];int count;while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
            }
            Typeface.createFromFile(target);
            getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("custom_app_font_path",target.getAbsolutePath()).putString("custom_app_font_name",displayName).apply();
            Toast.makeText(this,"App font applied: "+displayName,Toast.LENGTH_LONG).show();
            recreate();
        } catch(Exception error) {
            Toast.makeText(this,"Could not import font: "+error.getMessage(),Toast.LENGTH_LONG).show();
        }
    }

    private void openBatterySettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName()));
        startActivity(intent);
    }

    private void stopCaptureAndRemovePill() {
        Intent stop = new Intent(this, CaptureService.class);
        stop.setAction(CaptureService.ACTION_STOP_AND_DISMISS);
        startService(stop);
        Toast.makeText(this, "Capture stopped and floating pill removed.", Toast.LENGTH_SHORT).show();
    }

    private void enablePill() {
        if(authorizationCheck==null || !authorizationCheck.isChecked()) {
            Toast.makeText(this,"Confirm that you have permission to reproduce this document.",Toast.LENGTH_LONG).show(); return;
        }
        getSharedPreferences("pageforge",MODE_PRIVATE).edit().putBoolean("authorized_use_confirmed",true).apply();
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},4202); return;
        }
        if(!Settings.canDrawOverlays(this)) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))); return;
        }
        Intent service=new Intent(this,PillService.class);
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O) startForegroundService(service); else startService(service);
        Toast.makeText(this,"PageForge capture controls enabled",Toast.LENGTH_SHORT).show();
    }
}
