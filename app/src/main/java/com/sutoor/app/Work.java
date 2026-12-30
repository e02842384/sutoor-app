package com.sutoor.app;
import android.app.*;
import android.content.Intent;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.regex.*;

/** Foreground service for model downloads and transcription. */
public class Work extends Service {
  static final String[] ID={"tiny","base","small","medium-q5_0","large-v3-turbo-q5_0","large-v3-q5_0"};
  static final String[] NAME={"السريع","الأساسي","المتوازن","الدقيق","الاحترافي (موصى به)","الأقصى"};
  static final String[] INFO={"٧٨ م.ب · أسرع، دقة بسيطة","١٤٨ م.ب · دقة مقبولة","٤٨٨ م.ب · دقة جيدة","٥٣٩ م.ب · دقة عالية، أبطأ","٥٧٤ م.ب · دقة عالية جداً","١.١ ج.ب · أعلى دقة، بطيء"};
  static volatile boolean busy; static volatile int percent=-1; static volatile String message="";
  static File model(android.content.Context c,int i){ return new File(c.getFilesDir(),"ggml-"+ID[i]+".bin"); }
  public IBinder onBind(Intent i){ return null; }

  Notification note(boolean on){
    Notification.Builder b=new Notification.Builder(this,"w").setSmallIcon(R.drawable.fg).setContentTitle("سطور").setContentText(message).setOnlyAlertOnce(true)
      .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class).setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE));
    if (on) b.setOngoing(true).setProgress(100,Math.max(0,percent),percent<0);
    return b.build();
  }
  void step(String m,int p){ message=m; percent=p; getSystemService(NotificationManager.class).notify(1,note(true)); }

  public int onStartCommand(Intent in,int f,int id){
    getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("w","المهام",NotificationManager.IMPORTANCE_LOW));
    startForeground(1,note(true));
    if (busy || in==null) return START_NOT_STICKY;
    busy=true;
    new Thread(() -> {
      PowerManager.WakeLock lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"sutoor:work");
      lock.acquire(6*3600*1000L);
      try { if (in.getData()==null) download(in.getIntExtra("model",0)); else transcribe(in.getData(), in.getIntExtra("model",0), in.getStringExtra("lang")); }
      catch (Exception e) { message="تعذر الإكمال: "+e.getMessage(); }
      lock.release(); busy=false; stopForeground(true); getSystemService(NotificationManager.class).notify(2,note(false)); stopSelf();
    }).start();
    return START_NOT_STICKY;
  }

  void download(int m) throws Exception {
    step("بدء التنزيل...",0);
    File done=model(this,m), part=new File(done.getPath()+".part");
    HttpURLConnection c=(HttpURLConnection)new URL("https://huggingface.co/ggerganov/whisper.cpp/resolve/main/"+done.getName()).openConnection();
    c.setReadTimeout(60000);
    if (part.length()>0) c.setRequestProperty("Range","bytes="+part.length()+"-");
    int code=c.getResponseCode(); if (code/100!=2) throw new IOException("HTTP "+code);
    long n=code==206?part.length():0, total=n+c.getContentLengthLong(), last=0;
    try (InputStream i=c.getInputStream(); OutputStream o=new FileOutputStream(part,code==206)) {
      byte[] b=new byte[1<<16]; int k;
      while ((k=i.read(b))>0) { o.write(b,0,k); n+=k;
        if (SystemClock.elapsedRealtime()-last>600) { last=SystemClock.elapsedRealtime(); int p=(int)(n*100/total); step("تنزيل نموذج "+NAME[m]+" "+p+"%",p); } }
    }
    if (n<total || !part.renameTo(done)) throw new IOException("انقطع الاتصال، أعد المحاولة للاستكمال");
    message="تم تنزيل النموذج"; percent=100;
  }

  void run(Pattern progress, String... cmd) throws Exception {
    cmd[0]=getApplicationInfo().nativeLibraryDir+"/"+cmd[0];
    java.lang.Process p=new ProcessBuilder(cmd).redirectErrorStream(true).start();
    try (BufferedReader r=new BufferedReader(new InputStreamReader(p.getInputStream()))) {
      String s; while ((s=r.readLine())!=null) if (progress!=null) { Matcher x=progress.matcher(s); if (x.find()) { int v=Integer.parseInt(x.group(1)); step("جارٍ التفريغ "+v+"%",v); } }
    }
    if (p.waitFor()!=0) throw new IOException(progress==null?"الملف لا يحتوي على صوت مقروء":"فشل النموذج (قد تكون الذاكرة غير كافية)");
  }

  void transcribe(Uri uri,int m,String lang) throws Exception {
    File src=new File(getCacheDir(),"input"), wav=new File(getCacheDir(),"audio.wav"), out=new File(getCacheDir(),"result");
    new File(getFilesDir(),"result.txt").delete(); new File(getFilesDir(),"result.srt").delete();
    step("جارٍ قراءة الملف...",-1);
    try (InputStream i=getContentResolver().openInputStream(uri)) { Files.copy(i,src.toPath(),StandardCopyOption.REPLACE_EXISTING); }
    step("جارٍ استخراج الصوت...",-1);
    run(null,"libffmpeg.so","-y","-i",src.getPath(),"-vn","-ar","16000","-ac","1","-c:a","pcm_s16le",wav.getPath());
    src.delete();
    step("جارٍ تحميل النموذج...",-1);
    int threads=Math.max(2,Math.min(6,Runtime.getRuntime().availableProcessors()-2));
    run(Pattern.compile("progress *= *(\\d+)%"),"libwhisper.so","-m",model(this,m).getPath(),"-f",wav.getPath(),"-l",lang,"-t",""+threads,"-otxt","-osrt","-of",out.getPath(),"-pp");
    for (String e : new String[]{".txt",".srt"}) Files.move(new File(out.getPath()+e).toPath(), new File(getFilesDir(),"result"+e).toPath(), StandardCopyOption.REPLACE_EXISTING);
    wav.delete(); message="اكتمل التفريغ ✓"; percent=100;
  }
}
