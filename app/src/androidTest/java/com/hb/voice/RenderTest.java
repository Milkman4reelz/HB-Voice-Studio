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
            engine.render(c,"Testing a new sentence.",0,ref,1f,0,clone);
            Log.i("HBTest","Pocket PCM bytes "+clone.length());
            if(clone.length()<12000) throw new IOException("Short clone");
            b.putString("stream","HB_AUDIO_OK");
            finish(Activity.RESULT_OK,b);
        } catch(Throwable t) {
            Log.e("HBTest","Failure",t);
            b.putString("stream",t.toString());
            finish(Activity.RESULT_CANCELED,b);
        } finally {engine.close();}
    }
}
