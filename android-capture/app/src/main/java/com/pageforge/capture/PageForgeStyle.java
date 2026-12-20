package com.pageforge.capture;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.view.View;

final class PageForgeStyle {
    private PageForgeStyle() {}
    static boolean dark(Context c) {
        return c.getSharedPreferences("pageforge", Context.MODE_PRIVATE).getBoolean("dark_mode", false);
    }
    static int background(Context c) { return dark(c) ? Color.rgb(25,25,27) : Color.rgb(255,248,242); }
    static int surface(Context c) { return dark(c) ? Color.rgb(38,38,41) : Color.WHITE; }
    static int primaryText(Context c) { return dark(c) ? Color.rgb(245,240,235) : Color.rgb(48,37,29); }
    static int mutedText(Context c) { return dark(c) ? Color.rgb(190,180,170) : Color.rgb(126,108,94); }
    static int stroke(Context c) { return dark(c) ? Color.rgb(65,58,53) : Color.rgb(242,228,216); }
    private static Typeface hubhead;
    private static Typeface importedAppFont;
    private static String importedAppFontPath = "";\n    private static Typeface importedAppFont;\n    private static String importedAppFontPath = "";
    static String fontFamily(Context c) {
        return c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getString("font_family","hubhead");
    }
    static Typeface typeface(Context c, int style) {
        String customPath = c.getSharedPreferences("pageforge", Context.MODE_PRIVATE).getString("custom_app_font_path", "");
        if (!customPath.isEmpty()) {
            try {
                if (!customPath.equals(importedAppFontPath) || importedAppFont == null) {
                    importedAppFont = Typeface.createFromFile(customPath);
                    importedAppFontPath = customPath;
                }
                return Typeface.create(importedAppFont, style);
            } catch (RuntimeException ignored) { importedAppFont = null; importedAppFontPath = ""; }
        }
        if ("hubhead".equals(fontFamily(c))) {
            try {
                if (hubhead == null) hubhead = Typeface.createFromAsset(c.getAssets(),"fonts/hubhead.otf");
                return Typeface.create(hubhead,style);
            } catch (RuntimeException ignored) { return Typeface.create("sans-serif",style); }
        }
        return Typeface.create(fontFamily(c),style);
    }
    static String fontFamilyLabel(Context c) {
        String family=fontFamily(c);
        if ("hubhead".equals(family)) return "Hubhead";
        if ("serif".equals(family)) return "Serif";
        if ("monospace".equals(family)) return "Monospace";
        return "Sans";
    }
    static void cycleFontFamily(Context c) {
        String current=fontFamily(c);
        String next="hubhead".equals(current)?"sans-serif":"sans-serif".equals(current)?"serif":"serif".equals(current)?"monospace":"hubhead";
        c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).edit().putString("font_family",next).apply();
    }
    static int font(Context c, int base) {
        float scale=c.getSharedPreferences("pageforge",Context.MODE_PRIVATE).getFloat("font_scale",1.0f);
        return Math.round(base*Math.max(0.85f,Math.min(1.3f,scale)));
    }
    static void applyBars(Activity a) {
        int bg=background(a);
        a.getWindow().setStatusBarColor(bg);
        a.getWindow().setNavigationBarColor(bg);
        int flags=dark(a)?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        a.getWindow().getDecorView().setSystemUiVisibility(flags);
    }
}
