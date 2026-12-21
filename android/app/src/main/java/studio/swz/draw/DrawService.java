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
    private int canvasBottom; private boolean detectSample, initialVisualPending;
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
    private boolean isTest(){return "diagnostic".equals(key)||"generated-test".equals(key);}
    private void checkpoint(){if(!key.isEmpty()&&!isTest())getSharedPreferences("drawing-checkpoint",MODE_PRIVATE).edit().putString("key",key).putInt("next",pos).putInt("limit",limit).apply();}
    int savedPosition(String k,int n){android.content.SharedPreferences p=getSharedPreferences("drawing-checkpoint",MODE_PRIVATE);return k.equals(p.getString("key",""))&&n==p.getInt("limit",-1)?Math.max(0,Math.min(n,p.getInt("next",0))):-1;}
    void stop(String reason){if(running)checkpoint();session++;h.removeCallbacksAndMessages(null);running=false;armed=false;activeWindow=-1;watchdog=null;status=reason+(limit>0?" [confirmed "+pos+"/"+limit+"]":"");if(reason.startsWith("Colour change:")||reason.startsWith("Paused: expected")||reason.startsWith("NO VISIBLE")){android.widget.Toast.makeText(this,reason,android.widget.Toast.LENGTH_LONG).show();}}
    void start(List<List<Geometry.P>> p,List<Integer> c,List<String> pal,int count,double pxPerMs,int delay,String k,int from,boolean automatic,Map<String,Point> sw,Point sample,int bottom){
        if(running)stop("Previous job paused.");paths=p;colors=c;palette=pal;limit=Math.min(count,p.size());pos=Math.min(from,limit);speed=pxPerMs;key=k;running=true;armed=true;autoColor=automatic;swatches=sw;activeSample=sample;canvasBottom=bottom;detectSample=sample==null&&!pal.isEmpty();initialVisualPending=Build.VERSION.SDK_INT>=30&&from==0&&!isTest()&&(pal.isEmpty()||"#000000".equals(pal.get(c.get(0))));currentColor="";rejected=0;lastVerified=-1;int token=++session;checkpoint();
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
    private static boolean match(Bitmap b,Point p,String hex){if(p==null||p.x<1||p.y<1||p.x>=b.getWidth()-1||p.y>=b.getHeight()-1)return false;int want=Color.parseColor(hex),ok=0;for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){int v=b.getPixel(p.x+dx,p.y+dy);if(Math.max(Math.abs(Color.red(v)-Color.red(want)),Math.max(Math.abs(Color.green(v)-Color.green(want)),Math.abs(Color.blue(v)-Color.blue(want))))<=toneTolerance(v,want))ok++;}return ok>=7;}
    private static int toneTolerance(int a,int b){
        int ar=Color.red(a),ag=Color.green(a),ab=Color.blue(a),br=Color.red(b),bg=Color.green(b),bb=Color.blue(b);
        int am=Math.max(ar,Math.max(ag,ab)),bm=Math.max(br,Math.max(bg,bb));
        return am<=64 && bm<=64 && am-Math.min(ar,Math.min(ag,ab))<=12 && bm-Math.min(br,Math.min(bg,bb))<=12 ? 28 : 18;
    }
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
    private void chooseColor(int token,String wanted){chooseColor(token,wanted,0);}
    private void chooseColor(int token,String wanted,int attempt){
        status="Selecting "+wanted+" • attempt "+(attempt+1);
        screenshot(token,b->{
            if(!resolveSample(b))return;
            if(match(b,activeSample,wanted)){currentColor=wanted;lastVerified=pos;next(token);return;}
            Point pt=swatches.get(wanted);
            if(!match(b,pt,wanted)){pt=null;for(Point candidate:swatches.values())if(match(b,candidate,wanted)){pt=candidate;break;}}
            if(pt!=null && match(b,pt,wanted)){
                tapColor(token,pt,()->h.postDelayed(()->confirmColor(token,wanted,attempt),650),()->retryColor(token,wanted,attempt));return;
            }
            // Open the calibrated bottom brush square; locate dialog controls by accessibility text.
            tapColor(token,activeSample,()->h.postDelayed(()->openHex(token,wanted,attempt),500),()->retryColor(token,wanted,attempt));
        },0);
    }
    private void retryColor(int token,String wanted,int attempt){
        if(token!=session||!running)return;
        if(attempt>=3){stop("Paused: could not verify "+wanted+" after colour recovery. Inspect palette.");return;}
        h.postDelayed(()->chooseColor(token,wanted,attempt+1),850);
    }
    private void confirmColor(int token,String wanted,int attempt){
        screenshot(token,b->{if(match(b,activeSample,wanted)){currentColor=wanted;lastVerified=pos;next(token);}else retryColor(token,wanted,attempt);},0);
    }
    private void tapColor(int token,Point pt,Runnable done,Runnable failed){
        if(!live(token)||pt==null){stop("Paused: colour control unavailable.");return;}
        Path p=new Path();p.moveTo(pt.x,pt.y);
        GestureDescription g=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,85)).build();
        watch(token,85);
        boolean ok=dispatchGesture(g,new GestureResultCallback(){
            @Override public void onCompleted(GestureDescription x){if(token==session&&running){clearWatch();done.run();}}
            @Override public void onCancelled(GestureDescription x){if(token==session&&running){clearWatch();failed.run();}}
        },h);
        if(!ok){clearWatch();failed.run();}
    }
    private AccessibilityNodeInfo findControl(AccessibilityNodeInfo n,int kind){
        if(n==null)return null;
        String t=n.getText()==null?"":n.getText().toString().trim();
        String d=n.getContentDescription()==null?"":n.getContentDescription().toString().trim();
        boolean hit=kind==0?(t.matches("#[0-9a-fA-F]{6}")||d.matches("#[0-9a-fA-F]{6}")||t.equalsIgnoreCase("Color Code")||d.equalsIgnoreCase("Color Code")):kind==1?n.isEditable():t.equalsIgnoreCase("OK")||d.equalsIgnoreCase("OK");
        if(hit&&n.isVisibleToUser())return AccessibilityNodeInfo.obtain(n);
        for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo c=n.getChild(i);if(c==null)continue;try{AccessibilityNodeInfo r=findControl(c,kind);if(r!=null)return r;}finally{c.recycle();}}
        return null;
    }
    private AccessibilityNodeInfo control(int kind){
        AccessibilityNodeInfo root=getRootInActiveWindow();if(root==null)return null;
        try{if(!TARGET.contentEquals(root.getPackageName()==null?"":root.getPackageName()))return null;return findControl(root,kind);}finally{root.recycle();}
    }
    private boolean clickControl(AccessibilityNodeInfo n){
        AccessibilityNodeInfo p=AccessibilityNodeInfo.obtain(n);
        try{while(p!=null){if(p.isClickable()&&p.performAction(AccessibilityNodeInfo.ACTION_CLICK))return true;AccessibilityNodeInfo q=p.getParent();p.recycle();p=q;}return false;}finally{if(p!=null)p.recycle();}
    }
    private void openHex(int token,String wanted,int attempt){
        if(token!=session||!running)return;
        AccessibilityNodeInfo n=control(0);
        if(n==null){stop("Paused: HEX control not exposed by ibisPaint accessibility. Manual colour selection required.");return;}
        boolean ok;try{ok=clickControl(n);}finally{n.recycle();}
        if(!ok){stop("Paused: HEX control could not be opened.");return;}
        h.postDelayed(()->enterHex(token,wanted,attempt),550);
    }
    private void enterHex(int token,String wanted,int attempt){
        if(token!=session||!running)return;
        AccessibilityNodeInfo n=control(1);
        if(n==null){stop("Paused: HEX input not exposed.");return;}
        boolean ok;try{android.os.Bundle args=new android.os.Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,wanted.substring(1));ok=n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);}finally{n.recycle();}
        if(!ok){stop("Paused: HEX text entry failed.");return;}
        h.postDelayed(()->{
            if(token!=session||!running)return;
            AccessibilityNodeInfo button=control(2);if(button==null){stop("Paused: HEX OK button unavailable.");return;}
            boolean clicked;try{clicked=clickControl(button);}finally{button.recycle();}
            if(!clicked){stop("Paused: HEX confirmation failed.");return;}
            h.postDelayed(()->{
                if(token!=session||!running)return;
                // Return to original drawing window before sending any strokes.
                if(!targetActive()){stop("Paused: return to the original canvas.");return;}
                tapColor(token,activeSample,()->h.postDelayed(()->confirmColor(token,wanted,attempt),700),()->stop("Paused: palette close failed."));
            },600);
        },300);
    }
    private void verifyBrush(int token,String wanted){
        status="Checking active brush "+wanted+" • "+pos+"/"+limit;
        screenshot(token,b->{
            if(!resolveSample(b))return;
            if(!match(b,activeSample,wanted)){if(autoColor){chooseColor(token,wanted);return;}stop("Paused: expected "+wanted+"; detected "+(activeSample==null?"unknown":String.format(java.util.Locale.US,"#%06X",b.getPixel(activeSample.x,activeSample.y)&0xffffff))+". Set the requested brush colour; resume the same canvas. No stroke sent.");return;}
            currentColor=wanted;lastVerified=pos;next(token);
        },0);
    }
    private boolean visibleBlack(Bitmap b,List<Geometry.P> path){
        PathMeasure measure=new PathMeasure(continuous(path),false);float len=measure.getLength();float[] xy=new float[2];int hits=0;
        for(int i=1;i<=9;i++){
            if(!measure.getPosTan(len*i/10f,xy,null))continue;
            int x=Math.round(xy[0]),y=Math.round(xy[1]);boolean dark=false;
            for(int dy=-3;dy<=3;dy++)for(int dx=-3;dx<=3;dx++){
                int xx=x+dx,yy=y+dy;if(xx<0||yy<0||xx>=b.getWidth()||yy>=b.getHeight())continue;
                int c=b.getPixel(xx,yy);if(Math.max(Color.red(c),Math.max(Color.green(c),Color.blue(c)))<180)dark=true;
            }
            if(dark)hits++;
        }
        return hits>=3;
    }
    private void next(int token){
        if(token!=session||!running)return;
        if(initialVisualPending&&pos>0&&(pos>=Math.min(10,limit)||(!palette.isEmpty()&&pos<limit&&!palette.get(colors.get(pos)).equals(palette.get(colors.get(0)))))){
            initialVisualPending=false;
            List<List<Geometry.P>> check=new ArrayList<>();for(int i=0;i<pos;i++)if(Geometry.length(paths.get(i))>=8)check.add(paths.get(i));
            if(!check.isEmpty()){
                status="Checking first visible artwork strokes…";
                h.postDelayed(()->screenshot(token,b->{int hits=0;for(List<Geometry.P> q:check)if(visibleBlack(b,q))hits++;
                    if(hits==0){stop("NO VISIBLE ARTWORK MARKS: Android confirmed gestures but no dark marks were detected. Inspect brush and canvas; start again on a blank canvas, not Resume.");return;}
                    next(token);
                },0),650);return;
            }
        }
        if(pos>=limit){
            if(isTest()&&Build.VERSION.SDK_INT>=30){status="Checking visible test marks…";h.postDelayed(()->screenshot(token,b->{int checked=0,passed=0;for(List<Geometry.P> path:paths){if(Geometry.length(path)<2)continue;checked++;if(visibleBlack(b,path))passed++;}stop("Test: "+passed+"/"+checked+" paths with visible dark marks; "+limit+" gestures confirmed. "+(checked==0?"Only tiny marks; inspect canvas manually.":passed==0?"NO VISIBLE MARKS: check brush and canvas before full drawing.":"Inspect the actual canvas before full drawing."));},0),650);}
            else stop("Complete: all "+limit+" planned gestures confirmed (visual check still required).");return;}

        if(!targetActive()){stop("Paused: ibisPaint X is not the same active portrait window. Return to the same canvas, then resume.");return;}
        String wanted=palette.isEmpty()?"#000000":palette.get(colors.get(pos));
        if(!palette.isEmpty()||activeSample!=null){
            if(!wanted.equals(currentColor)){
                if(autoColor){chooseColor(token,wanted);return;}
                verifyBrush(token,wanted);return;
            }
            if(pos-lastVerified>=64){verifyBrush(token,wanted);return;}
        }
        try{List<Geometry.P> current=paths.get(pos);Path p=continuous(current);float len=new PathMeasure(p,false).getLength();
            // A zero-length source mark is a tap, not a collapsed swipe.
            if(len<.15f){p=new Path();p.moveTo(current.get(0).x,current.get(0).y);}
            long ms=Geometry.duration(current,len,speed);
            if(ms>GestureDescription.getMaxGestureDuration()){stop("Paused: one path exceeds the Android gesture duration limit. Generate shorter strokes.");return;}
            GestureDescription gesture=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,ms)).build();status="Drawing • "+pos+"/"+limit+" confirmed ("+Math.round(100.0*pos/limit)+"%)";watch(token,ms);
            boolean ok=dispatchGesture(gesture,new GestureResultCallback(){
                @Override public void onCompleted(GestureDescription g){if(token!=session||!running)return;clearWatch();pos++;rejected=0;checkpoint();h.postDelayed(()->next(token),speed>=2?65:95);}
                @Override public void onCancelled(GestureDescription g){if(token==session)stop("Paused: Android cancelled stroke "+(pos+1)+". Inspect any partial mark before resuming.");}
            },h);
            if(!ok){clearWatch();if(++rejected<=2)h.postDelayed(()->next(token),400);else stop("Paused: Android repeatedly rejected stroke "+(pos+1)+".");}
        }catch(RuntimeException e){stop("Paused: "+e.getMessage());}
    }
}
