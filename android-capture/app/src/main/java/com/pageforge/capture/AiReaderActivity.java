package com.pageforge.capture;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AiReaderActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private LinearLayout messages;
    private EditText question, endpointInput;
    private Button send, testConnection;
    private String documentText="";
    private boolean busy=false;
    private String endpoint(){String saved=getSharedPreferences("pageforge",MODE_PRIVATE).getString("ai_endpoint","").trim();String value=saved.isEmpty()?BuildConfig.PAGEFORGE_AI_URL.trim():saved;return value.replaceAll("/+$","");}
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);PageForgeStyle.applyBars(this);
        documentText=getSharedPreferences("pageforge",MODE_PRIVATE).getString("last_ocr_text","");
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(16),dp(18),dp(16),dp(14));root.setBackground(PageForgeStyle.backgroundDrawable(this));
        root.addView(text("PAGEFORGE  /  AI READER",11,0xffe66725,true));
        TextView title=text("Ask your document.",27,0xff30251d,true);LinearLayout.LayoutParams tp=wrap();tp.topMargin=dp(7);root.addView(title,tp);
        TextView doc=text(documentText.isEmpty()?"No OCR text found. Import a PDF or image in the OCR tab first.":"Document loaded · "+documentText.length()+" characters",12,0xff7e6c5e,false);
        LinearLayout.LayoutParams dp=wrap();dp.topMargin=dp(5);dp.bottomMargin=dp(6);root.addView(doc,dp);
        TextView privacy=text("PageForge AI is powered by Groq. You use the shared PageForge-hosted service and do not need to add an AI provider key. When you ask a question, relevant extracted text is sent over HTTPS to that service.",12,0xff7e6c5e,false);
        LinearLayout.LayoutParams pp=wrap();pp.bottomMargin=dp(10);root.addView(privacy,pp);
        endpointInput=new EditText(this);
        endpointInput.setSingleLine(true);
        endpointInput.setTextSize(PageForgeStyle.font(this,12));
        endpointInput.setTextColor(PageForgeStyle.primaryText(this));
        endpointInput.setHintTextColor(PageForgeStyle.mutedText(this));
        endpointInput.setHint("PageForge AI Worker URL (https://...)");
        endpointInput.setBackground(round(PageForgeStyle.surface(this),dp(12)));
        endpointInput.setPadding(dp(12),dp(9),dp(12),dp(9));
        String savedEndpoint=getSharedPreferences("pageforge",MODE_PRIVATE).getString("ai_endpoint","");
        endpointInput.setText(savedEndpoint.isEmpty()?BuildConfig.PAGEFORGE_AI_URL:savedEndpoint);
        root.addView(endpointInput,withBottom(7));
        LinearLayout connectionRow=new LinearLayout(this);
        connectionRow.setOrientation(LinearLayout.HORIZONTAL);
        Button saveEndpoint=button("Save URL",false);
        testConnection=button("Test connection",false);
        connectionRow.addView(saveEndpoint,new LinearLayout.LayoutParams(0,dp(44),1f));
        LinearLayout.LayoutParams testParams=new LinearLayout.LayoutParams(0,dp(44),1f);
        testParams.leftMargin=dp(8);
        connectionRow.addView(testConnection,testParams);
        root.addView(connectionRow,withBottom(10));
        saveEndpoint.setOnClickListener(v->{
            String value=endpointInput.getText().toString().trim().replaceAll("/+$","");
            if(!value.startsWith("https://")){endpointInput.setError("Enter your HTTPS Worker URL");return;}
            getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("ai_endpoint",value).apply();
            if(!documentText.isEmpty())send.setEnabled(true);
            Toast.makeText(this,"AI service URL saved.",Toast.LENGTH_SHORT).show();
        });
        testConnection.setOnClickListener(v->testConnection());
        ScrollView scroll=new ScrollView(this);messages=new LinearLayout(this);messages.setOrientation(1);scroll.addView(messages);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));
        question=new EditText(this);question.setHint("Ask something about this document…");question.setTextSize(PageForgeStyle.font(this,14));question.setTypeface(PageForgeStyle.typeface(this,Typeface.NORMAL));question.setMinLines(2);question.setMaxLines(4);question.setGravity(Gravity.TOP);question.setTextColor(PageForgeStyle.primaryText(this));question.setHintTextColor(PageForgeStyle.mutedText(this));question.setBackground(round(PageForgeStyle.surface(this),dp(14)));question.setPadding(dp(13),dp(10),dp(13),dp(10));LinearLayout.LayoutParams qp=wrap();qp.topMargin=dp(10);root.addView(question,qp);
        send=button("Ask PageForge AI",true);LinearLayout.LayoutParams bp=wrap();bp.topMargin=dp(8);root.addView(send,bp);send.setOnClickListener(v->submit());
        addMessage("PageForge","Answers are based on text extracted in the OCR tab. Page references are included when available.");
        if(documentText.isEmpty())send.setEnabled(false);
        if(endpoint().isEmpty()){addMessage("Setup needed","Enter the HTTPS PageForge AI Worker URL above, then test the connection. The Groq key stays on the server.");send.setEnabled(false);}
        setContentView(root);
    }
    private void submit(){
        if(busy)return;String q=question.getText().toString().trim();
        if(documentText.isEmpty()){Toast.makeText(this,"Import a document in OCR first.",Toast.LENGTH_SHORT).show();return;}
        if(q.isEmpty()){question.setError("Enter a question");return;}
        String base=endpoint();
        if(base.isEmpty()){endpointInput.setError("Enter the HTTPS Worker URL first");return;}
        String context=selectRelevantPages(documentText,q,22000);addMessage("You",q);question.setText("");addMessage("PageForge","Thinking…");
        busy=true;send.setEnabled(false);send.setText("Connecting…");
        worker.execute(()->{String answer;try{answer=request(base+"/v1/chat",q,context);}catch(Exception e){answer="Request failed: "+(e.getMessage()==null?"Check your connection and try again.":e.getMessage());}
            final String finalAnswer=answer;main.post(()->{int last=messages.getChildCount()-1;if(last>=0)messages.removeViewAt(last);addMessage("Groq",finalAnswer);busy=false;send.setEnabled(true);send.setText("Ask PageForge AI");});});
    }
    private void testConnection(){
        String base=endpointInput.getText().toString().trim().replaceAll("/+$","");
        if(!base.startsWith("https://")){endpointInput.setError("Enter an HTTPS Worker URL");return;}
        getSharedPreferences("pageforge",MODE_PRIVATE).edit().putString("ai_endpoint",base).apply();
        testConnection.setEnabled(false);testConnection.setText("Checking…");
        worker.execute(()->{
            String message;HttpURLConnection c=null;
            try{
                c=(HttpURLConnection)new URL(base+"/health").openConnection();
                c.setRequestMethod("GET");c.setConnectTimeout(10000);c.setReadTimeout(15000);
                int code=c.getResponseCode();
                if(code>=200&&code<300){
                    try(BufferedReader reader=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.UTF_8))){
                        StringBuilder response=new StringBuilder();String line;while((line=reader.readLine())!=null)response.append(line);
                        JSONObject data=new JSONObject(response.toString());
                        message=!data.optBoolean("ok",false)?"Health check failed.":!data.optBoolean("aiConfigured",false)?"Worker is online, but GROQ_API_KEY or GROQ_MODEL is missing.": "Connection successful. PageForge AI is configured.";
                        if(data.optBoolean("aiConfigured",false)&&!data.optBoolean("visionConfigured",false))message+=" Enhanced handwriting OCR is not configured.";
                    }
                }else message="Worker returned HTTP "+code+". Check deployment and Worker configuration.";
            }catch(Exception error){message="Could not reach the Worker. Check the URL, deployment and internet connection.";}
            finally{if(c!=null)c.disconnect();}
            final String result=message;
            main.post(()->{testConnection.setEnabled(true);testConnection.setText("Test connection");addMessage("Connection test",result);if(result.startsWith("Connection successful")&&!documentText.isEmpty())send.setEnabled(true);});
        });
    }

    private String request(String url,String q,String context)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
        try{c.setRequestMethod("POST");c.setConnectTimeout(15000);c.setReadTimeout(45000);c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=utf-8");
            JSONObject body=new JSONObject();body.put("question",q);body.put("documentText",context);
            try(OutputStream out=c.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            int code=c.getResponseCode();InputStream stream=code>=200&&code<300?c.getInputStream():c.getErrorStream();StringBuilder raw=new StringBuilder();
            try(BufferedReader r=new BufferedReader(new InputStreamReader(stream,StandardCharsets.UTF_8))){String line;while((line=r.readLine())!=null)raw.append(line);}
            JSONObject data=new JSONObject(raw.toString());if(code<200||code>=300)throw new Exception(data.optString("error","AI service error ("+code+")"));return data.optString("answer","No answer returned.");
        }finally{c.disconnect();}
    }
    private String selectRelevantPages(String text,String question,int max){
        String[] pages=text.split("(?=\\[Page \\d+\\])");String[] words=question.toLowerCase(java.util.Locale.ROOT).split("[^\\p{L}\\p{N}]+");
        java.util.ArrayList<String> ranked=new java.util.ArrayList<>();java.util.ArrayList<Integer> scores=new java.util.ArrayList<>();
        for(String page:pages){String lower=page.toLowerCase(java.util.Locale.ROOT);int score=0;for(String word:words)if(word.length()>2&&lower.contains(word))score++;ranked.add(page);scores.add(score);}
        java.util.ArrayList<Integer> order=new java.util.ArrayList<>();for(int i=0;i<ranked.size();i++)order.add(i);java.util.Collections.sort(order,(a,b)->Integer.compare(scores.get(b),scores.get(a)));
        StringBuilder out=new StringBuilder();for(int index:order){String page=ranked.get(index);if(out.length()+page.length()>max)continue;if(out.length()>0)out.append("\n");out.append(page);}return out.length()==0?text.substring(0,Math.min(max,text.length())):out.toString();
    }
    private void addMessage(String who,String value){LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(13),dp(11),dp(13),dp(11));card.setBackground(round(PageForgeStyle.surface(this),dp(15)));
        card.addView(text(who,11,0xffe66725,true),wrap());TextView body=text(value,14,0xff30251d,false);LinearLayout.LayoutParams p=wrap();p.topMargin=dp(5);card.addView(body,p);LinearLayout.LayoutParams cp=wrap();cp.bottomMargin=dp(9);messages.addView(card,cp);}
    private Button button(String s,boolean primary){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setTextSize(PageForgeStyle.font(this,14));b.setTextColor(primary?Color.WHITE:(PageForgeStyle.dark(this)?0xffffc49d:0xffb14d1d));b.setTypeface(PageForgeStyle.typeface(this,1));b.setBackground(round(primary?0xffe65b1f:(PageForgeStyle.dark(this)?0xff493326:0xffffead9),dp(14)));return b;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(PageForgeStyle.font(this,size));t.setTextColor(color==0xff30251d?PageForgeStyle.primaryText(this):color==0xff7e6c5e?PageForgeStyle.mutedText(this):color);t.setTypeface(PageForgeStyle.typeface(this,bold?1:0));t.setLineSpacing(dp(3),1f);return t;}
    private GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);d.setStroke(dp(1),PageForgeStyle.stroke(this));return d;}
    private LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(-1,-2);}
    private LinearLayout.LayoutParams withBottom(int margin){LinearLayout.LayoutParams p=wrap();p.bottomMargin=dp(margin);return p;}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override protected void onDestroy(){super.onDestroy();worker.shutdownNow();}
}