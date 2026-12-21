package studio.swz.draw;
import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.graphics.Point;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.content.res.ColorStateList;
import android.widget.*;
import android.view.View;
import android.view.WindowManager;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class IbisActivity extends Activity {
    private Geometry.Job job; private TextView state,info,topState; private EditText box, document, swatchInput, activeInput; private CheckBox autoSwatch; private Spinner speed; private final Handler ui=new Handler();
    private final Runnable refresh=new Runnable(){public void run(){if(state!=null)state.setText(DrawService.status);if(topState!=null)topState.setText(DrawService.status);ui.postDelayed(this,500);}};
    private LinearLayout col; private LinearLayout palettePanel;
    private static final int BG=0xff101113, PANEL=0xff24262a, ACCENT=0xffd5f4a4, TEXT=0xfff3f1eb, MUTED=0xffa9abb2;
    private GradientDrawable surface(int color){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(12*getResources().getDisplayMetrics().density);return d;}
    private void text(String s){TextView t=new TextView(this);t.setText(s);t.setTextSize(14);t.setTextColor(MUTED);t.setPadding(0,10,0,10);col.addView(t);}
    private void button(String s,Runnable r){Button b=new Button(this);b.setText(s);b.setAllCaps(false);boolean primary=s.startsWith("Start full")||s.startsWith("Test 10");b.setTextColor(primary?BG:TEXT);b.setBackground(surface(primary?ACCENT:PANEL));b.setPadding(16,12,16,12);b.setOnClickListener(v->r.run());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,8,0,8);col.addView(b,lp);}
    @Override public void onCreate(Bundle savedState){super.onCreate(savedState);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        ScrollView sc=new ScrollView(this);sc.setBackgroundColor(BG);col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);int p=(int)(18*getResources().getDisplayMetrics().density);col.setPadding(p,p,p,p);sc.addView(col);setContentView(sc);
        TextView title=new TextView(this);title.setText("SWITZ / IBIS STUDIO");title.setTextSize(25);title.setTextColor(ACCENT);title.setTypeface(null,android.graphics.Typeface.BOLD);col.addView(title);topState=new TextView(this);topState.setText(DrawService.status);topState.setTextColor(ACCENT);topState.setPadding(0,12,0,12);col.addView(topState);
        text("Continuous strokes • experimental\nUse only your own blank ibisPaint X canvas. This mode supports calibrated black strokes or grouped palette strokes from a chosen or transferred job. Accessibility can control your screen; enable only during your drawing session.");
        button("1. Enable drawing accessibility service",()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        button("2. Select SWZ_Pro_Drawing.json",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,11);});
        info=new TextView(this);info.setText("No job loaded.");info.setTextColor(ACCENT);col.addView(info);
        text("3. Visible canvas bounds (left top right bottom, screen pixels). Measure the blank canvas, not the document resolution. The initial box is a Realme 6 estimate, not measured on your current screen. Verify the full canvas first.");
        box=new EditText(this);box.setSingleLine(true);box.setTextColor(TEXT);box.setBackgroundTintList(ColorStateList.valueOf(ACCENT));box.setText("0 650 1079 1729");col.addView(box);
        text("4. Document size (pixels) — enter width height of the entire visible canvas. SWITZ computes the matching brush size. Use a hard round brush, 100% opacity, low stabilization.");
        document=new EditText(this);document.setSingleLine(true);document.setTextColor(TEXT);document.setText("2048 2048");col.addView(document);
        button("Calculate matching brush size",()->{try{Geometry.Box b=readBox();if(job==null)throw new IllegalStateException("Load a drawing job first");new AlertDialog.Builder(this).setTitle("Brush calibration").setMessage(brushAdvice(b)).setPositiveButton("OK",null).show();}catch(Exception ex){new AlertDialog.Builder(this).setMessage(ex.getMessage()).setPositiveButton("OK",null).show();}});
        text("5. Brush speed. Detail-safe Turbo slows down curves and tiny strokes; straight segments use higher speed.");
        speed=new Spinner(this);ArrayAdapter<String> ad=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Precision • detail first","Fast • adaptive","Turbo • detail-safe"});speed.setAdapter(ad);speed.setSelection(1);col.addView(speed);
        LinearLayout mainCol=col; palettePanel=new LinearLayout(this);palettePanel.setOrientation(LinearLayout.VERTICAL);mainCol.addView(palettePanel);col=palettePanel;
        text("6. Colour control (palette jobs only). Manual mode detects the colour indicator automatically where supported and verifies before each resumed pass; it pauses at colour changes and shows the next hex value. Experimental auto mode requires an already visible, configured ibisPaint palette and active colour sample. It verifies pixels before and after a swatch tap; no matching sample means stop.");
        autoSwatch=new CheckBox(this);autoSwatch.setText("Auto select verified visible swatches (Android 11+)");autoSwatch.setTextColor(TEXT);col.addView(autoSwatch);
        text("Swatch calibration: one line per colour, e.g. #112233 800 200 (actual screen coordinates, outside canvas). Set only visible swatches; not colour dialog buttons.");
        swatchInput=new EditText(this);swatchInput.setTextColor(TEXT);swatchInput.setHint("#RRGGBB X Y");swatchInput.setMinLines(3);col.addView(swatchInput);
        text("Active brush colour sample (X Y, outside canvas): centre of the solid current brush colour indicator. Optional override. Leave empty for automatic sample detection on supported portrait layouts.");
        activeInput=new EditText(this);activeInput.setTextColor(TEXT);activeInput.setSingleLine(true);activeInput.setHint("X Y");col.addView(activeInput);col=mainCol;palettePanel.setVisibility(View.GONE);
        button("Diagnostic: test black brush",()->diagnostic());
        button("Test 10 generated paths (black)",()->prepare(10,false));button("Start full drawing",()->prepare(Integer.MAX_VALUE,false));button("Resume full drawing",()->prepare(Integer.MAX_VALUE,true));button("Stop pending drawing",()->{if(DrawService.instance!=null)DrawService.instance.stop("Stopped by user.");});
        text("Prepare a blank canvas in ibisPaint X before starting. Both drawing buttons automatically reopen ibisPaint X after confirmation; drawing starts after 8 seconds only if it is active. Keep the same canvas and a calibrated hard brush. For manual palette mode, select the requested hex before confirming. Do not touch, zoom, or move it. Leave ibisPaint to stop new strokes. Turn off accessibility when done.");
        state=new TextView(this);state.setText(DrawService.status);state.setTextColor(ACCENT);col.addView(state);
        if(getIntent().getBooleanExtra("transferred",false)){Uri uri=Uri.fromFile(new File(getFilesDir(),"studio-job.json"));info.setText("Reading transferred job…");new Thread(()->{try{Geometry.Job j=read(uri);runOnUiThread(()->{loadJob(j);});}catch(Exception e){runOnUiThread(()->info.setText("Invalid transferred job: "+e.getMessage()));}}).start();}
    }
    @Override protected void onResume(){super.onResume();ui.removeCallbacks(refresh);ui.post(refresh);}
    @Override protected void onPause(){ui.removeCallbacks(refresh);super.onPause();}
    @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r!=11||c!=RESULT_OK||d==null||d.getData()==null)return;job=null;info.setText("Reading job…");Uri uri=d.getData();new Thread(()->{try{Geometry.Job j=read(uri);runOnUiThread(()->{loadJob(j);});}catch(Exception e){runOnUiThread(()->info.setText("Invalid job: "+e.getMessage()));}}).start();}
    private Geometry.Job read(Uri uri)throws Exception{
        byte[] data;try(InputStream in=getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){if(in==null)throw new IOException("Cannot open file");byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>20_000_000)throw new IOException("File too large");out.write(b,0,n);}data=out.toByteArray();}
        JSONObject j=new JSONObject(new String(data,StandardCharsets.UTF_8));int w=j.getInt("width"),h=j.getInt("height");int ver=j.getInt("version");if((ver!=1&&ver!=2)||w<3||w>4096||h<3||h>4096)throw new IOException("Unsupported job dimensions/version");JSONArray arr=j.getJSONArray("paths");if(arr.length()==0||arr.length()>120000)throw new IOException("Invalid path count");List<List<Geometry.P>> paths=new ArrayList<>();int total=0;
        for(int i=0;i<arr.length();i++){JSONArray a=arr.getJSONArray(i);if(a.length()<2||(total+=a.length()-1)>120000)throw new IOException("Too many segments or empty path");List<Geometry.P> p=new ArrayList<>();for(int k=0;k<a.length();k++){JSONArray q=a.getJSONArray(k);if(q.length()!=2)throw new IOException("Invalid point");double x=q.getDouble(0),y=q.getDouble(1);if(!Double.isFinite(x)||!Double.isFinite(y)||x<0||x>=w||y<0||y>=h)throw new IOException("Point outside drawing");p.add(new Geometry.P((float)x,(float)y));}paths.add(p);}double width=j.optDouble("strokeWidth",1.2);if(!Double.isFinite(width)||width<.4||width>24)throw new IOException("Invalid stroke width");List<String> pal=new ArrayList<>();List<Integer> colors=new ArrayList<>();if(ver==2){JSONArray a=j.getJSONArray("palette"),c=j.getJSONArray("colors");if(a.length()<1||a.length()>16||c.length()!=paths.size())throw new IOException("Invalid palette metadata");for(int i=0;i<a.length();i++){String hex=a.getString(i).toUpperCase(Locale.ROOT);if(!hex.matches("#[0-9A-F]{6}"))throw new IOException("Invalid hex colour");pal.add(hex);}for(int i=0;i<c.length();i++){int n=c.getInt(i);if(n<0||n>=pal.size())throw new IOException("Invalid colour index");colors.add(n);}}return new Geometry.Job(w,h,paths,colors,pal,width);
    }
    private void loadJob(Geometry.Job j){job=j;info.setText(jobInfo(j));boolean has=!j.palette.isEmpty();palettePanel.setVisibility(has?View.VISIBLE:View.GONE);if(!has){activeInput.setText("");swatchInput.setText("");autoSwatch.setChecked(false);}}
    private void diagnostic(){
        try{Geometry.Box b=innerBox(readBox());DrawService ds=DrawService.instance;if(ds==null)throw new IllegalStateException("Enable SWITZ accessibility service first.");Intent launch=getPackageManager().getLaunchIntentForPackage(DrawService.TARGET);if(launch==null)throw new IllegalStateException("ibisPaint X not installed");List<List<Geometry.P>> p=new ArrayList<>();float x=b.l+(b.r-b.l)*.25f, end=b.l+(b.r-b.l)*.75f;for(int i=0;i<3;i++){float y=b.t+(b.b-b.t)*(.35f+i*.12f);p.add(Arrays.asList(new Geometry.P(x,y),new Geometry.P(end,y)));}new AlertDialog.Builder(this).setTitle("Black brush diagnostic").setMessage("Use a separate blank canvas, black hard brush, opacity 100%, Quick Eyedropper off. This draws three horizontal test lines, without colour verification. It checks visible marks on Android 11+ and preserves the full drawing checkpoint. Continue?").setNegativeButton("Cancel",null).setPositiveButton("Test",(dialog,which)->{try{startActivity(launch);ds.start(p,Collections.emptyList(),Collections.emptyList(),3,.9,8,"diagnostic",0,false,Collections.emptyMap(),null,b.b);}catch(RuntimeException ex){ds.stop("Diagnostic failed: "+ex.getMessage());}}).show();}catch(Exception e){new AlertDialog.Builder(this).setMessage(e.getMessage()).setPositiveButton("OK",null).show();}
    }
    private void testGenerated(List<List<Geometry.P>> paths,Geometry.Box b,String brush){
        List<List<Geometry.P>> test=Geometry.testPaths(paths,10);
        if(test.isEmpty())throw new IllegalArgumentException("No generated paths to test");
        Intent launch=getPackageManager().getLaunchIntentForPackage(DrawService.TARGET);
        if(launch==null)throw new IllegalStateException("ibisPaint X not installed");
        new AlertDialog.Builder(this).setTitle("Generated geometry test")
            .setMessage("Test "+test.size()+" real mapped artwork paths with BLACK, regardless of palette. Use a separate blank canvas, 100% opacity, Quick Eyedropper off. "+brush+" This is not a colour preview. Your full drawing checkpoint is preserved.")
            .setNegativeButton("Cancel",null).setPositiveButton("Open & test",(dialog,which)->{
                DrawService ds=DrawService.instance;if(ds==null){state.setText("Enable drawing service first.");return;}
                try{startActivity(launch);ds.start(test,Collections.emptyList(),Collections.emptyList(),test.size(),.9,8,"generated-test",0,false,Collections.emptyMap(),null,b.b);}catch(RuntimeException ex){ds.stop("Generated path test failed: "+ex.getMessage());}
            }).show();
    }
    private static String jobInfo(Geometry.Job j){return j.paths.size()+" original paths • "+j.w+" × "+j.h+(j.palette.isEmpty()?" • Black ink":" • First brush: "+j.palette.get(j.colors.get(0))+" • Palette: "+String.join(" ",j.palette));}
    private Point screenSize(){Point screen=new Point();getWindowManager().getDefaultDisplay().getRealSize(screen);return screen;}
    private Geometry.Box readBox(){String[] s=box.getText().toString().trim().split("\\s+");if(s.length!=4)throw new IllegalArgumentException("Enter four canvas coordinates.");Geometry.Box b=new Geometry.Box(Integer.parseInt(s[0]),Integer.parseInt(s[1]),Integer.parseInt(s[2]),Integer.parseInt(s[3]));Point screen=screenSize();if(b.l<0||b.t<0||b.r>=screen.x||b.b>=screen.y||b.r<=b.l||b.b<=b.t)throw new IllegalArgumentException("Canvas bounds outside portrait screen "+screen.x+" × "+screen.y);return b;}
    private Geometry.Box innerBox(Geometry.Box b){int pad=Math.max(4,Math.round(Math.min(b.r-b.l,b.b-b.t)*.008f));if(b.r-b.l<=2*pad||b.b-b.t<=2*pad)throw new IllegalArgumentException("Canvas too small");return new Geometry.Box(b.l+pad,b.t+pad,b.r-pad,b.b-pad);}
    private String brushAdvice(Geometry.Box b){String[] d=document.getText().toString().trim().split("\\s+");if(d.length!=2)throw new IllegalArgumentException("Enter document width height");int dw=Integer.parseInt(d[0]),dh=Integer.parseInt(d[1]);if(dw<1||dh<1||dw>20000||dh>20000)throw new IllegalArgumentException("Invalid document size");Geometry.Box in=innerBox(b);double sx=(b.r-b.l)/(double)dw,sy=(b.b-b.t)/(double)dh,scale=Math.min((in.r-in.l)/(double)job.w,(in.b-in.t)/(double)job.h);if(Math.abs(sx-sy)/Math.max(sx,sy)>.05)throw new IllegalArgumentException("Canvas box aspect ratio does not match document. Measure the entire visible unzoomed canvas (not a larger rectangle around it). A 2048 × 2048 canvas needs a square box.");double px=job.strokeWidth*scale/((sx+sy)/2);return String.format(Locale.US,"Set ibisPaint hard round brush to %.1f px, opacity 100%%. Match the full visible canvas bounds and do not zoom, pan or rotate.",px);}
    private Point calibrationPoint(String x,String y,Geometry.Box b){Point p=new Point(Integer.parseInt(x),Integer.parseInt(y)),s=screenSize();if(p.x<2||p.y<2||p.x>=s.x-2||p.y>=s.y-2||p.x>=b.l&&p.x<=b.r&&p.y>=b.t&&p.y<=b.b)throw new IllegalArgumentException("Swatches and active colour sample must be on screen and outside the drawing canvas.");return p;}
    private String planKey(Geometry.Box b)throws Exception{java.security.MessageDigest d=java.security.MessageDigest.getInstance("SHA-256");String prefix=job.w+":"+job.h+":"+job.strokeWidth+":"+b.l+":"+b.t+":"+b.r+":"+b.b+":"+document.getText()+":"+job.palette+":"+job.colors;d.update(prefix.getBytes(StandardCharsets.UTF_8));for(List<Geometry.P> p:job.paths){d.update((byte)0xff);for(Geometry.P q:p){d.update(java.nio.ByteBuffer.allocate(8).putFloat(q.x).putFloat(q.y).array());}}return android.util.Base64.encodeToString(d.digest(),android.util.Base64.NO_WRAP);}
    private void prepare(int count,boolean resume){
        try{if(job==null)throw new IllegalStateException("Select a drawing job first.");DrawService service=DrawService.instance;if(service==null)throw new IllegalStateException("Enable SWITZ accessibility service first.");Geometry.Box b=readBox(),in=innerBox(b);String brush=brushAdvice(b);
            List<List<Geometry.P>> paths=new ArrayList<>();List<Integer> colors=new ArrayList<>();
            for(int i=0;i<job.paths.size();i++){paths.add(Geometry.mappedPath(job,job.paths.get(i),in));if(!job.palette.isEmpty())colors.add(job.colors.get(i));}
            if(count==10&&!resume){testGenerated(paths,b,brush);return;}
            int n=Math.min(count,paths.size());if(n<1)throw new IllegalArgumentException("No drawable paths");double v=new double[]{.9,1.8,2.6}[speed.getSelectedItemPosition()];String key=planKey(b);int from=resume?service.savedPosition(key,n):0;if(resume&&(from<0||from>=n))throw new IllegalStateException(from>=n?"All planned gestures were confirmed. Start a new drawing if required.":"No matching unfinished checkpoint. Load the same job, canvas box and document size.");
            boolean automatic=autoSwatch.isChecked()&&!job.palette.isEmpty();Map<String,Point> swatches=new HashMap<>();Point sample=null;
            if(automatic){if(android.os.Build.VERSION.SDK_INT<30)throw new IllegalArgumentException("Verified swatches require Android 11+");for(String line:swatchInput.getText().toString().trim().split("\\r?\\n")){if(line.trim().isEmpty())continue;String[] x=line.trim().split("\\s+");if(x.length!=3||!x[0].matches("#[0-9a-fA-F]{6}"))throw new IllegalArgumentException("Each swatch must be #RRGGBB X Y");swatches.put(x[0].toUpperCase(Locale.ROOT),calibrationPoint(x[1],x[2],b));}}
            String activeText=activeInput.getText().toString().trim();
            if(!job.palette.isEmpty()){
                if(android.os.Build.VERSION.SDK_INT<30)throw new IllegalArgumentException("Colour verification requires Android 11+. Use black ink mode on older devices.");
                if(!activeText.isEmpty()){String[] a=activeText.split("\\s+");if(a.length!=2)throw new IllegalArgumentException("Optional sample override must be two numbers, or leave it blank.");sample=calibrationPoint(a[0],a[1],b);}
            }
            final Point active=sample;final List<String> palette=job.palette;String colour=palette.isEmpty()?"Use black on a white canvas; turn off Quick Eyedropper.":automatic?"Automatic swatches will be checked on-device before selection.":"Select "+palette.get(colors.get(from))+" in ibisPaint before confirming. Manual mode verifies the selected colour and pauses when the colour changes.";
            Intent launch=getPackageManager().getLaunchIntentForPackage(DrawService.TARGET);if(launch==null)throw new IllegalStateException("ibisPaint X not installed or cannot be opened.");
            new AlertDialog.Builder(this).setTitle(resume?"Resume same canvas":"Open ibisPaint X & draw").setMessage("Confirmed progress: "+from+" / "+n+". "+brush+" "+colour+" "+(resume?"Resume only on the SAME untouched partial canvas; a cancelled stroke may be repeated. ":"Confirm a blank intended canvas. A new test/full run replaces the previous checkpoint. ")+"ibisPaint X opens automatically. If the intended canvas is not visible, leave ibisPaint before the 8-second countdown ends.").setNegativeButton("Cancel",null).setPositiveButton("Open & draw",(dialog,which)->{DrawService ds=DrawService.instance;if(ds==null){state.setText("Enable the drawing service first.");return;}try{startActivity(launch);ds.start(paths,colors,palette,n,v,8,key,from,automatic,swatches,active,b.b);}catch(RuntimeException ex){ds.stop("Could not launch ibisPaint X: "+ex.getMessage());state.setText(DrawService.status);}}).show();
        }catch(Exception e){if(state!=null)state.setText("Start error: "+e.getMessage());DrawService.status="Start error: "+e.getMessage();new AlertDialog.Builder(this).setMessage(e.getMessage()).setPositiveButton("OK",null).show();}
    }
}
