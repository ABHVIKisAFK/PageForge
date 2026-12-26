package com.pageforge.capture;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.graphics.Color;
import android.view.View;
import android.widget.*;
import android.view.Gravity;
import android.graphics.drawable.GradientDrawable;

public class TabletApiSettingsActivity extends Activity {
    private EditText geminiAi, geminiOcr, groq, ocrSpace, customAiKey, customAiEndpoint, customAiModel,
        customOcrKey, customOcrEndpoint, customOcrModel, aiWebsite, ocrWebsite;
    private RadioGroup aiProviders, ocrProviders;
    private Spinner aiPreset;
    private TextView status;
    private boolean advancedLinksOpen = false;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        android.content.SharedPreferences prefs = getSharedPreferences("pageforge", MODE_PRIVATE);
        migrateLegacyGeminiKey();
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(30), dp(28), dp(30), dp(36));
        root.setBackgroundColor(PageForgeStyle.background(this));
        root.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        scroll.setFillViewport(true);
        FrameLayout frame = new FrameLayout(this);
        scroll.addView(frame, new ScrollView.LayoutParams(-1, -2));
        frame.addView(root, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        frame.addOnLayoutChangeListener((v,l,t,rr,b,ol,ot,orr,ob) -> {
            int width = Math.min(rr - l, dp(1280));
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) root.getLayoutParams();
            if (lp.width != width) { lp.width = width; lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL; root.setLayoutParams(lp); }
        });
        root.addView(text("API PROVIDERS  /  SETTINGS", 11, true), params(0, 8));
        root.addView(text("API keys & providers", 32, true), params(0, 8));
        root.addView(text("Configure AI Reader and OCR separately. Requests go directly from this device to the provider you select.", 15, false), params(0, 12));
        root.addView(text("Keys are encrypted with Android Keystore and stored only on this device. Never share your keys.", 13, false), params(0, 22));

        // Tablet-native provider workspace: AI and OCR are presented side by side.
        LinearLayout providerColumns = new LinearLayout(this);
        providerColumns.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout aiColumn = new LinearLayout(this);
        aiColumn.setOrientation(LinearLayout.VERTICAL);
        LinearLayout ocrColumn = new LinearLayout(this);
        ocrColumn.setOrientation(LinearLayout.VERTICAL);
        providerColumns.addView(aiColumn, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams ocrColumnParams = new LinearLayout.LayoutParams(0, -2, 1f);
        ocrColumnParams.leftMargin = dp(22);
        providerColumns.addView(ocrColumn, ocrColumnParams);
        root.addView(providerColumns, params(0, 12));

        aiColumn.addView(section("AI PROVIDER"), params(0, 7));
        aiProviders = new RadioGroup(this); aiProviders.setOrientation(RadioGroup.VERTICAL);
        addRadio(aiProviders, "Groq", "groq"); addRadio(aiProviders, "Gemini", "gemini");
        addRadio(aiProviders, "Custom OpenAI-compatible API", "custom");
        aiColumn.addView(aiProviders, params(0, 8));
        geminiAi = keyField("Gemini API key (AI Reader only)", "gemini_ai_key"); aiColumn.addView(geminiAi, params(0, 8));
        groq = keyField("Groq API key", "groq_key"); aiColumn.addView(groq, params(0, 8));
        customAiEndpoint = field("Custom AI endpoint URL", prefs.getString("custom_ai_endpoint", ""));
        customAiModel = field("Model name (from your provider)", prefs.getString("custom_ai_model", ""));
        customAiKey = keyField("Custom AI API key", "custom_ai_key");
        aiPreset = new Spinner(this);
        String[] presetNames = {"Choose a provider preset…", "OpenAI", "OpenRouter", "DeepSeek", "Together AI", "Mistral", "Cerebras", "Fireworks AI", "Groq-compatible endpoint"};
        aiPreset.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_dropdown_item, presetNames));
        aiPreset.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onNothingSelected(AdapterView<?> parent) {}
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                String[] endpoints = {"", "https://api.openai.com/v1/chat/completions", "https://openrouter.ai/api/v1/chat/completions", "https://api.deepseek.com/chat/completions", "https://api.together.xyz/v1/chat/completions", "https://api.mistral.ai/v1/chat/completions", "https://api.cerebras.ai/v1/chat/completions", "https://api.fireworks.ai/inference/v1/chat/completions", ""};
                if (position > 0) {
                    customAiEndpoint.setText(endpoints[position]);
                    customAiModel.setText("");
                    customAiModel.setHint("Enter a model ID from " + presetNames[position]);
                    if (status != null) status.setText(presetNames[position] + " selected. Add its model ID and API key, then save and test it in AI Reader.");
                }
            }
        });
        aiColumn.addView(aiPreset, params(0, 7));
        aiColumn.addView(customAiEndpoint, params(0, 7)); aiColumn.addView(customAiModel, params(0, 7)); aiColumn.addView(customAiKey, params(0, 7));
        aiColumn.addView(text("Quick presets cover common OpenAI-compatible providers. Choose the exact model ID shown in your provider dashboard. Other providers must support the OpenAI Chat Completions request format and Bearer API-key authentication.", 12, false), params(0, 8));
        setCustomAiVisibility(false);
        aiColumn.addView(linkButton("Get Groq API key", "https://console.groq.com/keys"), params(0, 6));
        aiColumn.addView(linkButton("Get Gemini API key", "https://aistudio.google.com/api-keys"), params(0, 18));

        ocrColumn.addView(section("OCR PROVIDER"), params(0, 7));
        ocrProviders = new RadioGroup(this); ocrProviders.setOrientation(RadioGroup.VERTICAL);
        addRadio(ocrProviders, "On-device OCR (private)", "device"); addRadio(ocrProviders, "Gemini Vision OCR", "gemini"); addRadio(ocrProviders, "OCR.space", "ocrspace");
        addRadio(ocrProviders, "Custom OpenAI-compatible Vision API", "custom");
        ocrColumn.addView(ocrProviders, params(0, 8));
        geminiOcr = keyField("Gemini API key (OCR only)", "gemini_ocr_key"); ocrColumn.addView(geminiOcr, params(0, 8));
        ocrSpace = keyField("OCR.space API key", "ocrspace_key"); ocrColumn.addView(ocrSpace, params(0, 8));
        customOcrEndpoint = field("Custom OCR endpoint URL", prefs.getString("custom_ocr_endpoint", ""));
        customOcrModel = field("Vision model name (from your provider)", prefs.getString("custom_ocr_model", ""));
        customOcrKey = keyField("Custom OCR API key", "custom_ocr_key");
        ocrColumn.addView(customOcrEndpoint, params(0, 7)); ocrColumn.addView(customOcrModel, params(0, 7)); ocrColumn.addView(customOcrKey, params(0, 7));
        ocrColumn.addView(text("Custom OCR requires an OpenAI-compatible vision model that accepts image_url inputs. Text-only models will not work. Providers with a different image format or authentication need a dedicated adapter.", 12, false), params(0, 8));
        setCustomOcrVisibility(false);
        ocrColumn.addView(linkButton("Get OCR.space API key", "https://ocr.space/ocrapi"), params(0, 18));
        ocrColumn.addView(text("On-device OCR keeps page images on your phone. Online OCR providers receive page images directly using the API key you supply.", 12, false), params(0, 18));

        aiWebsite = field("Optional AI provider website URL", prefs.getString("custom_ai_website", ""));
        ocrWebsite = field("Optional OCR provider website URL", prefs.getString("custom_ocr_website", ""));
        root.addView(section("CUSTOM PROVIDER HELP"), params(0, 7));
        root.addView(aiWebsite, params(0, 7)); root.addView(linkButtonForField("Open AI provider website", aiWebsite), params(0, 7));
        root.addView(ocrWebsite, params(0, 7)); root.addView(linkButtonForField("Open OCR provider website", ocrWebsite), params(0, 12));

        status = text("Leave a saved key field blank to keep its current key.", 12, false);
        root.addView(status, params(0, 12));
        Button save = new Button(this); save.setText("Save API settings"); save.setAllCaps(false);
        save.setTextColor(Color.WHITE); save.setBackground(round(0xffe65b1f)); save.setElevation(dp(3));
        root.addView(save, params(0, 10)); save.setOnClickListener(v -> saveKeys());
        Button clear = new Button(this); clear.setText("Clear all saved API keys"); clear.setAllCaps(false);
        clear.setBackground(round(PageForgeStyle.surface(this)));
        clear.setTextColor(PageForgeStyle.primaryText(this));
        root.addView(clear, params(0, 10));
        clear.setOnClickListener(v -> new android.app.AlertDialog.Builder(this)
            .setTitle("Clear saved API keys?")
            .setMessage("This removes all saved provider keys from this device.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Clear", (d, w) -> {
                for (String key : new String[]{"gemini_ai_key","gemini_ocr_key","gemini_key","groq_key","ocrspace_key","custom_ai_key","custom_ocr_key"}) ApiKeyStore.remove(this, key);
                geminiAi.setText(""); geminiOcr.setText(""); groq.setText(""); ocrSpace.setText(""); customAiKey.setText(""); customOcrKey.setText("");
                status.setText("Saved keys cleared from this device.");
            }).show());

        check(aiProviders, prefs.getString("ai_provider", "groq"));
        String savedOcrProvider = prefs.getString("ocr_provider", "device");
        check(ocrProviders, "cloud".equals(savedOcrProvider) ? "device" : savedOcrProvider);
        updateProviderFields();
        aiProviders.setOnCheckedChangeListener((group, id) -> updateProviderFields());
        ocrProviders.setOnCheckedChangeListener((group, id) -> updateProviderFields());
        scroll.setFillViewport(true);
        root.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        setContentView(scroll);
        PageForgeMotion.apply(scroll);
        scroll.setAlpha(0f);
        scroll.setTranslationY(dp(14));
        scroll.animate().alpha(1f).translationY(0f).setDuration(300).start();
    }

    private void migrateLegacyGeminiKey() {
        String legacy = ApiKeyStore.get(this, "gemini_key");
        if (legacy.isEmpty()) return;
        try {
            if (ApiKeyStore.get(this, "gemini_ai_key").isEmpty())
                ApiKeyStore.put(this, "gemini_ai_key", legacy);
            if (ApiKeyStore.get(this, "gemini_ocr_key").isEmpty())
                ApiKeyStore.put(this, "gemini_ocr_key", legacy);
            ApiKeyStore.remove(this, "gemini_key");
        } catch (Exception error) {
            // Keep the legacy credential intact if migration cannot be completed.
        }
    }

    private void updateProviderFields() {
        setCustomAiVisibility("custom".equals(selected(aiProviders, "groq")));
        setCustomOcrVisibility("custom".equals(selected(ocrProviders, "device")));
    }
    private void setCustomAiVisibility(boolean visible) {
        int state = visible ? View.VISIBLE : View.GONE;
        aiPreset.setVisibility(state); customAiEndpoint.setVisibility(state); customAiModel.setVisibility(state); customAiKey.setVisibility(state);
    }
    private void setCustomOcrVisibility(boolean visible) {
        int state = visible ? View.VISIBLE : View.GONE;
        customOcrEndpoint.setVisibility(state); customOcrModel.setVisibility(state); customOcrKey.setVisibility(state);
    }

    private void saveKeys() {
        try {
            saveKey(geminiAi,"gemini_ai_key"); saveKey(geminiOcr,"gemini_ocr_key"); saveKey(groq,"groq_key"); saveKey(ocrSpace,"ocrspace_key");
            saveKey(customAiKey,"custom_ai_key"); saveKey(customOcrKey,"custom_ocr_key");
            String ai = selected(aiProviders,"groq"), ocr = selected(ocrProviders,"device");
            if ("cloud".equals(ocr)) ocr = "device";
            if ("custom".equals(ai) && (!customAiEndpoint.getText().toString().trim().isEmpty() || !customAiModel.getText().toString().trim().isEmpty())) validateCustom(customAiEndpoint.getText().toString(), customAiModel.getText().toString(), "AI");
            if ("custom".equals(ocr)) { validateCustom(customOcrEndpoint.getText().toString(), customOcrModel.getText().toString(), "OCR"); if (ApiKeyStore.get(this, "custom_ocr_key").isEmpty()) throw new Exception("Add your custom OCR API key."); }
            if ("gemini".equals(ai) && ApiKeyStore.get(this, "gemini_ai_key").isEmpty()) throw new Exception("Add your Gemini AI Reader API key.");
            if ("ocrspace".equals(ocr) && ApiKeyStore.get(this, "ocrspace_key").isEmpty()) throw new Exception("Add your OCR.space API key.");
            if ("gemini".equals(ocr) && ApiKeyStore.get(this, "gemini_ocr_key").isEmpty()) throw new Exception("Add your separate Gemini OCR API key or select on-device OCR.");
            getSharedPreferences("pageforge", MODE_PRIVATE).edit()
                .putString("ai_provider", ai).putString("ocr_provider", ocr)
                .putString("custom_ai_endpoint", customAiEndpoint.getText().toString().trim())
                .putString("custom_ai_model", customAiModel.getText().toString().trim())
                .putString("custom_ocr_endpoint", customOcrEndpoint.getText().toString().trim())
                .putString("custom_ocr_model", customOcrModel.getText().toString().trim())
                .putString("custom_ai_website", aiWebsite.getText().toString().trim())
                .putString("custom_ocr_website", ocrWebsite.getText().toString().trim()).apply();
            geminiAi.setText(""); geminiOcr.setText(""); groq.setText(""); ocrSpace.setText(""); customAiKey.setText(""); customOcrKey.setText("");
            status.setText("Settings saved. Keys are encrypted on this device." + ("ocrspace".equals(ocr) ? " OCR.space is now your primary OCR provider." : ""));
            Toast.makeText(this, "API settings saved", Toast.LENGTH_SHORT).show();
        } catch (Exception error) { status.setText("Could not save settings: " + error.getMessage()); }
    }
    private void validateCustom(String endpoint, String model, String label) throws Exception {
        if (endpoint.trim().isEmpty() || model.trim().isEmpty()) throw new Exception("Enter the custom " + label + " endpoint and model.");
        Uri uri = Uri.parse(endpoint.trim());
        String scheme = uri.getScheme();
        if (uri.getHost() == null || !"https".equalsIgnoreCase(scheme))
            throw new Exception(label + " endpoint must use HTTPS.");
    }
    private void saveKey(EditText field, String name) throws Exception {
        String value = field.getText().toString().trim(); if (!value.isEmpty()) ApiKeyStore.put(this,name,value);
    }
    private void open(String value) {
        try {
            Uri uri=Uri.parse(value.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) && !"http".equalsIgnoreCase(uri.getScheme())) throw new Exception();
            startActivity(new Intent(Intent.ACTION_VIEW,uri));
        } catch(Exception e) { Toast.makeText(this,"Enter a valid website URL first.",Toast.LENGTH_SHORT).show(); }
    }
    private Button linkButton(String label,String url) {
        Button b=new Button(this); b.setText(label); b.setAllCaps(false); b.setBackground(round(PageForgeStyle.surface(this))); b.setTextColor(PageForgeStyle.primaryText(this)); b.setOnClickListener(v->open(url)); return b;
    }
    private Button linkButtonForField(String label,EditText field) {
        Button b=new Button(this); b.setText(label); b.setAllCaps(false); b.setBackground(round(PageForgeStyle.surface(this))); b.setTextColor(PageForgeStyle.primaryText(this)); b.setOnClickListener(v->open(field.getText().toString())); return b;
    }
    private void addRadio(RadioGroup group,String label,String value) {
        RadioButton b=new RadioButton(this); b.setId(View.generateViewId()); b.setText(label); b.setTag(value);
        b.setTextColor(PageForgeStyle.primaryText(this)); group.addView(b);
    }
    private void check(RadioGroup group,String value) {
        for(int i=0;i<group.getChildCount();i++){RadioButton b=(RadioButton)group.getChildAt(i);if(value.equals(b.getTag())){b.setChecked(true);return;}}
    }
    private String selected(RadioGroup group,String fallback) {
        int id=group.getCheckedRadioButtonId(); return id==-1?fallback:String.valueOf(group.findViewById(id).getTag());
    }
    private EditText keyField(String hint,String keyName) {
        EditText e=field(hint,""); e.setHint(ApiKeyStore.get(this,keyName).isEmpty()?hint:hint+" already saved · enter to replace");
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD); return e;
    }
    private EditText field(String hint,String value) {
        EditText e=new EditText(this); e.setSingleLine(true); e.setTextSize(14); e.setText(value);
        e.setTextColor(PageForgeStyle.primaryText(this)); e.setHintTextColor(PageForgeStyle.mutedText(this)); e.setHint(hint);
        e.setPadding(dp(12),dp(10),dp(12),dp(10)); e.setBackground(round(PageForgeStyle.surface(this))); return e;
    }
    private TextView section(String s){
        TextView t=text(s,11,true);
        t.setTextColor(0xffe66725);
        t.setLetterSpacing(0.08f);
        t.setPadding(dp(12),dp(11),dp(12),dp(11));
        t.setBackground(round(PageForgeStyle.surface(this)));
        return t;
    }
    private TextView text(String s,int size,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(PageForgeStyle.font(this,size));t.setTextColor(PageForgeStyle.primaryText(this));t.setTypeface(PageForgeStyle.typeface(this,bold?1:0));t.setLineSpacing(dp(3),1f);return t;}
    private GradientDrawable round(int color){
        GradientDrawable d=new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(16));
        d.setStroke(dp(1), PageForgeStyle.dark(this) ? 0xff51463f : 0xffeee0d5);
        return d;
    }
    private int withAlpha(int color,int alpha){return (color & 0x00ffffff) | (alpha << 24);}
    private LinearLayout.LayoutParams params(int top,int bottom){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(Math.max(6, top));
        p.bottomMargin=dp(Math.max(8, bottom));
        return p;
    }
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
