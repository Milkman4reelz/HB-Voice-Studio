package com.hb.voice;

import android.content.Context;
import java.io.*;
import java.util.zip.*;
import com.k2fsa.sherpa.onnx.*;

final class Engine {
    private OfflineTts tts;
    private boolean cloning;

    void close() {
        if (tts != null) tts.free();
        tts = null;
    }

    // Runs on the serial render executor. Keep one model in memory.
    private void load(Context context, boolean cloneVoice) throws IOException {
        if (tts != null && cloning == cloneVoice) return;
        close();
        String name = cloneVoice ? "pocket" : "kokoro";
        String dir=unpack(context,name);
        configure(dir,cloneVoice);
    }
    static String unpack(Context context,String name)throws IOException {
        File root = new File(context.getNoBackupFilesDir(), name + (name.equals("pocket") ? "-15" : "-10"));
        File marker = new File(root,"ready");
        if (!marker.exists()) {
            root.mkdirs();
            try (ZipInputStream zip = new ZipInputStream(context.getAssets().open(name + ".zip"))) {
                ZipEntry entry;
                byte[] buf = new byte[65536];
                while ((entry = zip.getNextEntry()) != null) {
                    if (entry.isDirectory()) continue;
                    File dest = new File(root,entry.getName());
                    if (!dest.getCanonicalPath().startsWith(root.getCanonicalPath()+"/")) throw new IOException("Invalid pack");
                    dest.getParentFile().mkdirs();
                    try (OutputStream out = new FileOutputStream(dest)) {
                        int n;
                        while ((n = zip.read(buf)) != -1) out.write(buf,0,n);
                    }
                }
            }
            marker.createNewFile();
        }
        return root.getAbsolutePath()+"/";
    }
    private void configure(String dir,boolean cloneVoice){
        OfflineTtsConfig config = new OfflineTtsConfig();
        config.getModel().setNumThreads(3);
        if (cloneVoice) {
            OfflineTtsPocketModelConfig p = config.getModel().getPocket();
            p.setLmFlow(dir+"lm_flow.onnx");
            p.setLmMain(dir+"lm_main.onnx");
            p.setEncoder(dir+"encoder.onnx");
            p.setDecoder(dir+"decoder.onnx");
            p.setTextConditioner(dir+"text_conditioner.onnx");
            p.setVocabJson(dir+"vocab.json");
            p.setTokenScoresJson(dir+"token_scores.json");
            p.setVoiceEmbeddingCacheCapacity(0);
        } else {
            OfflineTtsKokoroModelConfig k = config.getModel().getKokoro();
            k.setModel(dir+"voice.onnx");
            k.setTokens(dir+"tokens.txt");
            k.setVoices(dir+"voices.bin");
            k.setDataDir(dir+"espeak-ng-data");
        }
        tts = new OfflineTts(null, config);
        cloning = cloneVoice;
    }

    void render(Context context, String script, int speaker, Reference reference,
                float speed, float pitch, File output) throws IOException {
        load(context, reference != null);
        try {
        GeneratedAudio audio;
        if (reference != null) {
            GenerationConfig options = new GenerationConfig();
            options.setNumSteps(5);
            options.setExtra(java.util.Collections.singletonMap("temperature","0.6"));
            options.setReferenceAudio(reference.samples);
            options.setReferenceSampleRate(reference.rate);
            audio = tts.generateWithConfig(script, options);
        } else {
            audio = tts.generate(script, speaker, speed);
            speed=1f;
        }
        if (audio == null) throw new IOException("Could not render speech");
        int rate = audio.getSampleRate();
        float[] raw=audio.getSamples();
        if(reference!=null) {
            close();
            SpeechCheck.level(raw);
            SpeechCheck.checkSignal(raw,rate);
            try(VoiceMatch match=new VoiceMatch(context)){
                float[] target=match.encode(reference.samples,reference.rate);
                double score=VoiceMatch.cosine(target,match.encode(raw,rate));
                if((context.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0)
                    android.util.Log.i("HBTest","Speaker cosine "+score);
                if(score<0.35) throw new SpeechCheck.Unclear("Voice differed from the recording. Playback blocked. Try a longer sentence or a clearer sample.");
            }
        }
        short[] pcm=Audio.process(raw,rate,speed,pitch);
        if(reference!=null)SpeechCheck.verify(context,pcm,rate,script);
        Audio.wave(output,rate,pcm);
        } finally { if (reference != null) close(); }
    }
}

