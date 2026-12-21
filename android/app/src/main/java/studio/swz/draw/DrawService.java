package studio.swz.draw;
import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.content.res.Configuration;
import java.util.List;

public class DrawService extends AccessibilityService {
    static final String TARGET="jp.ne.ibis.ibispaintx.app";
    static DrawService instance;
    static String status="Enable the SWZ accessibility service to start.";
    private final Handler h=new Handler(Looper.getMainLooper());
    private List<List<Geometry.P>> paths;
    private int pos,limit,session,activeWindow=-1; private double speed; private boolean running,armed;
    @Override protected void onServiceConnected(){super.onServiceConnected();instance=this;status="Service ready. No drawing active.";}
    private boolean targetActive(){
        if(getResources().getConfiguration().orientation!=Configuration.ORIENTATION_PORTRAIT)return false;
        AccessibilityNodeInfo node=getRootInActiveWindow();if(node==null)return false;
        try{if(!TARGET.contentEquals(node.getPackageName()==null?"":node.getPackageName()))return false;return activeWindow<0||activeWindow==node.getWindowId();}finally{node.recycle();}
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent e){if(running&&!armed&&!targetActive())stop("Stopped: left ibisPaint X. A dispatched stroke may finish.");}
    @Override public void onInterrupt(){stop("Stopped: service interrupted.");}
    @Override public void onDestroy(){stop("Service disabled.");if(instance==this)instance=null;super.onDestroy();}
    void stop(String reason){session++;h.removeCallbacksAndMessages(null);running=false;armed=false;paths=null;activeWindow=-1;status=reason;}
    void start(List<List<Geometry.P>> p,int count,double pxPerMs,int delay){
        if(running)stop("Previous job stopped.");paths=p;pos=0;limit=Math.min(count,p.size());speed=pxPerMs;running=true;armed=true;int token=++session;
        status="Armed: open your blank ibisPaint canvas. Starts after "+delay+" seconds.";
        h.postDelayed(()->{if(token!=session)return;armed=false;if(!targetActive()){stop("ibisPaint X not active at countdown end.");return;}AccessibilityNodeInfo node=getRootInActiveWindow();if(node==null){stop("No drawing window.");return;}try{activeWindow=node.getWindowId();}finally{node.recycle();}next(token);},delay*1000L);
    }
    private Path continuous(List<Geometry.P> p){
        Path a=new Path();Geometry.P first=p.get(0);a.moveTo(first.x,first.y);
        // Round only shallow turns, within adjacent segments. Keep sharp corners and endpoints.
        for(int i=1;i<p.size()-1;i++){
            Geometry.P u=p.get(i-1),v=p.get(i),w=p.get(i+1);double d1=Geometry.distance(u,v),d2=Geometry.distance(v,w);
            double dot=d1*d2==0?-1:((v.x-u.x)*(w.x-v.x)+(v.y-u.y)*(w.y-v.y))/(d1*d2);
            if(dot>.65 && d1>.1 && d2>.1){double r=Math.min(1.2,Math.min(d1,d2)*.23);float ax=(float)(v.x+(u.x-v.x)*r/d1),ay=(float)(v.y+(u.y-v.y)*r/d1),bx=(float)(v.x+(w.x-v.x)*r/d2),by=(float)(v.y+(w.y-v.y)*r/d2);a.lineTo(ax,ay);a.quadTo(v.x,v.y,bx,by);}else a.lineTo(v.x,v.y);
        }
        Geometry.P last=p.get(p.size()-1);a.lineTo(last.x,last.y);return a;
    }
    private void next(int token){
        if(token!=session||!running)return;if(pos>=limit){stop("Complete: "+pos+" continuous strokes.");return;}
        if(!targetActive()){stop("Stopped: ibisPaint X is not the active portrait window.");return;}
        try{Path p=continuous(paths.get(pos));float len=new PathMeasure(p,false).getLength();long ms=Geometry.duration(paths.get(pos),len,speed);
            GestureDescription gesture=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(p,0,ms)).build();
            status="Drawing "+(pos+1)+" / "+limit;
            boolean ok=dispatchGesture(gesture,new GestureResultCallback(){
                @Override public void onCompleted(GestureDescription g){if(token!=session||!running)return;pos++;h.postDelayed(()->next(token),20);}
                @Override public void onCancelled(GestureDescription g){if(token==session)stop("Stopped: Android cancelled a gesture at stroke "+(pos+1)+".");}
            },h);
            if(!ok)stop("Android rejected a gesture. Check accessibility permission.");
        }catch(RuntimeException e){stop("Drawing error: "+e.getMessage());}
    }
}
