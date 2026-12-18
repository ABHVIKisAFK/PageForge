package com.pageforge.capture;

import android.app.Activity;
import android.graphics.Color;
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

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AiReaderActivity extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private LinearLayout messages;
    private EditText question;
    private Button send;
    private String documentText="";
    private boolean busy=false;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        PageForgeStyle.applyBars(this);
        documentText=getSharedPreferences("pageforge",MODE_PRIVATE).getString("last_ocr_text","");
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(1);
        root.setPadding(dp(16),dp(18),dp(16),dp(14));
        root.setBackgroundColor(PageForgeStyle.background(this));

        TextView eyebrow=text("PAGEFORGE  /  LOCAL READER",11,0xffe66725,true);
        root.addView(eyebrow);
        TextView title=text("Find answers in your document.",26,0xff30251d,true);
        LinearLayout.LayoutParams tp=wrap();tp.topMargin=dp(7);root.addView(title,tp);
        TextView doc=text(documentText.isEmpty()
                ?"No OCR text found. Import a PDF or image in the OCR tab first."
                :"Document ready · "+documentText.length()+" characters · processed on this device",
                12,0xff7e6c5e,false);
        LinearLayout.LayoutParams dp=wrap();dp.topMargin=dp(5);dp.bottomMargin=dp(8);root.addView(doc,dp);

        TextView privacy=text("OFFLINE AND PRIVATE  ·  Your question and extracted text stay on this device. No API key, account, server or internet connection is needed.",
                12,0xff7e6c5e,false);
        LinearLayout.LayoutParams pp=wrap();pp.bottomMargin=dp(12);root.addView(privacy,pp);

        ScrollView scroll=new ScrollView(this);
        messages=new LinearLayout(this);messages.setOrientation(1);
        scroll.addView(messages);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1f));

        question=new EditText(this);
        question.setHint("Ask a question about the document…");
        question.setTextSize(14);question.setMinLines(2);question.setMaxLines(4);
        question.setGravity(Gravity.TOP);
        question.setBackground(round(PageForgeStyle.surface(this),dp(14)));
        question.setPadding(dp(13),dp(10),dp(13),dp(10));
        LinearLayout.LayoutParams qp=wrap();qp.topMargin=dp(10);root.addView(question,qp);

        send=button("Find in document",true);
        LinearLayout.LayoutParams bp=wrap();bp.topMargin=dp(8);root.addView(send,bp);
        send.setOnClickListener(v->submit());

        addMessage("PageForge","This is a local text finder, not a generative chatbot. It ranks matching passages from your OCR text and shows their original page labels. It will say when it cannot find a useful match.");
        if(documentText.isEmpty())send.setEnabled(false);
        setContentView(root);
    }

    private void submit(){
        if(busy)return;
        String q=question.getText().toString().trim();
        if(documentText.isEmpty()){question.setError("Import a document in OCR first");return;}
        if(q.isEmpty()){question.setError("Enter a question");return;}
        addMessage("You",q);question.setText("");
        addMessage("Local search","Searching the extracted pages…");
        busy=true;send.setEnabled(false);send.setText("Searching…");
        worker.execute(()->{
            String answer=LocalDocumentAssistant.answer(documentText,q);
            main.post(()->{
                int last=messages.getChildCount()-1;
                if(last>=0)messages.removeViewAt(last);
                addMessage("PageForge · on-device",answer);
                busy=false;send.setEnabled(true);send.setText("Find in document");
            });
        });
    }

    private void addMessage(String who,String value){
        LinearLayout card=new LinearLayout(this);card.setOrientation(1);
        card.setPadding(dp(13),dp(11),dp(13),dp(11));
        card.setBackground(round(PageForgeStyle.surface(this),dp(15)));
        TextView name=text(who,11,0xffe66725,true);card.addView(name,wrap());
        TextView body=text(value,14,0xff30251d,false);
        LinearLayout.LayoutParams p=wrap();p.topMargin=dp(5);card.addView(body,p);
        LinearLayout.LayoutParams cp=wrap();cp.bottomMargin=dp(9);messages.addView(card,cp);
    }
    private Button button(String s,boolean primary){
        Button b=new Button(this);b.setText(s);b.setAllCaps(false);
        b.setTextSize(PageForgeStyle.font(this,14));
        b.setTextColor(primary?Color.WHITE:0xffb14d1d);
        b.setBackground(round(primary?0xffe65b1f:0xffffead9,dp(14)));return b;
    }
    private TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(PageForgeStyle.font(this,size));
        t.setTextColor(color==0xff30251d?PageForgeStyle.primaryText(this):color==0xff7e6c5e?PageForgeStyle.mutedText(this):color);
        t.setTypeface(PageForgeStyle.typeface(this,bold?1:0));t.setLineSpacing(dp(3),1f);return t;
    }
    private GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);
        d.setStroke(dp(1),PageForgeStyle.stroke(this));return d;
    }
    private LinearLayout.LayoutParams wrap(){return new LinearLayout.LayoutParams(-1,-2);}
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    @Override protected void onDestroy(){super.onDestroy();worker.shutdownNow();}
}