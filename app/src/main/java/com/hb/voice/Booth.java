package com.hb.voice;

import android.media.*;
import java.io.*;
import java.util.function.IntConsumer;

final class Booth {
    static Reference record(IntConsumer tick) throws IOException {
        int hz=48000,ch=AudioFormat.CHANNEL_IN_MONO,fmt=AudioFormat.ENCODING_PCM_16BIT;
        int min=AudioRecord.getMinBufferSize(hz,ch,fmt);
        if(min<=0)throw new IOException("Mic format unavailable. Import a recording instead.");
        AudioRecord mic=new AudioRecord(MediaRecorder.AudioSource.MIC,hz,ch,fmt,Math.max(min*2,hz));
        try{
            if(mic.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException("Mic unavailable. Close other recording apps.");
            short[] chunk=new short[4800];
            float[] pcm=new float[10*hz];
            mic.startRecording();
            long deadline=android.os.SystemClock.elapsedRealtime()+16000;
            int sec=-1;
            for(int i=0;i<pcm.length;){
                if(Thread.currentThread().isInterrupted())throw new IOException("Recording stopped");
                if(i/hz!=sec){sec=i/hz;tick.accept(10-sec);}
                if(android.os.SystemClock.elapsedRealtime()>deadline)throw new IOException("Mic timed out. Close other recording apps or import a WAV.");
                int n=mic.read(chunk,0,Math.min(chunk.length,pcm.length-i),AudioRecord.READ_NON_BLOCKING);
                if(n==0){android.os.SystemClock.sleep(15);continue;}
                if(n<=0)throw new IOException("Microphone stopped. Try again.");
                for(int j=0;j<n;j++) pcm[i++]=chunk[j]/32768f;
            }
            return new Reference(Sample.clean(pcm,pcm.length,hz),hz);
        }finally{mic.release();}
    }
    static void write(File f,Reference r)throws IOException{
        short[] pcm=new short[r.samples.length];
        for(int i=0;i<pcm.length;i++)pcm[i]=(short)(32767*r.samples[i]);
        Audio.wave(f,r.rate,pcm);
    }
}
