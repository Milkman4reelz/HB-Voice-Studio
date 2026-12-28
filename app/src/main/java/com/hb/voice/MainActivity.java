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
    final float[] tempo={1,1.04f,.93f,1.10f,.90f,.96f}, tone={0,0.6f,-.3f,.9f,-.6f,-.4f};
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
    volatile boolean cancelClone;
    boolean busy,resumed;
    Button cancel,again;
    File lastClone;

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
        label(panel,"VOICE    /    KOKORO + ZIPVOICE",12,MINT);
        voices=spinner(panel,names);
        voices.setSelection(getPreferences(0).getInt("voiceIndex",names.length-1));
        cloning=new LinearLayout(this);cloning.setOrientation(1);add(panel,cloning,0);
        label(cloning,"Use one clear voice without music. We compare speaker identity, pitch and words offline. Test my clone uses natural speed and pitch. We trim silence from the first 15 seconds and keep up to 10 seconds.",14,MUTED);
        consent=new CheckBox(this);consent.setText("I own this voice or have permission to clone it.");add(cloning,consent,4);
        consent.setOnCheckedChangeListener((v,on)->{if(!on){stop();clearRef();}else consent.setError(null);});
        pick=button(cloning,"Choose recording",false,()->{
            if (!consent.isChecked()){consent.setError("Confirm permission first");return;}
            consent.setError(null);
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"),3);
        });
        note=label(cloning,"No sample selected",15,MINT);
        button(cloning,"Record 10 seconds",false,this::record);
        label(cloning,"Talk like you’re telling a friend a story. Let your voice rise and fall naturally. Try “You should’ve seen that last pitch! I thought we were done, and then he hit it over the fence.”",14,MUTED);
        button(cloning,"Preview sample",false,this::preview);
        button(cloning,"Test my clone",true,()->{if(!busy){voices.setSelection(names.length-1);renderLine("The game starts at seven tonight. I will meet you at the ballpark.",true);}});
        cancel=button(cloning,"Cancel generation",false,()->{cancelClone=true;cancel.setEnabled(false);});
        cancel.setVisibility(View.GONE);
        again=button(cloning,"Replay clone",false,()->{if(!busy&&lastClone!=null)listenFile(lastClone);});
        again.setVisibility(View.GONE);
        button(cloning,"Save voice",false,this::saveSpeaker);
        button(cloning,"My voices",false,this::library);
        cloning.setVisibility(View.GONE);
        button(panel,"Clone my voice",false,()->{if(!busy)voices.setSelection(names.length-1);});
        button(panel,"Quick voice test",false,()->{if(!busy)renderLine("Welcome to Hometown Has-Been Cards! Who is ready for dollar starts?");});
        voices.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> a){}
            public void onItemSelected(AdapterView<?> a,View v,int pos,long id){
                boolean clone=pos==names.length-1;
                cloning.setVisibility(clone?View.VISIBLE:View.GONE);
                stop();
                generate.setText(clone?"Generate with my recording":"Generate preset · "+names[pos]);
                getPreferences(0).edit().putInt("voiceIndex",pos).apply();
                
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
        label(root,"HB Voice Studio  1.6   •   Drafts stay on this device",12,MUTED);
        lock(false);
    }

    TextView note;
    File demo;
    volatile boolean recording;
    void say(String s){note.setText(s);status.setText(s);}
    void accept(Reference r,String title){
        stop();
        voices.setSelection(names.length-1);
        resetReplay();
        ref=r;
        pick.setText("Replace recording");
        say(String.format(Locale.US,"%s · %.1f s · Preview, then tap Generate speech",title,r.samples.length/(double)r.rate));
    }
    boolean allowed(){
        if(consent.isChecked())return true;
        consent.setError("Confirm permission first");say("Check the permission box first.");return false;
    }
    void record(){
        if(busy||!allowed())return;
        if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0){
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},21);return;
        }
        recording=true;
        say("Starting microphone…");
        work("Starting microphone…",()->{
            try{
                Reference r=Booth.record(n->{
                    if(!recording)throw new IllegalStateException("Recording canceled");
                    runOnUiThread(()->say("Speak now · "+n+" seconds left"));
                });
                return ()->accept(r,"Microphone");
            }finally{recording=false;}
        });
    }
    public void onRequestPermissionsResult(int code,String[] p,int[] results){
        super.onRequestPermissionsResult(code,p,results);
        if(code==21){
            if(results.length>0&&results[0]==0&&consent.isChecked())record();
            else say("Mic permission denied. Import a recording or allow Microphone in Settings.");
        }
    }
    File bank(){File dir=new File(getNoBackupFilesDir(),"speakers");dir.mkdirs();return dir;}
    void saveSpeaker(){
        if(busy||!allowed())return;
        if(ref==null){say("Record or import a sample first.");return;}
        EditText name=new EditText(this);name.setHint("Voice name");name.setSingleLine();
        new AlertDialog.Builder(this).setTitle("Save sample on this phone").setView(name)
          .setPositiveButton("Save",(d,i)->{
            String s=name.getText().toString().trim();
            if(!s.matches("[a-zA-Z0-9 _-]{1,32}")){say("Use 1–32 letters, numbers, spaces, _ or -");return;}
            File f=new File(bank(),s+".wav");
            if(f.exists()){say("Name already used. Pick another.");return;}
            Reference r=ref;
            work("Saving sample…",()->{
                try{Booth.write(f,r);}catch(IOException e){f.delete();throw e;}
                return ()->say("Saved "+s+" on this phone");
            });
          }).setNegativeButton("Cancel",null).show();
    }
    void library(){
        if(busy)return;
        String[] files=bank().list((dir,n)->n.endsWith(".wav"));
        if(files==null||files.length==0){say("No saved samples yet. Record or import one and tap Save voice.");return;}
        Arrays.sort(files);
        new AlertDialog.Builder(this).setTitle("My voices").setItems(files,(d,i)->{
            File f=new File(bank(),files[i]);
            new AlertDialog.Builder(this).setTitle(files[i]).setPositiveButton("Use voice",(a,b)->{
                if(allowed())importVoice(Uri.fromFile(f),files[i]);
            }).setNegativeButton("Cancel",null).setNeutralButton("Delete",(a,b)->{
                new AlertDialog.Builder(this).setMessage("Delete "+files[i]+" from this phone?")
                .setPositiveButton("Delete",(x,y)->{stop();clearRef();say(f.delete()?"Deleted":"Delete failed");})
                .setNegativeButton("Cancel",null).show();
            }).show();
        }).show();
    }
    void importVoice(Uri uri,String title){
        say("Reading sample…");
        work("Reading sample…",()->{
            Reference sample=Reference.read(this,uri);
            return ()->accept(sample,title);
        });
    }
    void preview(){
        if(busy||!allowed())return;
        if(ref==null){say("Record or import a sample first.");return;}
        stop();
        try{
            demo=File.createTempFile("preview",".wav",getCacheDir());
            Booth.write(demo,ref);listenFile(demo);
        }catch(IOException e){stop();say("Preview failed · "+e.getMessage());}
    }

    void resetReplay(){
        lastClone=null;
        again.setVisibility(View.GONE);
        if(take!=null&&!caption.getText().toString().startsWith("PREVIOUS"))caption.setText("PREVIOUS TAKE · "+caption.getText());
    }
    void clearRef(){resetReplay();note.setText("No sample selected");ref=null;pick.setText("Choose recording");}
    void lock(boolean on){
        busy=on;
        if(!on)cancel.setVisibility(View.GONE);
        progress.setVisibility(on?View.VISIBLE:View.GONE);
        for(View v:new View[]{generate,voices,mood,input,speed,pitch,pick,consent}) v.setEnabled(!on);
        for(Button b:new Button[]{play,saveWav,saveMp3}){
            b.setEnabled(!on&&take!=null);b.setAlpha(b.isEnabled()?1f:.45f);
        }
    }
    interface Job { Runnable run() throws Exception; }
    void work(String message,Job job){
        if (busy) return;
        stop();lock(true);status.setText(message);if(cloning.getVisibility()==View.VISIBLE)note.setText(message);
        worker.execute(()->{
            try{
                Runnable success=job.run();
                runOnUiThread(()->{if(!isDestroyed()){success.run();lock(false);if(cloning.getVisibility()==View.VISIBLE)note.setText(status.getText());}});
            }catch(Exception | LinkageError | OutOfMemoryError e){
                runOnUiThread(()->{if(!isDestroyed()){lock(false);say("Could not finish · "+e.getClass().getSimpleName()+" · "+e.getMessage());}});
            }
        });
    }
    void render(){
        renderLine(input.getText().toString().trim());
    }
    void renderLine(String line){renderLine(line,false);}
    void renderLine(String line,boolean test){
        if (line.isEmpty()||line.length()>600){input.setError("Enter 1–600 characters");input.requestFocus();return;}
        int sid=test?names.length-1:voices.getSelectedItemPosition(),m=test?0:mood.getSelectedItemPosition();
        boolean clone=sid==names.length-1;
        if(clone&&(!consent.isChecked()||ref==null)){say("Confirm permission and choose a recording");return;}
        float rate=test?1f:(.5f+speed.getProgress()/100f)*tempo[m],st=test?0f:(pitch.getProgress()-10)*.5f+tone[m];
        Reference sample=clone?ref:null;
        if(clone){resetReplay();if(take!=null){stop();take.delete();take=null;caption.setText("New clone pending");}cancelClone=false;cancel.setEnabled(true);cancel.setVisibility(View.VISIBLE);}
        work("Rendering on this device… First use takes longer.",()->{
            File next=File.createTempFile("hb-take-",".wav",getCacheDir());
            try {
                if(sample!=null){
                    engine.close();
                    CloneService.runClone(this,sample,line,rate,st,next,
                       msg->runOnUiThread(()->{if(!isDestroyed()&&busy)say(msg);}),()->cancelClone);
                }else engine.render(this,line,sid,null,rate,st,next);
            }
            catch(Exception | Error e){next.delete();throw e;}
            return ()->{
                if(take!=null)take.delete();
                lastClone=clone?next:null;
                again.setVisibility(clone?View.VISIBLE:View.GONE);
                take=next;caption.setText(names[sid]+"  /  "+moods[m]+"\n"+line.substring(0,Math.min(line.length(),48)));
                status.setText("Take ready · Save a copy to keep it");
                if(resumed)listen();else say("Ready · Tap Play take to listen");
            };
        });
    }
    void listen(){listenFile(take);}
    void listenFile(File source){
        if(player!=null){stop();return;}
        try{
            android.media.AudioManager am=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);
            if(am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)==0){
                say("Media volume is muted. Turn it up and tap Play again.");stop();return;
            }
            player=new MediaPlayer();
            player.setAudioAttributes(new android.media.AudioAttributes.Builder()
                 .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                 .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SPEECH).build());
            player.setDataSource(source.getPath());
            player.setOnCompletionListener(p->{if(p==player){stop();say(source==take?"Playback complete · Save WAV or MP3":"Sample preview complete · Tap Test my clone");}});
            player.setOnErrorListener((p,a,b)->{if(p==player){stop();say("Playback failed · "+a+" / "+b);}return true;});
            player.setOnPreparedListener(p->{
                if(player!=p)return;
                if(!resumed){stop();return;}
                p.start();play.setText("Stop playback");
                say((source==take?(source==lastClone?"Playing clone":"Playing last take"):"Playing sample")+" · "+String.format(Locale.US,"%.1f s",p.getDuration()/1000f)+" · Check media volume or Bluetooth if silent");
            });
            player.prepareAsync();
        }catch(Exception e){stop();say("Could not play audio · "+e.getMessage());}
    }
    void stop(){
        if(demo!=null){demo.delete();demo=null;}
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
            importVoice(uri,"Imported sample");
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
    protected void onResume(){super.onResume();resumed=true;}
    protected void onPause(){
        resumed=false;
        recording=false;stop();getPreferences(0).edit().putString("draft",input.getText().toString()).apply();super.onPause();
    }
    protected void onDestroy(){
        cancelClone=true;stop();ref=null;File last=take;
        worker.execute(()->{engine.close();if(last!=null)last.delete();});
        worker.shutdown();super.onDestroy();
    }
}

