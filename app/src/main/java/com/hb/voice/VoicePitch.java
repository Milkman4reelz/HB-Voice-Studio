package com.hb.voice;

import java.util.Arrays;

/** A conservative pitch sanity check, not a speaker classifier.
 * Median of confidently periodic 50 ms frames after resampling to 8 kHz. */
final class VoicePitch {
    static final double MIN_RATIO=.64, MAX_RATIO=1.55;
    static double median(float[] samples,int rate){
        if(rate<8000||samples.length<rate/5)return Double.NaN;
        int n=(int)((long)samples.length*8000/rate);
        float[] z=new float[n];
        float last=0;
        for(int i=0;i<n;i++){
            int a=(int)((long)i*rate/8000),b=Math.min(samples.length,(int)((long)(i+1)*rate/8000));
            float avg=0;
            for(int j=a;j<b;j++)avg+=samples[j];
            avg/=Math.max(1,b-a);
            z[i]=avg-.5f*last;last=avg;
        }
        double[] values=new double[n/80+1],x=new double[400],corr=new double[120];
        int count=0;
        for(int start=0;start+400<=n;start+=80){
            double mean=0,energy=0;
            for(int j=0;j<400;j++)mean+=z[start+j];
            mean/=400;
            for(int j=0;j<400;j++){x[j]=z[start+j]-mean;energy+=x[j]*x[j];}
            if(energy/400<.000012)continue;
            for(int k=19;k<120;k++){
                double a=0,b=0,ab=0;
                for(int j=0;j<400-k;j++){
                    double l=x[j],r=x[j+k];a+=l*l;b+=r*r;ab+=l*r;
                }
                corr[k]=ab/Math.max(1e-10,Math.sqrt(a*b));
            }
            double best=0;
            for(int k=20;k<119;k++)if(corr[k]>=corr[k-1]&&corr[k]>corr[k+1]&&corr[k]>.68)best=Math.max(best,corr[k]);
            if(best<=0)continue;
            for(int k=20;k<119;k++)if(corr[k]>=corr[k-1]&&corr[k]>corr[k+1]&&corr[k]>.68&&corr[k]>=.92*best){
                values[count++]=8000.0/k;break;
            }
        }
        if(count<15)return Double.NaN;
        Arrays.sort(values,0,count);
        return (values[(count-1)/2]+values[count/2])/2;
    }
    static boolean compatible(double reference,double candidate){
        // Very short/unvoiced passages cannot yield a defensible pitch estimate.
        if(!Double.isFinite(reference)||!Double.isFinite(candidate))return true;
        double ratio=candidate/reference;
        return ratio>=MIN_RATIO&&ratio<=MAX_RATIO;
    }
}
