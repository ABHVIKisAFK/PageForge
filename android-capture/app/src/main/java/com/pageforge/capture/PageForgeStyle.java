package com.pageforge.capture;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import java.io.File;

final class PageForgeStyle {
    private static Typeface hubhead;
    private PageForgeStyle() {}
    static boolean dark(Context c){return c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getBoolean("dark_mode",false);}
    static int background(Context c){return dark(c)?Color.rgb(24,23,24):Color.rgb(255,249,244);}
    static int surface(Context c){return dark(c)?Color.rgb(39,36,35):Color.WHITE;}
    static int primaryText(Context c){return dark(c)?Color.rgb(248,241,235):Color.rgb(48,37,29);}
    static int mutedText(Context c){return dark(c)?Color.rgb(195,181,169):Color.rgb(126,108,94);}
    static int stroke(Context c){return dark(c)?Color.rgb(75,58,48):Color.rgb(242,228,216);}
    static GradientDrawable backgroundDrawable(Context c){
        int[] colors=dark(c)
            ?new int[]{Color.rgb(31,28,29),Color.rgb(43,31,27),Color.rgb(25,24,25)}
            :new int[]{Color.rgb(255,253,250),Color.rgb(255,244,234),Color.rgb(255,249,245)};
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,colors);
        d.setGradientType(GradientDrawable.LINEAR_GRADIENT);
        return d;
    }
    static String fontFamily(Context c){return c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getString("font_family","sans-serif");}
    static boolean hasCustomFont(Context c){
        String path=c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getString("custom_font_path","");
        return !path.isEmpty()&&new File(path).isFile();
    }
    static Typeface typeface(Context c,int style){
        if(hasCustomFont(c)){
            try{return Typeface.create(Typeface.createFromFile(new File(c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getString("custom_font_path",""))),style);}
            catch(Exception ignored){}
        }
        try {
            if (hubhead == null) hubhead = Typeface.createFromAsset(c.getAssets(), "fonts/hubhead.otf");
            return Typeface.create(hubhead, style);
        } catch (Exception ignored) {
            return Typeface.create("sans-serif", style);
        }
    }
    static String fontFamilyLabel(Context c){
        if(hasCustomFont(c))return c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getString("custom_font_name","Custom font");
        String family=fontFamily(c);
        if("serif".equals(family))return "Serif";
        if("monospace".equals(family))return "Monospace";
        return "Sans";
    }
    static void clearCustomFont(Context c){
        String path=c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getString("custom_font_path","");
        if(!path.isEmpty())try{new File(path).delete();}catch(Exception ignored){}
        c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).edit().remove("custom_font_path").remove("custom_font_name").putString("font_family","sans-serif").apply();
    }
    static int font(Context c,int base){
        float scale=c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getFloat("font_scale",1f);
        return Math.round(base*Math.max(.85f,Math.min(1.35f,scale)));
    }
    static Typeface extractedTypeface(Context c,int style){
        String selected=c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getString("extracted_font","hubhead");
        if("serif".equals(selected))return Typeface.create("serif",style);
        if("sans".equals(selected))return Typeface.create("sans-serif",style);
        if("mono".equals(selected))return Typeface.create("monospace",style);
        if("custom".equals(selected)&&hasCustomFont(c)){
            try{return Typeface.create(Typeface.createFromFile(new File(c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getString("custom_font_path",""))),style);}
            catch(Exception ignored){}
        }
        return typeface(c,style);
    }
    static String extractedFontLabel(Context c){
        String selected=c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getString("extracted_font","hubhead");
        if("serif".equals(selected))return "Serif";
        if("sans".equals(selected))return "Sans";
        if("mono".equals(selected))return "Monospace";
        if("custom".equals(selected)&&hasCustomFont(c))return fontFamilyLabel(c);
        return "Hubhead";
    }
    static void applyBars(Activity a){
        boolean isDark=dark(a);int bg=background(a);
        a.getWindow().setStatusBarColor(bg);a.getWindow().setNavigationBarColor(bg);
        a.getWindow().getDecorView().setSystemUiVisibility(isDark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
}
