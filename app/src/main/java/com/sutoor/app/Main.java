package com.sutoor.app;
import android.animation.*;
import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;

public class Main extends Activity {
  static final int INK=0xFF16123A, VIOLET=0xFF6D4AFF, MINT=0xFF4DE8C2, PAGE=0xFFF5F4FB;
  final String[] LANG={"auto","ar","en","fr"}, LANGNAME={"تلقائي","العربية","English","Français"};
  LinearLayout box; TextView[] models=new TextView[6], langs=new TextView[4], kinds=new TextView[2];
  TextView get, pick, go, status, preview, save, share; ProgressBar bar; SharedPreferences prefs; Uri file; final Handler ui=new Handler(Looper.getMainLooper()); String shown="";

  /** Animated waveform header; moves faster while working. */
  class Wave extends View {
    final Paint p=new Paint(1); float t;
    Wave(Context c){ super(c); setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{VIOLET,INK})); }
    protected void onDraw(Canvas c){
      float w=getWidth(), h=getHeight(); t+=Work.busy?0.18f:0.04f;
      p.setColor(Color.WHITE); p.setTextAlign(Paint.Align.CENTER); p.setFakeBoldText(true); p.setTextSize(h*0.24f); c.drawText("سطور",w/2,h*0.36f,p);
      p.setFakeBoldText(false); p.setTextSize(h*0.085f); p.setAlpha(200); c.drawText("حوّل أي صوت أو فيديو إلى نص، دون إنترنت",w/2,h*0.52f,p);
      p.setColor(MINT); p.setStrokeWidth(w/100); p.setStrokeCap(Paint.Cap.ROUND);
      for (int i=0;i<31;i++) { float x=w*0.12f+i*w*0.76f/30, a=h*0.03f+h*0.11f*Math.abs((float)Math.sin(t+i*0.55f)); c.drawLine(x,h*0.76f-a,x,h*0.76f+a,p); }
      postInvalidateDelayed(33);
    }
  }
  int dp(int v){ return (int)(v*getResources().getDisplayMetrics().density); }
  GradientDrawable shape(int color,int stroke){ GradientDrawable g=new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(18)); g.setStroke(dp(1),stroke); return g; }
  TextView text(ViewGroup to,String s,int size,int color){ TextView v=new TextView(this); v.setText(s); v.setTextSize(size); v.setTextColor(color); v.setGravity(Gravity.CENTER); to.addView(v); return v; }
  TextView button(ViewGroup to,String s,Runnable r){
    TextView v=text(to,s,16,INK); v.setPadding(dp(14),dp(14),dp(14),dp(14)); v.setBackground(shape(Color.WHITE,0xFFE2DFF3));
    LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2); p.setMargins(dp(4),dp(5),dp(4),dp(5)); v.setLayoutParams(p);
    v.setOnClickListener(x -> { x.animate().scaleX(.96f).scaleY(.96f).setDuration(80).withEndAction(() -> x.animate().scaleX(1).scaleY(1).setDuration(120)); r.run(); paint(); });
    return v;
  }
  LinearLayout row(){ LinearLayout r=new LinearLayout(this); box.addView(r); return r; }
  void cell(TextView v){ LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)v.getLayoutParams(); p.width=0; p.weight=1; }
  void title(String s){ TextView v=text(box,s,18,INK); v.setTypeface(null,Typeface.BOLD); v.setGravity(Gravity.START); v.setPadding(0,dp(18),0,dp(6)); }
  int sel(String k,int d){ return prefs.getInt(k,d); }
  void set(String k,int v){ prefs.edit().putInt(k,v).apply(); }

  protected void onCreate(Bundle b){
    super.onCreate(b); prefs=getPreferences(0);
    getWindow().setStatusBarColor(VIOLET);
    LinearLayout root=new LinearLayout(this); root.setOrientation(1); root.setLayoutDirection(1); root.setBackgroundColor(PAGE);
    root.addView(new Wave(this),-1,dp(190));
    box=new LinearLayout(this); box.setOrientation(1); box.setPadding(dp(16),0,dp(16),dp(32)); box.setLayoutTransition(new LayoutTransition()); root.addView(box);
    title("١. النموذج");
    for (int i=0;i<6;i++) { final int k=i; models[i]=button(box,"",() -> set("model",k)); }
    get=button(box,"",() -> start(new Intent(this,Work.class).putExtra("model",sel("model",4))));
    title("٢. اللغة");
    LinearLayout l=row(); for (int i=0;i<4;i++) { final int k=i; langs[i]=button(l,LANGNAME[i],() -> set("lang",k)); cell(langs[i]); }
    title("٣. الملف");
    pick=button(box,"اختر ملف صوت أو فيديو",() -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),1));
    go=button(box,"ابدأ التفريغ",() -> { if (file!=null) start(new Intent(this,Work.class).setData(file).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra("model",sel("model",4)).putExtra("lang",LANG[sel("lang",0)])); });
    bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal); bar.setMax(1000); bar.setProgressTintList(android.content.res.ColorStateList.valueOf(VIOLET)); box.addView(bar,-1,dp(20));
    status=text(box,"",14,INK);
    title("٤. النتيجة");
    LinearLayout k=row(); String[] n={"نص TXT","ترجمة SRT"}; for (int i=0;i<2;i++) { final int x=i; kinds[i]=button(k,n[i],() -> { set("kind",x); shown=""; }); cell(kinds[i]); }
    preview=text(box,"",15,INK); preview.setGravity(Gravity.START); preview.setTextIsSelectable(true); preview.setBackground(shape(Color.WHITE,0xFFE2DFF3)); preview.setPadding(dp(16),dp(16),dp(16),dp(16));
    save=button(box,"حفظ الملف",() -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,result().getName()),2));
    share=button(box,"مشاركة النص",() -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,read()),"مشاركة")));
    ScrollView s=new ScrollView(this); s.addView(root); s.setBackgroundColor(PAGE); s.setFitsSystemWindows(true); setContentView(s);
    box.setAlpha(0); box.setTranslationY(dp(40)); box.animate().alpha(1).translationY(0).setDuration(600);
    if (Build.VERSION.SDK_INT>=33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
    ui.post(new Runnable(){ public void run(){ paint(); ui.postDelayed(this,500); }});
  }
  protected void onDestroy(){ ui.removeCallbacksAndMessages(null); super.onDestroy(); }
  void start(Intent i){ if (!Work.busy) startForegroundService(i); }
  File result(){ return new File(getFilesDir(), sel("kind",0)==0?"result.txt":"result.srt"); }
  String read(){ try { return new String(Files.readAllBytes(result().toPath()),"UTF-8"); } catch (Exception e) { return ""; } }
  void chip(TextView v,boolean on){ v.setBackground(shape(on?VIOLET:Color.WHITE,on?VIOLET:0xFFE2DFF3)); v.setTextColor(on?Color.WHITE:INK); }
  void enable(TextView v,boolean on){ v.setEnabled(on); v.setAlpha(on?1f:.4f); }
  void paint(){
    int m=sel("model",4); boolean have=Work.model(this,m).exists();
    for (int i=0;i<6;i++) { models[i].setText(Work.NAME[i]+(Work.model(this,i).exists()?"  ✓":"")+"\n"+Work.INFO[i]); chip(models[i],i==m); }
    for (int i=0;i<4;i++) chip(langs[i],i==sel("lang",0));
    for (int i=0;i<2;i++) chip(kinds[i],i==sel("kind",0));
    get.setText(have?"النموذج جاهز ✓":"تنزيل النموذج"); enable(get,!have && !Work.busy); enable(go,have && file!=null && !Work.busy);
    status.setText(Work.message);
    bar.setVisibility(Work.busy?View.VISIBLE:View.GONE); bar.setIndeterminate(Work.percent<0);
    if (Work.percent>=0) ObjectAnimator.ofInt(bar,"progress",Work.percent*10).setDuration(400).start();
    String r=read(); if (!r.equals(shown) || preview.length()==0) { shown=r; preview.setText(r.isEmpty()?"ستظهر النتيجة هنا":r.substring(0,Math.min(r.length(),20000))); }
    enable(save,!r.isEmpty()); enable(share,!r.isEmpty());
  }
  protected void onActivityResult(int q,int res,Intent d){
    if (res!=RESULT_OK || d==null) return;
    if (q==1) { file=d.getData(); try (android.database.Cursor c=getContentResolver().query(file,null,null,null,null)) { if (c.moveToFirst()) pick.setText("✓ "+c.getString(c.getColumnIndexOrThrow("_display_name"))); } }
    else try (OutputStream o=getContentResolver().openOutputStream(d.getData())) { Files.copy(result().toPath(),o); Work.message="تم الحفظ ✓"; } catch (Exception e) { Work.message="تعذر الحفظ"; }
  }
}
