package com.hb.voice;

import android.content.Context;
import java.util.*;
import java.io.IOException;
import com.k2fsa.sherpa.onnx.*;

final class SpeechCheck {
    static final class Unclear extends IOException {
        Unclear(String reason){super(reason);}
        Unclear(){super("Could not verify the words after synthesis. Try a clear, dry recording of one speaker and a short English sentence.");}
    }
    static void level(float[] x)throws Unclear{
        double dc=0;
        for(float v:x)dc+=v;
        dc/=x.length;
        float peak=0;
        for(int i=0;i<x.length;i++){
            x[i]-=(float)dc;
            peak=Math.max(peak,Math.abs(x[i]));
        }
        if(!Float.isFinite(peak)||peak<.004f)throw new Unclear();
        float gain=Math.min(8f,.87f/peak);
        for(int i=0;i<x.length;i++)x[i]*=gain;
    }
    static void checkSignal(float[] x,int rate)throws Unclear{
        int width=rate/40,active=0;
        double power=0,diff=0,min=Double.MAX_VALUE,max=0;
        for(int i=0;i+width<=x.length;i+=width){
            double p=0;
            for(int j=i;j<i+width;j++){
                p+=x[j]*x[j];
                if(j>0){double delta=x[j]-x[j-1];diff+=delta*delta;}
            }
            power+=p;min=Math.min(min,p);max=Math.max(max,p);
            if(p/width>1e-5)active++;
        }
        if(active<5||power<x.length*4e-6||diff>1.2*power||min>.55*max)throw new Unclear();
    }
    static String[] words(String s){
        String w=s.toLowerCase(Locale.US).replace("'","").replaceAll("[^a-z0-9]+"," ").trim();
        return w.isEmpty()?new String[0]:w.split(" +");
    }
    static boolean matches(String script,String heard){
        String[] a=words(script),b=words(heard);
        int[] dp=new int[b.length+1];
        for(String w:a){
            int prev=0;
            for(int j=1;j<=b.length;j++){
                int old=dp[j];
                dp[j]=w.equals(b[j-1])?prev+1:Math.max(dp[j-1],old);
                prev=old;
            }
        }
        return a.length>0&&dp[b.length]*2>=Math.max(a.length,b.length);
    }
    static void verify(Context c,short[] pcm,int rate,String text)throws IOException{
        float[] x=new float[pcm.length];
        for(int i=0;i<x.length;i++)x[i]=pcm[i]/32768f;
        checkSignal(x,rate);
        if(!matches(text,transcribe(c,x,rate)))throw new Unclear();
    }
    static String transcribe(Context c,float[] x,int rate)throws IOException{
        String d=Engine.unpack(c,"check")+"tiny.en-";
        OfflineRecognizerConfig cfg=new OfflineRecognizerConfig();
        OfflineWhisperModelConfig w=new OfflineWhisperModelConfig();
        w.setEncoder(d+"encoder.int8.onnx");
        w.setDecoder(d+"decoder.int8.onnx");
        w.setLanguage("en");w.setTask("transcribe");
        cfg.getModelConfig().setWhisper(w);
        cfg.getModelConfig().setTokens(d+"tokens.txt");
        cfg.getModelConfig().setNumThreads(2);
        OfflineRecognizer asr=new OfflineRecognizer(null,cfg);
        StringBuilder heard=new StringBuilder();
        try{
            for(int pos=0;pos<x.length;pos+=rate*24){
                OfflineStream stream=asr.createStream();
                try{
                    stream.acceptWaveform(Arrays.copyOfRange(x,pos,Math.min(x.length,pos+rate*24)),rate);
                    asr.decode(stream);
                    heard.append(asr.getResult(stream).getText()).append(' ');
                }finally{stream.release();}
            }
        }finally{asr.release();}
        String result=heard.toString().trim();
        if(result.isEmpty())throw new Unclear("Could not hear speech in the recording.");
        return result;
    }
}