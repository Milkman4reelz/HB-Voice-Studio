package com.hb.voice;

import android.content.Context;
import com.k2fsa.sherpa.onnx.*;
import java.io.IOException;

final class VoiceMatch implements AutoCloseable {
    static final double MIN_SIMILARITY=0.55;
    private final SpeakerEmbeddingExtractor model;
    VoiceMatch(Context context) throws IOException {
        String path = Engine.unpack(context,"speaker")+"camp.onnx";
        model = new SpeakerEmbeddingExtractor(null,
            new SpeakerEmbeddingExtractorConfig(path,2,false,"cpu"));
    }
    float[] encode(float[] samples, int rate) throws IOException {
        OnlineStream stream = model.createStream();
        try {
            stream.acceptWaveform(samples,rate);
            stream.inputFinished();
            if(!model.isReady(stream)) throw new IOException("Need a longer speech sample");
            float[] embedding=model.compute(stream);
            if(embedding==null || embedding.length==0) throw new IOException("Unable to compare voices");
            return embedding;
        } finally { stream.release(); }
    }
    static double cosine(float[] a,float[] b) throws IOException {
        if(a.length!=b.length) throw new IOException("Incompatible voices");
        double aa=0,bb=0,ab=0;
        for(int i=0;i<a.length;i++){
            aa+=a[i]*a[i];
            bb+=b[i]*b[i];
            ab+=a[i]*b[i];
        }
        double score=ab/Math.sqrt(aa*bb);
        if(!Double.isFinite(score)) throw new IOException("Invalid voice measurement");
        return score;
    }
    public void close(){model.release();}
}
