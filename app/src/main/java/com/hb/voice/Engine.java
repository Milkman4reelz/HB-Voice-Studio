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
        String name = cloneVoice ? "zipvoice" : "kokoro";
        String dir=unpack(context,name);
        configure(dir,cloneVoice);
    }
    static String unpack(Context context,String name)throws IOException {
        File root = new File(context.getNoBackupFilesDir(), name + (name.equals("zipvoice") ? "-15" : "-10"));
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
            OfflineTtsZipVoiceModelConfig p=config.getModel().getZipvoice();
            p.setTokens(dir+"tokens.txt");
            p.setEncoder(dir+"encoder.int8.onnx");
            p.setDecoder(dir+"decoder.int8.onnx");
            p.setDataDir(dir+"espeak-ng-data");
            p.setLexicon(dir+"lexicon.txt");
            p.setVocoder(dir+"vocos.onnx");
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
        render(context,script,speaker,reference,speed,pitch,output,6);
    }
    void render(Context context, String script, int speaker, Reference reference,
                float speed, float pitch, File output,int steps) throws IOException {
        String prompt=reference==null?null:SpeechCheck.transcribe(context,reference.samples,reference.rate);
        load(context, reference != null);
        try {
        GeneratedAudio audio;
        if (reference != null) {
            GenerationConfig options = new GenerationConfig();
            options.setNumSteps(steps);
            // Keep pauses at their generated length. The binding defaults to 0.2.
            options.setSilenceScale(1f);
            options.setSpeed(speed);
            options.setReferenceText(prompt);
            options.setExtra(java.util.Collections.singletonMap("min_char_in_sentence","30"));
            options.setReferenceAudio(reference.samples);
            options.setReferenceSampleRate(reference.rate);
            audio = tts.generateWithConfig(script, options);
            speed=1f;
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
            double refHz=VoicePitch.median(reference.samples,reference.rate);
            double cloneHz=VoicePitch.median(raw,rate);
            if((context.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0)
                android.util.Log.i("HBTest","Pitch reference="+refHz+" generated="+cloneHz);
            if(!VoicePitch.compatible(refHz,cloneHz))
                throw new SpeechCheck.Unclear("Generated pitch is unlike the recording. No mismatched clone was saved.");
            try(VoiceMatch match=new VoiceMatch(context)){
                float[] target=match.encode(reference.samples,reference.rate);
                double score=VoiceMatch.cosine(target,match.encode(raw,rate));
                if((context.getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0)
                    android.util.Log.i("HBTest","Speaker cosine "+score);
                if(score<VoiceMatch.MIN_SIMILARITY) throw new SpeechCheck.Unclear("Generated speaker differs from your recording. No mismatched clone was saved.");
            }
        }
        short[] pcm=Audio.process(raw,rate,speed,pitch);
        if(reference!=null)SpeechCheck.verify(context,pcm,rate,script);
        Audio.wave(output,rate,pcm);
        } finally { if (reference != null) close(); }
    }
}

