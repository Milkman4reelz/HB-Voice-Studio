package com.hb.voice;

import android.app.*;
import android.os.*;
import android.widget.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.media.MediaPlayer;
import android.view.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.*;
import android.net.Uri;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static final int BG=0xff0c1019, CARD=0xff171e2d, INK=0xfff3f6ff, MUTED=0xffabb9d1, MINT=0xff62ebce;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Engine engine=new Engine();
    final String[] names={"Blend · US","Bella · US","Nicole · US","Sarah · US","Sky · US","Adam · US","Michael · US","Emma · UK","Isabella · UK","George · UK","Lewis · UK","Clone from recording"};
    final String[] moods={"Natural","Cheerful","Calm","Excited","Somber","Serious"};
    final float[] tempo={1,1.06f,.88f,1.17f,.84f,.95f}, tone={0,1.4f,-.6f,2,-1.5f,-1};
    EditText input;
    Spinner voices,mood;
    SeekBar speed,pitch;
    Button generate,play,saveWav,saveMp3,pick;
    TextView status,caption;
    LinearLayout cloning;
    CheckBox consent;
    ProgressBar progress;
    Reference ref;
    MediaPlayer player;
    File take;
    boolean busy;

    int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    GradientDrawable box(int color,int radius){
        GradientDrawable g=new GradientDrawable();
        g.setColor(color);g.setCornerRadius(dp(radius));return g;
    }
    void add(LinearLayout parent,View v,int margin){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.topMargin=dp(margin); parent.addView(v,p);
    }
    LinearLayout card(LinearLayout parent){
        LinearLayout l=new LinearLayout(this);l.setOrientation(1);
        l.setBackground(box(CARD,20));l.setPadding(dp(16),dp(10),dp(16),dp(16));add(parent,l,14);return l;
    }
    TextView label(LinearLayout l,String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);
        t.setTypeface(Typeface.create("sans-serif-medium",0));add(l,t,7);return t;
    }
    Button button(LinearLayout l,String text,boolean main,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setText(text);b.setTextSize(main?17:15);
        b.setBackground(box(main?MINT:0xff28344b,14));b.setTextColor(main?BG:INK);
        b.setOnClickListener(v->action.run());add(l,b,9);return b;
    }
    Spinner spinner(LinearLayout l,String[] choices){
        Spinner s=new Spinner(this);s.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,choices));
        s.setMinimumHeight(dp(48));add(l,s,0);return s;
    }
    SeekBar slider(LinearLayout l,String title,int mid,boolean rate){
        TextView t=label(l,title,14,INK);
        SeekBar s=new SeekBar(this);s.setMax(mid*2);s.setMinimumHeight(dp(40));
        s.setProgressTintList(ColorStateList.valueOf(MINT));s.setThumbTintList(ColorStateList.valueOf(MINT));
        s.setContentDescription(title);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int n,boolean user){
                t.setText(title+"    "+(rate?String.format(Locale.US,"%.2f×",.5+n*.01):String.format(Locale.US,"%+.1f st",(n-mid)*.5)));
            }
        });
        s.setProgress(mid);add(l,s,0);return s;
    }

    public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(BG);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(18),dp(14),dp(18),dp(32));
        scroll.addView(root);setContentView(scroll);
        label(root,"HB    /    ON-DEVICE AUDIO",12,MINT).setLetterSpacing(.13f);
        label(root,"Voice Studio",32,INK);
        LinearLayout script=card(root);
        TextView count=label(script,"SCRIPT",12,MINT);
        input=new EditText(this);input.setHint("Write or paste a line to hear it aloud…");
        input.setGravity(Gravity.TOP);input.setTextSize(18);input.setMinLines(3);input.setMaxLines(8);
        input.setBackground(null); input.setTextColor(INK);input.setHintTextColor(MUTED);
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int n,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int n){count.setText("SCRIPT     "+s.length()+" / 600");}
            public void afterTextChanged(Editable e){}
        });
        input.setText(getPreferences(0).getString("draft",""));add(script,input,6);
        LinearLayout panel=card(root);
        label(panel,"VOICE    /    KOKORO + POCKET TTS",12,MINT);
        voices=spinner(panel,names);
        cloning=new LinearLayout(this);cloning.setOrientation(1);add(panel,cloning,0);
        label(cloning,"Use 3–10 seconds of clear speech. Only the first 10 seconds are used, on this device.",14,MUTED);
        consent=new CheckBox(this);consent.setText("I own this voice or have permission to clone it.");add(cloning,consent,4);
        consent.setOnCheckedChangeListener((v,on)->{if(!on)clearRef();});
        pick=button(cloning,"Choose recording",false,()->{
            if (!consent.isChecked()){consent.setError("Confirm permission first");return;}
            consent.setError(null);
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"),3);
        });
        cloning.setVisibility(View.GONE);
        voices.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> a){}
            public void onItemSelected(AdapterView<?> a,View v,int pos,long id){
                boolean clone=pos==names.length-1;
                cloning.setVisibility(clone?View.VISIBLE:View.GONE);
                if(!clone){consent.setChecked(false);clearRef();}
            }
        });
        label(panel,"DELIVERY    /    SPEED & PITCH PRESET",12,MINT);
        mood=spinner(panel,moods);
        speed=slider(panel,"Speed",50,true);pitch=slider(panel,"Pitch",10,false);
        generate=button(root,"Generate speech",true,this::render);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        progress.setIndeterminate(true);add(root,progress,4);
        status=label(root,"Ready · English · Offline",14,MINT);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout output=card(root);
        caption=label(output,"LAST TAKE",13,MUTED);
        play=button(output,"Play take",false,this::listen);
        LinearLayout row=new LinearLayout(this);add(output,row,0);
        saveWav=button(row,"Save WAV",false,()->save(7));
        saveMp3=button(row,"Save MP3",false,()->save(8));
        for(Button b:new Button[]{saveWav,saveMp3}){
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),dp(8),dp(3),0);b.setLayoutParams(lp);
        }
        button(root,"Android device voices",false,()->startActivity(new Intent(this,DeviceActivity.class)));
        label(root,"HB Voice Studio  1.0 beta   •   Drafts stay on this device",12,MUTED);
        lock(false);
    }

    void clearRef(){ref=null;pick.setText("Choose recording");}
    void lock(boolean on){
        busy=on;
        progress.setVisibility(on?View.VISIBLE:View.GONE);
        for(View v:new View[]{generate,voices,mood,input,speed,pitch,pick,consent}) v.setEnabled(!on);
        for(Button b:new Button[]{play,saveWav,saveMp3}){
            b.setEnabled(!on&&take!=null);b.setAlpha(b.isEnabled()?1f:.45f);
        }
    }
    interface Job { Runnable run() throws Exception; }
    void work(String message,Job job){
        if (busy) return;
        stop();lock(true);status.setText(message);
        worker.execute(()->{
            try{
                Runnable success=job.run();
                runOnUiThread(()->{if(!isDestroyed()){success.run();lock(false);}});
            }catch(Exception | LinkageError | OutOfMemoryError e){
                runOnUiThread(()->{if(!isDestroyed()){lock(false);status.setText("Could not finish · "+e.getMessage());}});
            }
        });
    }
    void render(){
        String line=input.getText().toString().trim();
        if (line.isEmpty()||line.length()>600){input.setError("Enter 1–600 characters");input.requestFocus();return;}
        int sid=voices.getSelectedItemPosition(),m=mood.getSelectedItemPosition();
        boolean clone=sid==names.length-1;
        if(clone&&(!consent.isChecked()||ref==null)){status.setText("Confirm permission and choose a recording");return;}
        float rate=(.5f+speed.getProgress()/100f)*tempo[m],st=(pitch.getProgress()-10)*.5f+tone[m];
        Reference sample=clone?ref:null;
        work("Rendering on this device… First use takes longer.",()->{
            File next=File.createTempFile("hb-take-",".wav",getCacheDir());
            try {engine.render(this,line,sid,sample,rate,st,next);}
            catch(Exception | Error e){next.delete();throw e;}
            return ()->{
                if(take!=null)take.delete();
                take=next;caption.setText(names[sid]+"  /  "+moods[m]+"\n"+line.substring(0,Math.min(line.length(),48)));
                status.setText("Take ready · Save a copy to keep it");
                if(hasWindowFocus())listen();
            };
        });
    }
    void listen(){
        if(player!=null){stop();return;}
        try{
            player=new MediaPlayer();player.setDataSource(take.getPath());
            player.setOnCompletionListener(p->stop());
            player.setOnErrorListener((p,a,b)->{stop();status.setText("Playback failed");return true;});
            player.prepare();player.start();play.setText("Stop playback");
        }catch(Exception e){stop();status.setText("Could not play this take");}
    }
    void stop(){
        if(player!=null){player.release();player=null;play.setText("Play take");}
    }
    void save(int request){
        stop();
        Intent intent=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(request==7?"audio/wav":"audio/mpeg");
        intent.putExtra(Intent.EXTRA_TITLE,"HB-voice"+(request==7?".wav":".mp3"));
        startActivityForResult(intent,request);
    }
    protected void onActivityResult(int r,int c,Intent d){
        super.onActivityResult(r,c,d);
        if(c!=RESULT_OK||d==null||d.getData()==null)return;
        Uri uri=d.getData();
        if(r==3 && consent.isChecked()){
            clearRef();
            work("Reading recording…",()->{
                Reference sample=Reference.read(this,uri);
                return ()->{ref=sample;pick.setText("Replace recording · "+sample.samples.length/sample.rate+" s");status.setText("Reference ready");};
            });
        }else if(r==7||r==8){
            File current=take;
            if(current==null){status.setText("Generate your take again");return;}
            work("Saving…",()->{
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null)throw new IOException("Choose a writable folder");
                    if(r==8)Audio.mp3(current,out);
                    else try(InputStream in=new FileInputStream(current)){
                        byte[] buf=new byte[65536];int n;
                        while((n=in.read(buf))!=-1)out.write(buf,0,n);
                    }
                }
                return ()->status.setText(r==7?"Saved WAV":"Saved MP3");
            });
        }
    }
    protected void onPause(){
        stop();getPreferences(0).edit().putString("draft",input.getText().toString()).apply();super.onPause();
    }
    protected void onDestroy(){
        stop();ref=null;File last=take;
        worker.execute(()->{engine.close();if(last!=null)last.delete();});
        worker.shutdown();super.onDestroy();
    }
}
