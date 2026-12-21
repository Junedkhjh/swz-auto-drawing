package studio.swz.draw;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.webkit.*;
import android.widget.Toast;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ImageView;
import android.view.Gravity;
import android.view.View;
import android.os.Handler;
import android.os.Looper;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Bundled web studio. Only local, fixed studio pages may submit data to the native UI. */
public class MainActivity extends Activity {
    private static final String HOST="appassets.androidplatform.net", ROOT="https://"+HOST+"/studio/";
    private static final Set<String> PAGES=new HashSet<>(Arrays.asList("studio.html","index.html","pro.html"));
    private WebView web;
    private FrameLayout root, splash;
    private ValueCallback<Uri[]> picker;
    private byte[] pendingPng;
    @Override public void onCreate(Bundle state){super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(16,17,19));getWindow().setNavigationBarColor(Color.rgb(16,17,19));
        web=new WebView(this);web.setBackgroundColor(Color.rgb(16,17,19));root=new FrameLayout(this);root.setBackgroundColor(Color.rgb(16,17,19));root.addView(web,new FrameLayout.LayoutParams(-1,-1));setContentView(root);if(state==null)showIntro();
        WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(true);s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setSupportMultipleWindows(false);s.setJavaScriptCanOpenWindowsAutomatically(false);
        web.setWebViewClient(new WebViewClient(){
            @Override public void onPageFinished(WebView view,String url){super.onPageFinished(view,url);new Handler(Looper.getMainLooper()).postDelayed(()->hideIntro(),450);}
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){Uri u=request.getUrl();if(!request.isForMainFrame())return true;if(trusted(u))return false;if("https".equals(u.getScheme()))try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception ignored){}return true;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){Uri u=request.getUrl();if(!HOST.equals(u.getHost()))return null;String path=u.getPath();if(!"https".equals(u.getScheme())||path==null||!path.matches("/studio/[a-zA-Z0-9_.-]+"))return missing();String name=path.substring(8);String mime=name.endsWith(".html")?"text/html":name.endsWith(".css")?"text/css":name.endsWith(".js")?"application/javascript":"application/octet-stream";try{Map<String,String> headers=new HashMap<>();headers.put("Cache-Control","no-store");headers.put("X-Content-Type-Options","nosniff");String scripts=name.equals("pro-worker.js")?"\'self\' https://cdn.jsdelivr.net \'wasm-unsafe-eval\' \'unsafe-eval\'":"\'self\'";headers.put("Content-Security-Policy","default-src 'self'; script-src "+scripts+"; style-src 'self' 'unsafe-inline'; img-src 'self' blob: data:; connect-src 'self' https://cdn.jsdelivr.net; worker-src 'self' blob:; object-src 'none'; frame-src 'none'; base-uri 'none'; form-action 'none'");return new WebResourceResponse(mime,"UTF-8",200,"OK",headers,getAssets().open("studio/"+name));}catch(IOException e){return missing();}}
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){if(!trusted(Uri.parse(view.getUrl()))){callback.onReceiveValue(null);return true;}if(picker!=null)picker.onReceiveValue(null);picker=callback;try{startActivityForResult(params.createIntent(),41);}catch(Exception e){picker.onReceiveValue(null);picker=null;toast("File picker unavailable");}return true;}
            @Override public boolean onJsPrompt(WebView view,String url,String message,String value,JsPromptResult result){if(!trusted(Uri.parse(url))||!trusted(Uri.parse(view.getUrl()))){result.cancel();return true;}try{
                if("SWITZ_UPDATES".equals(message)){result.confirm("ok");startActivity(new Intent(MainActivity.this, UpdateActivity.class));return true;}
                if("SWITZ_IBIS".equals(message)){result.confirm("ok");openIbis(false);return true;}
                if("SWITZ_JOB".equals(message)){if(value==null||value.length()>12_000_000)throw new IOException("Drawing job too large");byte[] b=value.getBytes(StandardCharsets.UTF_8);try(FileOutputStream out=openFileOutput("studio-job.json",MODE_PRIVATE)){out.write(b);}result.confirm("ok");openIbis(true);return true;}
                if("SWITZ_PNG".equals(message)){if(value==null||value.length()>16_000_000||!value.startsWith("data:image/png;base64,"))throw new IOException("Invalid or oversized PNG");pendingPng=Base64.decode(value.substring(22),Base64.DEFAULT);if(pendingPng.length<8||pendingPng[0]!=(byte)137||pendingPng[1]!=80||pendingPng[2]!=78||pendingPng[3]!=71)throw new IOException("Invalid PNG signature");Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/png");i.putExtra(Intent.EXTRA_TITLE,"SWITZ_Painting.png");startActivityForResult(i,42);result.confirm("ok");return true;}
            }catch(Exception e){pendingPng=null;toast(e.getMessage());}result.cancel();return true;}
        });
        // Bundled site is the verified snapshot; remote website remains available in the regular browser.
        web.loadUrl(ROOT+"studio.html");
    }
    private void showIntro(){splash=new FrameLayout(this);splash.setBackgroundColor(Color.rgb(16,17,19));LinearLayout stack=new LinearLayout(this);stack.setOrientation(LinearLayout.VERTICAL);stack.setGravity(Gravity.CENTER);FrameLayout.LayoutParams center=new FrameLayout.LayoutParams(-1,-2,Gravity.CENTER);splash.addView(stack,center);int d=(int)(90*getResources().getDisplayMetrics().density);ImageView mark=new ImageView(this);mark.setImageResource(R.drawable.switz_icon);stack.addView(mark,new LinearLayout.LayoutParams(d,d));TextView name=new TextView(this);name.setText("S W I T Z");name.setTextSize(30);name.setTextColor(0xffd5f4a4);name.setGravity(Gravity.CENTER);stack.addView(name);TextView sub=new TextView(this);sub.setText("ARTIST STUDIO  /  04.2.4");sub.setTextColor(0xffa9abb2);sub.setTextSize(11);sub.setGravity(Gravity.CENTER);stack.addView(sub);root.addView(splash,new FrameLayout.LayoutParams(-1,-1));stack.setAlpha(0f);stack.setTranslationY(18f);stack.animate().alpha(1f).translationY(0).setDuration(450).start();new Handler(Looper.getMainLooper()).postDelayed(()->hideIntro(),2200);}
    private void hideIntro(){FrameLayout v=splash;if(v==null)return;splash=null;v.animate().alpha(0f).setDuration(250).withEndAction(()->{if(root!=null)root.removeView(v);}).start();}
    private static boolean trusted(Uri u){if(u==null||!"https".equals(u.getScheme())||!HOST.equals(u.getHost())||u.getPort()!=-1)return false;String path=u.getPath();return path!=null&&path.startsWith("/studio/")&&PAGES.contains(path.substring(8));}
    private static WebResourceResponse missing(){return new WebResourceResponse("text/plain","UTF-8",404,"Not found",Collections.emptyMap(),new ByteArrayInputStream(new byte[0]));}
    private void openIbis(boolean transferred){Intent i=new Intent(this,IbisActivity.class);i.putExtra("transferred",transferred);startActivity(i);}
    private void toast(String s){Toast.makeText(this,s==null?"Operation failed":s,Toast.LENGTH_LONG).show();}
    @Override protected void onActivityResult(int request,int code,Intent data){super.onActivityResult(request,code,data);if(request==41){if(picker!=null){picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(code,data));picker=null;}}else if(request==42){byte[] b=pendingPng;pendingPng=null;if(code==RESULT_OK&&data!=null&&data.getData()!=null&&b!=null){try(OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new IOException("Cannot write PNG");out.write(b);toast("Painting saved");}catch(IOException e){toast(e.getMessage());}}}}
    @Override public void onBackPressed(){if(web!=null&&web.canGoBack())web.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){if(picker!=null){picker.onReceiveValue(null);picker=null;}if(web!=null){web.stopLoading();web.destroy();}super.onDestroy();}
}
