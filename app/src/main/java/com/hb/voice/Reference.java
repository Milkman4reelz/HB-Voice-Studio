package com.hb.voice;

import android.content.Context;
import android.media.*;
import android.net.Uri;
import java.io.*;
import java.nio.*;
import java.util.Arrays;

final class Reference {
    final float[] samples;
    final int rate;
    Reference(float[] samples, int rate) {
        this.samples = samples;
        this.rate = rate;
    }

    static Reference read(Context context, Uri uri) throws IOException {
        MediaExtractor source = new MediaExtractor();
        MediaCodec codec = null;
        try {
            source.setDataSource(context, uri, null);
            MediaFormat format = null;
            for (int i=0; i<source.getTrackCount(); i++) {
                MediaFormat track = source.getTrackFormat(i);
                if (track.getString(MediaFormat.KEY_MIME).startsWith("audio/")) {
                    source.selectTrack(i);
                    format = track;
                    break;
                }
            }
            if (format == null) throw new IOException("Choose a WAV, MP3 or M4A recording");
            String mime = format.getString(MediaFormat.KEY_MIME);
            boolean raw = mime.equals("audio/raw");
            ByteBuffer direct = ByteBuffer.allocateDirect(1048576);
            if (!raw) {
                codec = MediaCodec.createDecoderByType(mime);
                codec.configure(format,null,null,0);
                codec.start();
            }
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            int count=0, rate=0;
            float[] pcm = null;
            boolean end=false;
            long deadline = android.os.SystemClock.elapsedRealtime()+30000;
            while (android.os.SystemClock.elapsedRealtime()<deadline) {
                int index=-1;
                ByteBuffer data;
                if (raw) {
                    direct.clear();
                    int n = source.readSampleData(direct,0);
                    if (n<=0) break;
                    direct.position(0).limit(n);
                    data = direct;
                    source.advance();
                } else {
                    if (!end) {
                        int slot = codec.dequeueInputBuffer(10000);
                        if (slot>=0) {
                            int n = source.readSampleData(codec.getInputBuffer(slot),0);
                            end = n<0;
                            codec.queueInputBuffer(slot,0,Math.max(0,n),end?0:source.getSampleTime(),end?MediaCodec.BUFFER_FLAG_END_OF_STREAM:0);
                            if (!end) source.advance();
                        }
                    }
                    index = codec.dequeueOutputBuffer(info,10000);
                    if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) format = codec.getOutputFormat();
                    if (index<0) continue;
                    data = codec.getOutputBuffer(index);
                    if (data == null) { codec.releaseOutputBuffer(index,false); continue; }
                    data.clear();
                    data.position(info.offset);
                    data.limit(info.offset + info.size);
                }
                rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                int channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                if (channels<1 || channels>8 || rate<8000 || rate>192000) throw new IOException("Unsupported audio format");
                if (pcm == null) pcm = new float[rate*15];
                int enc = format.containsKey(MediaFormat.KEY_PCM_ENCODING) ? format.getInteger(MediaFormat.KEY_PCM_ENCODING) : 2;
                if (enc!=2 && enc!=4) throw new IOException("Use a 16-bit WAV or M4A");
                data.order(ByteOrder.LITTLE_ENDIAN);
                while (data.remaining()>=channels*(enc==4?4:2) && count<pcm.length) {
                    float sum=0;
                    for(int c=0; c<channels; c++) sum += enc==4 ? data.getFloat() : data.getShort()/32768f;
                    pcm[count++] = sum/channels;
                }
                if (!raw) codec.releaseOutputBuffer(index,false);
                if (count==pcm.length || (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0) break;
            }
            if(count==0)throw new IOException("No audio decoded. Try a WAV file or record here.");
            return new Reference(Sample.clean(pcm,count,rate),rate);
        } finally {
            if (codec!=null) codec.release();
            source.release();
        }
    }
}

