package studio.swz.draw;
import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.graphics.Point;
import android.widget.*;
import android.view.View;
import android.view.WindowManager;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class MainActivity extends Activity {
    private Geometry.Job job; private TextView state,info; private EditText box; private Spinner speed; private final Handler ui=new Handler();
    private final Runnable refresh=new Runnable(){public void run(){if(state!=null)state.setText(DrawService.status);ui.postDelayed(this,500);}};
    private LinearLayout col;
    private void text(String s){TextView t=new TextView(this);t.setText(s);t.setTextSize(15);t.setPadding(0,10,0,10);col.addView(t);}
    private void button(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);b.setOnClickListener(v->r.run());col.addView(b);}
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        ScrollView sc=new ScrollView(this);col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);int p=(int)(18*getResources().getDisplayMetrics().density);col.setPadding(p,p,p,p);sc.addView(col);setContentView(sc);
        TextView title=new TextView(this);title.setText("SWZ / NATIVE DRAW 3.0");title.setTextSize(25);col.addView(title);
        text("Continuous strokes • experimental\nUse only your own blank ibisPaint X canvas. This app reads only a chosen JSON job. No Internet permission. Accessibility can control your screen; enable only during your drawing session.");
        button("1. Enable drawing accessibility service",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        button("2. Select SWZ_Pro_Drawing.json",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,11);});
        info=new TextView(this);info.setText("No job loaded.");col.addView(info);
        text("3. Visible canvas bounds (left top right bottom, screen pixels). Measure the blank canvas, not the document resolution. The old box is only a starting estimate; verify it.");
        box=new EditText(this);box.setSingleLine(true);box.setText("120 420 960 1820");col.addView(box);
        text("4. Brush speed. Fast may lose detail if ibisPaint cannot sample the curve.");
        speed=new Spinner(this);ArrayAdapter<String> ad=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Precision • 0.9 px/ms","Fast • 2.2 px/ms","Turbo • 4.0 px/ms"});speed.setAdapter(ad);speed.setSelection(1);col.addView(speed);
        button("Test 10 continuous paths",()->prepare(10));button("Start full drawing",()->prepare(Integer.MAX_VALUE));button("Stop pending drawing",()->{if(DrawService.instance!=null)DrawService.instance.stop("Stopped by user.");});
        text("After confirming, switch to ibisPaint X within 15 seconds. Keep the same blank canvas and selected black hard brush. Do not touch, zoom, or move it. Leave ibisPaint to stop new strokes. Turn off accessibility when done.");
        state=new TextView(this);state.setText(DrawService.status);col.addView(state);
    }
    @Override protected void onResume(){super.onResume();ui.removeCallbacks(refresh);ui.post(refresh);}
    @Override protected void onPause(){ui.removeCallbacks(refresh);super.onPause();}
    @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r!=11||c!=RESULT_OK||d==null||d.getData()==null)return;job=null;info.setText("Reading job…");Uri uri=d.getData();new Thread(()->{try{Geometry.Job j=read(uri);runOnUiThread(()->{job=j;info.setText(j.paths.size()+" original paths • "+j.w+" × "+j.h);});}catch(Exception e){runOnUiThread(()->info.setText("Invalid job: "+e.getMessage()));}}).start();}
    private Geometry.Job read(Uri uri)throws Exception{
        byte[] data;try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException("Cannot open file");byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>20_000_000)throw new IOException("File too large");out.write(b,0,n);}data=out.toByteArray();}
        JSONObject j=new JSONObject(new String(data,StandardCharsets.UTF_8));int w=j.getInt("width"),h=j.getInt("height");if(j.getInt("version")!=1||w<3||w>4096||h<3||h>4096)throw new IOException("Unsupported job dimensions/version");JSONArray arr=j.getJSONArray("paths");if(arr.length()==0||arr.length()>50000)throw new IOException("Invalid path count");List<List<Geometry.P>> paths=new ArrayList<>();int total=0;
        for(int i=0;i<arr.length();i++){JSONArray a=arr.getJSONArray(i);if(a.length()<2||(total+=a.length()-1)>50000)throw new IOException("Too many segments or empty path");List<Geometry.P> p=new ArrayList<>();for(int k=0;k<a.length();k++){JSONArray q=a.getJSONArray(k);if(q.length()!=2)throw new IOException("Invalid point");double x=q.getDouble(0),y=q.getDouble(1);if(!Double.isFinite(x)||!Double.isFinite(y)||x<0||x>=w||y<0||y>=h)throw new IOException("Point outside drawing");p.add(new Geometry.P((float)x,(float)y));}paths.add(p);}return new Geometry.Job(w,h,paths);
    }
    private void prepare(int count){
        try{if(job==null)throw new IllegalStateException("Select a drawing job first.");if(DrawService.instance==null)throw new IllegalStateException("Enable SWZ accessibility service first.");String[] s=box.getText().toString().trim().split("\\s+");if(s.length!=4)throw new IllegalArgumentException("Enter four canvas coordinates.");Geometry.Box b=new Geometry.Box(Integer.parseInt(s[0]),Integer.parseInt(s[1]),Integer.parseInt(s[2]),Integer.parseInt(s[3]));Point screen=new Point();getWindowManager().getDefaultDisplay().getRealSize(screen);if(b.l<0||b.t<0||b.r>=screen.x||b.b>=screen.y||b.r<=b.l||b.b<=b.t)throw new IllegalArgumentException("Canvas bounds outside portrait screen "+screen.x+" × "+screen.y);List<List<Geometry.P>> paths=Geometry.optimize(Geometry.fit(job,b));if(paths.isEmpty())throw new IllegalArgumentException("No drawable paths");int n=Math.min(count,paths.size());double v=new double[]{.9,2.2,4.0}[speed.getSelectedItemPosition()];
            new AlertDialog.Builder(this).setTitle("Confirm drawing").setMessage("Draw "+n+" continuous paths only in ibisPaint X? Confirm blank canvas, black brush and measured bounds. Start after 15 seconds.").setNegativeButton("Cancel",null).setPositiveButton("Arm drawing",(dialog,which)->{if(DrawService.instance!=null)DrawService.instance.start(paths,n,v,15);}).show();
        }catch(Exception e){new AlertDialog.Builder(this).setMessage(e.getMessage()).setPositiveButton("OK",null).show();}
    }
}
