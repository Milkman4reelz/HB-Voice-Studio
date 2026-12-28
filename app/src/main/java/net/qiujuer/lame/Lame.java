package net.qiujuer.lame;

// Minimal JNI binding. On Android a tagged 64-bit pointer can be negative.
public final class Lame implements AutoCloseable {
    static { System.loadLibrary("mp3lame-lib"); }
    private long handle;
    private static native long nInit(int rate,int channels,int output,int kbps,int mode,int quality);
    private static native int nEncodeShort(long h,short[] l,short[] r,int count,byte[] out);
    private static native int nFlush(long h,byte[] out);
    private static native void nClose(long h);
    public Lame(int rate,int channels,int output,int kbps,int mode,int quality) {
        handle=nInit(rate,channels,output,kbps,mode,quality);
        if (handle==(int)handle) throw new IllegalStateException("MP3 initialization failed");
    }
    public int encode(short[] l,short[] r,int count,byte[] out) {return nEncodeShort(handle,l,r,count,out);}
    public int flush(byte[] out) {return nFlush(handle,out);}
    public void close() {if(handle!=0)nClose(handle); handle=0;}
}
