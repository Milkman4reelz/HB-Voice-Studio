package com.hb.voice;

import android.app.*;
import android.content.Context;
import android.os.Bundle;
import android.net.Uri;
import android.util.Log;
import java.io.*;

public class RenderTest extends Instrumentation {
    public void onCreate(Bundle args) { super.onCreate(args); start(); }
    public void onStart() {
        Context c=getTargetContext();
        Bundle b=new Bundle();
        Engine engine=new Engine();
        try {
            float[] noise=new float[48000];
            java.util.Random rng=new java.util.Random(28);
            for(int k=0;k<2;k++){
                for(int i=0;i<noise.length;i++)noise[i]=k==0?rng.nextFloat()-.5f:(float)Math.sin(i*2*Math.PI*120/24000);
                try{SpeechCheck.checkSignal(noise,24000);throw new IOException("Noise passed");}
                catch(SpeechCheck.Unclear expected){}
            }
            Log.i("HBTest","Rejected white noise and 120 Hz buzz");
            double[] hz=new double[2];
            for(int k=0;k<2;k++){
                float[] tone=new float[48000];
                for(int i=0;i<tone.length;i++)tone[i]=.3f*(float)Math.sin(i*2*Math.PI*(120+120*k)/24000);
                hz[k]=VoicePitch.median(tone,24000);
            }
            if(!VoicePitch.compatible(hz[0],hz[0])||VoicePitch.compatible(hz[0],hz[1])||
                Math.abs(hz[0]-120)>5||Math.abs(hz[1]-240)>5)throw new IOException("Octave rejection failed");
            Log.i("HBTest","Rejected octave mismatch "+hz[0]+" -> "+hz[1]);
            File wave=new File(c.getCacheDir(),"test.wav");
            File mp3=new File(c.getCacheDir(),"test.mp3");
            File clone=new File(c.getCacheDir(),"clone.wav");
            engine.render(c,"Welcome to our hometown voice studio. This is a short recording to check the sound of the new microphone.",0,null,0.92f,1f,wave);
            Log.i("HBTest","Kokoro PCM bytes "+wave.length());
            Reference ref=Reference.read(c,Uri.fromFile(wave));
            try(OutputStream out=new FileOutputStream(mp3)){Audio.mp3(wave,out);}
            Reference decoded=Reference.read(c,Uri.fromFile(mp3));
            Log.i("HBTest","MP3 decoded samples "+decoded.samples.length);
            if(Math.abs(ref.samples.length-decoded.samples.length)>ref.rate/2) throw new IOException("MP3 duration mismatch");
            engine.close();
            compareVoices(c,engine);
            clone=new File(c.getCacheDir(),"result0.wav");
            int count=0;double power=0;
            try(DataInputStream file=new DataInputStream(new BufferedInputStream(new FileInputStream(clone)))){
                file.skipBytes(44);
                while(file.available()>1){double v=Short.reverseBytes(file.readShort())/32768.0;power+=v*v;count++;}
            }
            double rms=Math.sqrt(power/Math.max(1,count));
            Log.i("HBTest","Clone RMS "+rms);
            if(rms<0.003)throw new IOException("Clone inaudible");
            android.media.MediaPlayer player=new android.media.MediaPlayer();
            try{
                java.util.concurrent.CountDownLatch done=new java.util.concurrent.CountDownLatch(1);
                player.setDataSource(clone.getPath());
                player.setOnCompletionListener(p->done.countDown());
                player.setOnErrorListener((p,a,x)->true);
                player.prepare();
                player.start();
                if(!done.await(20,java.util.concurrent.TimeUnit.SECONDS))throw new IOException("Playback timeout");
                Log.i("HBTest","Playback completed");
            }finally{player.release();}
            Log.i("HBTest","ZipVoice PCM bytes "+clone.length());
            if(clone.length()<12000) throw new IOException("Short clone");
            b.putString("stream","HB_AUDIO_OK");
            finish(Activity.RESULT_OK,b);
        } catch(Throwable t) {
            Log.e("HBTest","Failure",t);
            b.putString("stream",t.toString());
            finish(Activity.RESULT_CANCELED,b);
        } finally {engine.close();}
    }

    void compareVoices(Context c,Engine engine)throws Exception {
        String[] names={"Selfie","casual"};
        float[][] ref=new float[2][], generated=new float[2][];
        for(int i=0;i<2;i++){
            File file=new File(c.getCacheDir(),names[i]+".wav");
            try(InputStream in=getContext().getAssets().open(file.getName());
                OutputStream out=new FileOutputStream(file)){
                byte[] block=new byte[16384];
                int n;
                while((n=in.read(block))!=-1)out.write(block,0,n);
            }
            Reference voice=Reference.read(c,Uri.fromFile(file));
            File result=new File(c.getCacheDir(),"result"+i+".wav");
            Log.i("HBTest","Checking "+names[i]+" at "+voice.rate);
            CloneService.runClone(c,voice,"The game starts at seven tonight. I will meet you at the ballpark.",1f,0,result,s->{},()->false);
            Reference output=Reference.read(c,Uri.fromFile(result));
            double refPitch=VoicePitch.median(voice.samples,voice.rate),outputPitch=VoicePitch.median(output.samples,output.rate);
            Log.i("HBTest",names[i]+" pitch reference="+refPitch+" output="+outputPitch);
            if(!Double.isFinite(refPitch)||!Double.isFinite(outputPitch)||!VoicePitch.compatible(refPitch,outputPitch))
                throw new IOException("Pitch regression");
            int quiet=0,longest=0;
            for(int k=output.rate/5;k<output.samples.length-output.rate/5;k++){
                quiet=Math.abs(output.samples[k])<0.015f?quiet+1:0;
                longest=Math.max(longest,quiet);
            }
            Log.i("HBTest",names[i]+" internal quiet ms="+(longest*1000L/output.rate)+" duration ms="+(output.samples.length*1000L/output.rate));
            try(VoiceMatch match=new VoiceMatch(c)){
                ref[i]=match.encode(voice.samples,voice.rate);
                generated[i]=match.encode(output.samples,output.rate);
            }
        }
        for(int i=0;i<2;i++){
            double own=VoiceMatch.cosine(generated[i],ref[i]);
            double other=VoiceMatch.cosine(generated[i],ref[1-i]);
            Log.i("HBTest",names[i]+" own="+own+" other="+other);
            if(own<VoiceMatch.MIN_SIMILARITY||own-other<0.10)throw new IOException("Speaker separation failed");
        }
    }
}
