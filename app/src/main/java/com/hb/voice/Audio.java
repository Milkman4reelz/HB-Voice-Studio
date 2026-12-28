package com.hb.voice;

import java.io.*;
import java.nio.*;
import sonic.Sonic;
import net.qiujuer.lame.Lame;

final class Audio {
    static short[] process(float[] samples, int rate, float speed, float semitones) throws IOException {
        if (samples.length == 0 || rate < 8000) throw new IOException("No speech returned. Try a shorter line.");
        if(speed==1f && semitones==0f){
            short[] direct=new short[samples.length];
            boolean audible=false;
            for(int i=0;i<direct.length;i++){
                direct[i]=(short)Math.round(32767f*Math.max(-1f,Math.min(1f,samples[i])));
                audible|=Math.abs((int)direct[i])>30;
            }
            if(!audible)throw new IOException("Silent audio");
            return direct;
        }
        Sonic sonic = new Sonic(rate, 1);
        sonic.setSpeed(speed);
        sonic.setPitch((float)Math.pow(2, semitones / 12.0));
        sonic.writeFloatToStream(samples, samples.length);
        sonic.flushStream();
        short[] pcm = new short[sonic.samplesAvailable()];
        sonic.readShortFromStream(pcm, pcm.length);
        for (short v : pcm) if (Math.abs((int)v) > 30) return pcm;
        throw new IOException("Silent take. Check your script or reference.");
    }

    static void wave(File file, int rate, short[] pcm) throws IOException {
        ByteBuffer h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        h.putInt(0x46464952).putInt(36 + pcm.length * 2).putInt(0x45564157);
        h.putInt(0x20746d66).putInt(16).putShort((short)1).putShort((short)1);
        h.putInt(rate).putInt(rate * 2).putShort((short)2).putShort((short)16);
        h.putInt(0x61746164).putInt(pcm.length * 2);
        try (OutputStream out = new BufferedOutputStream(new FileOutputStream(file))) {
            out.write(h.array());
            for (short v : pcm) {
                out.write(v);
                out.write(v >> 8);
            }
        }
    }

    // Only reads the canonical mono PCM files produced by wave().
    static void mp3(File file, OutputStream out) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
            byte[] header = new byte[44];
            in.readFully(header);
            int rate = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN).getInt(24);
            try (Lame encoder = new Lame(rate, 1, rate, 96, 3, 2)) {
                byte[] encoded = new byte[16384];
                short[] block = new short[4096];
                long left = (file.length() - 44) / 2;
                while (left > 0) {
                    int n = (int)Math.min(block.length, left);
                    for (int i=0; i<n; i++) block[i] = Short.reverseBytes(in.readShort());
                    int size = encoder.encode(block, block, n, encoded);
                    if (size < 0) throw new IOException("MP3 encoder failed");
                    out.write(encoded, 0, size);
                    left -= n;
                }
                int size = encoder.flush(encoded);
                if (size < 0) throw new IOException("MP3 flush failed");
                out.write(encoded, 0, size);
            }
        }
    }
}
