package studio.swz.draw;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.Point;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.content.res.Configuration;
import java.util.*;

public class DrawService extends AccessibilityService {
    static final String TARGET="jp.ne.ibis.ibispaintx.app";
    static DrawService instance;
    static String status="Enable the SWITZ accessibility service to start.";
    private final Handler h=new Handler(Looper.getMainLooper());
    private List<List<Geometry.P>> paths;
    private List<Integer> colors;
    private List<String> palette;
    private Map<String,Point> swatches;
    private Point activeSample;
    private int canvasBottom; private boolean detectSample;
    private String key="", currentColor="";
    private boolean running,armed,autoColor;
    private int pos,limit,session,activeWindow=-1,rejected,lastVerified=-1;
    private double speed;
    private Runnable watchdog;
    @Override protected void onServiceConnected(){super.onServiceConnected();instance=this;status="Service ready. No drawing active.";}
    private int targetWindow(){
        if(getResources().getConfiguration().orientation!=Configuration.ORIENTATION_PORTRAIT)return -1;
        AccessibilityNodeInfo node=getRootInActiveWindow();if(node==null)return -1;
        try{return TARGET.contentEquals(node.getPackageName()==null?"":node.getPackageName())?node.getWindowId():-1;}finally{node.recycle();}
    }
    private boolean targetActive(){int id=targetWindow();return id>=0&&(activeWindow<0||activeWindow==id);}
    @Override public void onAccessibilityEvent(AccessibilityEvent e){if(running&&!armed&&e.getPackageName()!=null&&!TARGET.contentEquals(e.getPackageName())&&!targetActive())stop("Paused: left ibisPaint X. An in-flight stroke may have partly drawn.");}
    @Override public void onInterrupt(){stop("Paused: service interrupted.");}
    @Override public void onDestroy(){stop("Service disabled.");if(instance==this)instance=null;super.onDestroy();}
    private void checkpoint(){if(!key.isEmpty())getSharedPreferences("drawing-checkpoint",MODE_PRIVATE).edit().putString("key",key).putInt("next",pos).putInt("limit",limit).apply();}
    int savedPosition(String k,int n){android.content.SharedPreferences p=getSharedPreferences("drawing-checkpoint",MODE_PRIVATE);return k.equals(p.getString("key",""))&&n==p.getInt("limit",-1)?Math.max(0,Math.min(n,p.getInt("next",0))):-1;}
    void stop(String reason){if(running)checkpoint();session++;h.removeCallbacksAndMessages(null);running=false;armed=false;activeWindow=-1;watchdog=null;status=reason+(limit>0?" [confirmed "+pos+"/"+limit+"]":"");}
    void start(List<List<Geometry.P>> p,List<Integer> c,List<String> pal,int count,double pxPerMs,int delay,String k,int from,boolean automatic,Map<String,Point> sw,Point sample,int bottom){
        if(running)stop("Previous job paused.");paths=p;colors=c;palette=pal;limit=Math.min(count,p.size());pos=Math.min(from,limit);speed=pxPerMs;key=k;running=true;armed=true;autoColor=automatic;swatches=sw;activeSample=sample;canvasBottom=bottom;detectSample=sample==null&&!pal.isEmpty();currentColor="";rejected=0;lastVerified=-1;int token=++session;checkpoint();
        if(pos>=limit){stop("All planned gestures already confirmed.");return;}
        // Never trust dialog confirmation as evidence of the actual brush colour.
        status="Opening ibisPaint X • "+pos+"/"+limit+" confirmed";
        h.postDelayed(()->{if(token!=session)return;armed=false;activeWindow=targetWindow();if(activeWindow<0){stop("Paused: ibisPaint X not active at countdown end.");return;}next(token);},delay*1000L);
    }
    private Path continuous(List<Geometry.P> p){
        Path a=new Path();Geometry.P first=p.get(0);a.moveTo(first.x,first.y);
        for(int i=1;i<p.size()-1;i++){
            Geometry.P u=p.get(i-1),v=p.get(i),w=p.get(i+1);double d1=Geometry.distance(u,v),d2=Geometry.distance(v,w);
            double dot=d1*d2==0?-1:((v.x-u.x)*(w.x-v.x)+(v.y-u.y)*(w.y-v.y))/(d1*d2);
            if(dot>.75&&d1>.1&&d2>.1){double r=Math.min(.45,Math.min(d1,d2)*.18);float ax=(float)(v.x+(u.x-v.x)*r/d1),ay=(float)(v.y+(u.y-v.y)*r/d1),bx=(float)(v.x+(w.x-v.x)*r/d2),by=(float)(v.y+(w.y-v.y)*r/d2);a.lineTo(ax,ay);a.quadTo(v.x,v.y,bx,by);}else a.lineTo(v.x,v.y);
        }
        Geometry.P last=p.get(p.size()-1);a.lineTo(last.x,last.y);return a;
    }
    private void clearWatch(){if(watchdog!=null)h.removeCallbacks(watchdog);watchdog=null;}
    private void watch(int token,long ms){clearWatch();watchdog=()->{if(token==session&&running)stop("Paused: gesture callback timed out. Inspect the last mark before resuming.");};h.postDelayed(watchdog,ms+2500);}
    private boolean live(int token){return token==session&&running&&targetActive();}
    private static boolean match(Bitmap b,Point p,String hex){if(p==null||p.x<1||p.y<1||p.x>=b.getWidth()-1||p.y>=b.getHeight()-1)return false;int want=Color.parseColor(hex),ok=0;for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){int v=b.getPixel(p.x+dx,p.y+dy);if(Math.max(Math.abs(Color.red(v)-Color.red(want)),Math.max(Math.abs(Color.green(v)-Color.green(want)),Math.abs(Color.blue(v)-Color.blue(want))))<=18)ok++;}return ok>=7;}
    interface ImageCheck{void accept(Bitmap b);}
    private void screenshot(int token,ImageCheck check,int retry){
        if(!live(token)){if(token==session)stop("Paused: target window changed before colour verification.");return;}
        if(Build.VERSION.SDK_INT<30){stop("Auto swatches require Android 11+. Use manual palette passes.");return;}
        watch(token,4500);
        takeScreenshot(Display.DEFAULT_DISPLAY,getMainExecutor(),new TakeScreenshotCallback(){
            @Override public void onSuccess(ScreenshotResult r){HardwareBuffer buf=r.getHardwareBuffer();Bitmap hardware=null,b=null;try{if(token==session)clearWatch();if(!live(token)){if(token==session)stop("Paused: window changed during colour verification.");return;}hardware=Bitmap.wrapHardwareBuffer(buf,r.getColorSpace());if(hardware==null)throw new IllegalStateException("No screenshot bitmap");b=hardware.copy(Bitmap.Config.ARGB_8888,false);if(b==null)throw new IllegalStateException("No readable screenshot");check.accept(b);}catch(RuntimeException ex){if(token==session)stop("Colour verification failed: "+ex.getMessage());}finally{if(b!=null)b.recycle();if(hardware!=null)hardware.recycle();buf.close();}}
            @Override public void onFailure(int error){if(token!=session||!running)return;clearWatch();if(retry<2)h.postDelayed(()->screenshot(token,check,retry+1),650);else stop("Paused: screenshot unavailable ("+error+"). Use manual colour passes.");}
        });
    }
    private boolean resolveSample(Bitmap b){
        if(!detectSample)return activeSample!=null;
        int[] found=BrushSample.locate(b.getWidth(),b.getHeight(),canvasBottom,b::getPixel);
        if(found==null){stop("Paused: could not locate the bottom brush colour square. Keep the full ibisPaint toolbar visible, or enter an optional sample override.");return false;}
        activeSample=new Point(found[0],found[1]);return true;
    }
    private void chooseColor(int token,String wanted){
        status="Verifying palette "+wanted+" • "+pos+"/"+limit;
        screenshot(token,b->{if(!resolveSample(b))return;if(match(b,activeSample,wanted)){currentColor=wanted;lastVerified=pos;next(token);return;}Point pt=swatches.get(wanted);if(!match(b,pt,wanted)){stop("Paused: swatch "+wanted+" not visible at calibrated position. Select colour manually or recalibrate.");return;}
            if(!live(token)){stop("Paused: target changed.");return;}
            Path p=new Path();p.moveTo(pt.x,pt.y);GestureDescription g=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,85)).build();watch(token,85);
            boolean ok=dispatchGesture(g,new GestureResultCallback(){@Override public void onCompleted(GestureDescription x){if(token!=session)return;clearWatch();h.postDelayed(()->screenshot(token,b2->{if(!match(b2,activeSample,wanted)){stop("Paused: active colour did not match "+wanted+". No strokes drawn in the wrong colour.");return;}currentColor=wanted;lastVerified=pos;next(token);},0),650);}@Override public void onCancelled(GestureDescription x){if(token==session)stop("Paused: colour selection cancelled.");}},h);
            if(!ok)stop("Paused: Android rejected the swatch tap.");
        },0);
    }
    private void verifyBrush(int token,String wanted){
        status="Checking active brush "+wanted+" • "+pos+"/"+limit;
        screenshot(token,b->{
            if(!resolveSample(b))return;
            if(!match(b,activeSample,wanted)){stop("Paused: expected "+wanted+"; detected "+(activeSample==null?"unknown":String.format(java.util.Locale.US,"#%06X",b.getPixel(activeSample.x,activeSample.y)&0xffffff))+". Set the requested brush colour; resume the same canvas. No stroke sent.");return;}
            currentColor=wanted;lastVerified=pos;next(token);
        },0);
    }
    private void next(int token){
        if(token!=session||!running)return;if(pos>=limit){if("diagnostic".equals(key)&&Build.VERSION.SDK_INT>=30){status="Checking diagnostic marks…";h.postDelayed(()->screenshot(token,b->{int passed=0;for(List<Geometry.P> path:paths){Geometry.P a=path.get(0),z=path.get(path.size()-1);int hits=0;for(int i=1;i<=9;i++){int x=Math.round(a.x+(z.x-a.x)*i/10f),y=Math.round(a.y+(z.y-a.y)*i/10f);boolean dark=false;for(int dy=-2;dy<=2;dy++)for(int dx=-2;dx<=2;dx++){int xx=x+dx,yy=y+dy;if(xx<0||yy<0||xx>=b.getWidth()||yy>=b.getHeight())continue;int c=b.getPixel(xx,yy);if(Math.max(Color.red(c),Math.max(Color.green(c),Color.blue(c)))<180)dark=true;}if(dark)hits++;}if(hits>=6)passed++;}stop("Diagnostic: "+passed+"/3 visible black lines detected; 3 gestures confirmed. "+(passed==3?"Brush delivery test passed.":"Check brush, canvas and Quick Eyedropper."));},0),650);}else stop("Complete: all "+limit+" planned gestures confirmed (visual check still required).");return;}
        if(!targetActive()){stop("Paused: ibisPaint X is not the same active portrait window. Return to the same canvas, then resume.");return;}
        String wanted=palette.isEmpty()?"#000000":palette.get(colors.get(pos));
        if(!palette.isEmpty()||activeSample!=null){
            if(!wanted.equals(currentColor)){
                if(autoColor){chooseColor(token,wanted);return;}
                if(!currentColor.isEmpty()){stop("Colour change: select "+wanted+" in ibisPaint, then use Resume in SWITZ.");return;}
                verifyBrush(token,wanted);return;
            }
            if(pos-lastVerified>=64){verifyBrush(token,wanted);return;}
        }
        try{Path p=continuous(paths.get(pos));float len=new PathMeasure(p,false).getLength();long ms=Geometry.duration(paths.get(pos),len,speed);
            if(ms>GestureDescription.getMaxGestureDuration()){stop("Paused: one path exceeds the Android gesture duration limit. Generate shorter strokes.");return;}
            GestureDescription gesture=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,ms)).build();status="Drawing • "+pos+"/"+limit+" confirmed ("+Math.round(100.0*pos/limit)+"%)";watch(token,ms);
            boolean ok=dispatchGesture(gesture,new GestureResultCallback(){
                @Override public void onCompleted(GestureDescription g){if(token!=session||!running)return;clearWatch();pos++;rejected=0;checkpoint();h.postDelayed(()->next(token),speed>=2?35:55);}
                @Override public void onCancelled(GestureDescription g){if(token==session)stop("Paused: Android cancelled stroke "+(pos+1)+". Inspect any partial mark before resuming.");}
            },h);
            if(!ok){clearWatch();if(++rejected<=2)h.postDelayed(()->next(token),400);else stop("Paused: Android repeatedly rejected stroke "+(pos+1)+".");}
        }catch(RuntimeException e){stop("Paused: "+e.getMessage());}
    }
}
