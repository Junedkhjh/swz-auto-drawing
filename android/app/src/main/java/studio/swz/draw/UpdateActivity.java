package studio.swz.draw;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;
import org.json.JSONArray;
import java.io.*;
import java.net.URL;
import java.net.HttpURLConnection;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Manual, user-confirmed updates from this project's signed GitHub releases. */
public final class UpdateActivity extends Activity {
    private static final String RELEASES="https://github.com/Junedkhjh/swz-auto-drawing/releases/";
    private static final String API="https://api.github.com/repos/Junedkhjh/swz-auto-drawing/releases";
    private static final long MAX_APK=100L*1024*1024;
    private static final int BG=0xff101113, PANEL=0xff24262a, ACCENT=0xffd5f4a4, TEXT=0xfff3f1eb;
    private TextView status,version; private Button check,install; private ProgressBar progress;
    private volatile boolean closed; private boolean busy; private Release available; private File verified;
    static final class Release {long code,size;String name,sha,tag;}
    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        ScrollView sc=new ScrollView(this);sc.setBackgroundColor(BG);LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);int pad=dp(20);col.setPadding(pad,pad,pad,pad);sc.addView(col);setContentView(sc);
        TextView title=label("SWITZ / UPDATE CENTER",26,ACCENT);col.addView(title);try{PackageInfo p=getPackageManager().getPackageInfo(getPackageName(),0);version=label("Installed • "+p.versionName+" / build "+code(p),15,TEXT);}catch(Exception e){version=label("Installed version unavailable",15,TEXT);}col.addView(version);
        col.addView(label("Updates are signed and verified. Your existing app and saved data stay in place when Android accepts the update.",15,0xffa9abb2));
        status=label("Check for a signed release.",15,TEXT);col.addView(status);progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);progress.setVisibility(View.GONE);col.addView(progress,new LinearLayout.LayoutParams(-1,dp(10)));
        check=button("Check for updates",true);col.addView(check,params());check.setOnClickListener(v->check());install=button("Download & install update",true);col.addView(install,params());install.setEnabled(false);install.setOnClickListener(v->download());
        Button history=button("Release notes on GitHub",false);col.addView(history,params());history.setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(RELEASES)));}catch(Exception e){setStatus("Browser unavailable.");}});
        Button back=button("Back to studio",false);col.addView(back,params());back.setOnClickListener(v->finish());
    }
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private TextView label(String t,int sz,int color){TextView v=new TextView(this);v.setText(t);v.setTextColor(color);v.setTextSize(sz);v.setPadding(0,dp(12),0,dp(12));return v;}
    private Button button(String t,boolean primary){Button b=new Button(this);b.setAllCaps(false);b.setText(t);b.setTextColor(primary?BG:TEXT);GradientDrawable d=new GradientDrawable();d.setColor(primary?ACCENT:PANEL);d.setCornerRadius(dp(12));b.setBackground(d);return b;}
    private LinearLayout.LayoutParams params(){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(52));p.setMargins(0,dp(12),0,0);return p;}
    private void setStatus(String s){status.setText(s);}
    private void lock(boolean on){busy=on;check.setEnabled(!on);install.setEnabled(!on&&available!=null);progress.setVisibility(on?View.VISIBLE:View.GONE);}
    private void ui(Runnable r){runOnUiThread(()->{if(!closed&&!isFinishing())r.run();});}
    private static long code(PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    private long installed()throws Exception{return code(getPackageManager().getPackageInfo(getPackageName(),0));}
    private static boolean allowed(URL u){return "https".equals(u.getProtocol())&&(u.getPort()==-1||u.getPort()==443)&&u.getUserInfo()==null&&Arrays.asList("github.com","api.github.com","release-assets.githubusercontent.com","objects.githubusercontent.com","github-releases.githubusercontent.com").contains(u.getHost().toLowerCase(Locale.ROOT));}
    private static HttpURLConnection connect(String address)throws Exception{URL u=new URL(address);for(int i=0;i<7;i++){if(!allowed(u))throw new IOException("Untrusted download host");HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setUseCaches(false);c.setRequestProperty("Cache-Control","no-cache, no-store, max-age=0");c.setRequestProperty("Pragma","no-cache");c.setRequestProperty("User-Agent","SWITZ-UpdateCenter/4.3");if("api.github.com".equals(u.getHost()))c.setRequestProperty("Accept","application/vnd.github+json");int code=c.getResponseCode();if(code>=300&&code<400){String location=c.getHeaderField("Location");c.disconnect();if(location==null)throw new IOException("Missing redirect");u=new URL(u,location);continue;}if(code!=200){c.disconnect();throw new IOException("Release server HTTP "+code);}return c;}throw new IOException("Too many redirects");}
    private static byte[] small(String address)throws Exception{HttpURLConnection c=connect(address);try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(out.size()+n>2_000_000)throw new IOException("Release metadata too large");out.write(b,0,n);}return out.toByteArray();}finally{c.disconnect();}}
    private static Release readRelease()throws Exception{
        // Discover the highest published build tag, not a cached latest-download redirect.
        String nonce=Long.toString(System.currentTimeMillis());
        JSONArray list=new JSONArray(new String(small(API+"?per_page=30&_="+nonce),StandardCharsets.UTF_8));
        long newest=-1;String tag=null;
        for(int i=0;i<list.length();i++){JSONObject item=list.getJSONObject(i);if(item.optBoolean("draft")||item.optBoolean("prerelease"))continue;String v=item.optString("tag_name");if(!v.matches("switz-build-[0-9]{4,10}"))continue;long c=Long.parseLong(v.substring(12));if(c<1000||c>2100000000L)continue;JSONArray assets=item.optJSONArray("assets");boolean apk=false,meta=false;if(assets!=null)for(int a=0;a<assets.length();a++){String name=assets.getJSONObject(a).optString("name");apk|="switz.apk".equals(name);meta|="update.json".equals(name);}if(apk&&meta&&c>newest){newest=c;tag=v;}}
        if(tag==null)throw new IOException("No published signed SWITZ build found");
        JSONObject j=new JSONObject(new String(small(RELEASES+"download/"+tag+"/update.json?_="+nonce),StandardCharsets.UTF_8));Release r=new Release();r.code=j.getLong("versionCode");r.size=j.getLong("size");r.name=j.getString("versionName");r.tag=j.getString("tag");r.sha=j.getString("sha256").toLowerCase(Locale.ROOT);if(r.code!=newest||!r.tag.equals(tag)||r.code<1000||r.code>2100000000L||r.size<=0||r.size>MAX_APK||!r.tag.equals("switz-build-"+r.code)||!r.sha.matches("[0-9a-f]{64}")||r.name.length()>100||!"studio.swz.draw".equals(j.getString("packageName")))throw new IOException("Invalid release metadata");return r;}
    private void check(){if(busy)return;available=null;verified=null;lock(true);progress.setIndeterminate(true);setStatus("Checking GitHub releases…");new Thread(()->{try{Release r=readRelease();long current=installed();ui(()->{if(r.code>current){available=r;setStatus("Update available • "+r.name+" / build "+r.code+"\nInstalled: "+current+" • Server: "+r.code+"\n"+String.format(Locale.US,"%.2f MB",r.size/1048576.0));}else if(r.code==current)setStatus("Already on latest signed build.\nInstalled: "+current+" • Server: "+r.code+" ("+r.name+")");else setStatus("Installed build is newer than published build.\nInstalled: "+current+" • Server: "+r.code+". No downgrade offered.");lock(false);});}catch(Exception e){ui(()->{setStatus("Check failed: "+e.getMessage()+". A signed release must be published first.");lock(false);});}}).start();}
    private void download(){if(busy||available==null)return;Release r=available;new AlertDialog.Builder(this).setTitle("Download SWITZ update?").setMessage("Install build "+r.code+" from the project's GitHub release. Android will request installation confirmation.").setNegativeButton("Cancel",null).setPositiveButton("Download",(d,w)->fetch(r)).show();}
    private void fetch(Release r){lock(true);progress.setIndeterminate(false);progress.setProgress(0);setStatus("Downloading verified release…");new Thread(()->{File tmp=new File(getCacheDir(),"switz-update.part.apk"),apk=new File(getCacheDir(),UpdateFileProvider.APK);try{if(tmp.exists())tmp.delete();MessageDigest digest=MessageDigest.getInstance("SHA-256");HttpURLConnection c=connect(RELEASES+"download/"+r.tag+"/switz.apk");long bytes=0;try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(tmp)){byte[] buf=new byte[32768];int n;int shown=-1;while((n=in.read(buf))!=-1){if(closed)throw new IOException("Download cancelled");bytes+=n;if(bytes>r.size||bytes>MAX_APK)throw new IOException("Unexpected APK size");out.write(buf,0,n);digest.update(buf,0,n);int pct=(int)(100*bytes/r.size);if(pct!=shown){shown=pct;ui(()->progress.setProgress(pct));}}}finally{c.disconnect();}if(bytes!=r.size||!hex(digest.digest()).equals(r.sha))throw new IOException("APK integrity check failed");verifyArchive(tmp,r);if(apk.exists()&&!apk.delete())throw new IOException("Cannot replace previous download");if(!tmp.renameTo(apk))throw new IOException("Cannot save update");ui(()->{verified=apk;lock(false);setStatus("APK verified. Confirm the Android installer to update.");launchInstaller();});}catch(Exception e){tmp.delete();ui(()->{setStatus("Update rejected: "+e.getMessage());lock(false);});}}).start();}
    private static String hex(byte[] a){StringBuilder b=new StringBuilder();for(byte x:a)b.append(String.format(Locale.ROOT,"%02x",x&255));return b.toString();}
    private static Set<String> certificates(PackageInfo p){Signature[] s=Build.VERSION.SDK_INT>=28?(p.signingInfo==null?null:p.signingInfo.getApkContentsSigners()):p.signatures;Set<String> r=new HashSet<>();if(s!=null)for(Signature v:s)r.add(v.toCharsString());return r;}
    private void verifyArchive(File f,Release r)throws Exception{PackageManager pm=getPackageManager();int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;PackageInfo local=pm.getPackageInfo(getPackageName(),flags),candidate=pm.getPackageArchiveInfo(f.getAbsolutePath(),flags);if(candidate==null||!getPackageName().equals(candidate.packageName)||code(candidate)!=r.code||code(candidate)<=code(local))throw new IOException("Wrong package or version");Set<String> a=certificates(local),b=certificates(candidate);if(a.isEmpty()||!a.equals(b))throw new IOException("Signing certificate mismatch. Install only the official signed release; debug builds may need one-time migration.");}
    private void launchInstaller(){if(verified==null||!verified.isFile())return;try{if(!getPackageManager().canRequestPackageInstalls()){new AlertDialog.Builder(this).setTitle("Android installation permission").setMessage("Android requires your approval to install updates from SWITZ. You can choose to allow this source in system settings, or cancel.").setNegativeButton("Cancel",null).setPositiveButton("Open settings",(d,w)->{try{startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())),82);}catch(Exception e){setStatus("System installation settings unavailable.");}}).show();return;}Uri uri=Uri.parse("content://"+getPackageName()+".updates/switz.apk");Intent i=new Intent(Intent.ACTION_VIEW);i.setDataAndType(uri,"application/vnd.android.package-archive");i.setClipData(ClipData.newRawUri("SWITZ update",uri));i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}catch(Exception e){setStatus("Android installer could not open: "+e.getMessage());}}
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==82){if(getPackageManager().canRequestPackageInstalls())launchInstaller();else setStatus("Installation not authorized. No update installed.");}}
    @Override protected void onDestroy(){closed=true;super.onDestroy();}
}
