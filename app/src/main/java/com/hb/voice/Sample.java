package com.hb.voice;

import java.io.*;
import java.util.Arrays;

final class Sample {
    static float[] clean(float[] buf,int n,int hz)throws IOException {
        if(n<3*hz) throw new IOException("Record at least 3 seconds of speech");
        double sum=0;
        for(int i=0;i<n;i++) sum+=buf[i];
        float dc=(float)(sum/n),peak=0;
        for(int i=0;i<n;i++) {
            buf[i]-=dc;
            peak=Math.max(peak,Math.abs(buf[i]));
        }
        if(!Float.isFinite(peak)||peak<.005f) throw new IOException("Too quiet. Move closer to the mic.");
        int first=-1,last=0,active=0,step=hz/50;
        double gate=Math.max(.002,peak*.025);
        for(int i=0;i+step<=n;i+=step){
            double energy=0;
            for(int j=i;j<i+step;j++) energy+=buf[j]*buf[j];
            if(energy>step*gate*gate){
                if(first<0) first=i;
                last=i+step; active+=step;
            }
        }
        if(active<hz)throw new IOException("Too little speech. Try a quiet room and speak continuously.");
        int start=Math.max(0,first-hz/6);
        int end=Math.min(n,last+hz/5);
        if(end-start<3*hz){start=Math.max(0,end-3*hz);end=start+3*hz;}
        end=Math.min(end,start+10*hz);
        float gain=Math.min(12f,.88f/peak);
        float[] out=Arrays.copyOfRange(buf,start,end);
        for(int i=0;i<out.length;i++)out[i]*=gain;
        return out;
    }
}
