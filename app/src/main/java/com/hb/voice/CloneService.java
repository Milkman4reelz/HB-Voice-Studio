package com.hb.voice;

import android.app.Service;
import android.content.*;
import android.os.*;
import android.net.Uri;
import java.io.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

// One private process per session. Unbinding can stop a stalled native call
// without interrupting the Activity or losing the selected voice.
public final class CloneService extends Service {
    private final ExecutorService serial=Executors.newSingleThreadExecutor();
    public IBinder onBind(Intent intent){
        return new Messenger(new Handler(Looper.getMainLooper(),msg->{
            Bundle args=msg.getData();
            Messenger reply=msg.replyTo;
            serial.execute(()->{
                Engine e=new Engine();
                try{
                    File wav=new File(getCacheDir(),args.getString("input"));
                    Reference r=readPreparedReference(wav);
                    wav.delete();
                    File out=new File(getCacheDir(),args.getString("output"));
                    if(r.rate==48000){
                        float[] half=new float[r.samples.length/2];
                        for(int i=0;i<half.length;i++){
                            int j=2*i;
                            half[i]=(r.samples[Math.max(0,j-1)]+2*r.samples[j]+r.samples[j+1])*.25f;
                        }
                        r=new Reference(half,24000);
                    }
                    try{
                        e.render(this,args.getString("text"),0,r,args.getFloat("speed"),args.getFloat("pitch"),out);
                    }catch(SpeechCheck.Unclear failed){
                        int end=Math.min(r.samples.length,6*r.rate);
                        Reference shorter=new Reference(java.util.Arrays.copyOf(r.samples,end),r.rate);
                        e.render(this,args.getString("text"),0,shorter,args.getFloat("speed"),args.getFloat("pitch"),out);
                    }
                    reply.send(Message.obtain(null,1));
                }catch(Throwable ex){
                    Message error=Message.obtain(null,2);
                    Bundle b=new Bundle();
                    b.putString("reason",ex.getClass().getSimpleName()+" · "+ex.getMessage());
                    error.setData(b);
                    try{reply.send(error);}catch(RemoteException ignored){}
                }finally{e.close();}
            });
            return true;
        })).getBinder();
    }
    // Read our own canonical PCM WAV without trimming or normalizing twice.
    private static Reference readPreparedReference(File wav)throws IOException {
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(wav)))){
            byte[] header=new byte[44];in.readFully(header);
            java.nio.ByteBuffer h=java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            int rate=h.getInt(24), bytes=h.getInt(40);
            if(rate<8000||rate>192000||bytes<0||bytes%2!=0||bytes>rate*20||wav.length()!=44L+bytes)
                throw new IOException("Invalid prepared reference");
            float[] samples=new float[bytes/2];
            for(int i=0;i<samples.length;i++)samples[i]=Short.reverseBytes(in.readShort())/32768f;
            return new Reference(samples,rate);
        }
    }
    public void onDestroy(){
        serial.shutdownNow();
        super.onDestroy();
        if(getPackageName().concat(":clone").equals(processName())) android.os.Process.killProcess(android.os.Process.myPid());
    }
    private String processName(){
        if(Build.VERSION.SDK_INT>=28)return android.app.Application.getProcessName();
        try(BufferedReader reader=new BufferedReader(new FileReader("/proc/self/cmdline"))){
            return reader.readLine().trim();
        }catch(Exception e){return "";}
    }

    // Called only from the studio's background worker.
    static void runClone(Context c,Reference ref,String text,float speed,float pitch,
                         File out,Consumer<String> update,java.util.function.BooleanSupplier canceled)throws Exception{
        File in=File.createTempFile("hb-input-", ".wav",c.getCacheDir());
        ArrayBlockingQueue<String> result=new ArrayBlockingQueue<>(1);
        Message request=Message.obtain(null,1);
        request.replyTo=new Messenger(new Handler(Looper.getMainLooper(),m->{
            result.offer(m.what==1?"":m.getData().getString("reason","Voice engine error"));
            return true;
        }));
        ServiceConnection connection=new ServiceConnection(){
            public void onServiceConnected(ComponentName n,IBinder binder){
                try{new Messenger(binder).send(request);}
                catch(Exception e){result.offer("Could not start clone. Try again.");}
            }
            public void onServiceDisconnected(ComponentName n){result.offer("Voice engine stopped. Try a shorter line.");}
            public void onBindingDied(ComponentName n){onServiceDisconnected(n);}
        };
        boolean bound=false;
        try{
            Booth.write(in,ref);
            Bundle b=new Bundle();
            b.putString("input",in.getName());b.putString("output",out.getName());
            b.putString("text",text);b.putFloat("speed",speed);b.putFloat("pitch",pitch);
            request.setData(b);
            bound=c.bindService(new Intent(c,CloneService.class),connection,Context.BIND_AUTO_CREATE);
            if(!bound)throw new IOException("Cannot open voice engine.");
            long start=SystemClock.elapsedRealtime();
            int last=-1,limit=Math.min(300,115+text.length());
            for(;;){
                int seconds=(int)((SystemClock.elapsedRealtime()-start)/1000);
                if(canceled.getAsBoolean())throw new IOException("Clone canceled. Your sample is still selected.");
                if(seconds>=limit)throw new IOException("Clone timed out. Try Test my clone or use a shorter sentence.");
                if(seconds!=last){last=seconds;update.accept("Generating and checking speech · "+seconds+" s / "+limit+" s");}
                String msg=result.poll(200,TimeUnit.MILLISECONDS);
                if(msg==null)continue;
                if(!msg.isEmpty())throw new IOException(msg);
                if(out.length()<4844)throw new IOException("No usable speech. Try a new recording.");
                return;
            }
        }finally{
            if(bound)c.unbindService(connection);
            in.delete();
        }
    }
}
