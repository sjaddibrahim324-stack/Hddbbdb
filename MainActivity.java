package com.adhani.app;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebViewClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONObject;

public class MainActivity extends Activity {
private WebView web;
private ValueCallback<Uri[]> chooser;
static final String BASE = "https://raw.githubusercontent.com/sjaddibrahim324-stack/adhani1/main/update/";
static final String HOME = "file:///android_asset/index.html";

@Override protected void onCreate(Bundle state) {
super.onCreate(state);
web = new WebView(this);
WebSettings s = web.getSettings();
s.setJavaScriptEnabled(true);
s.setDomStorageEnabled(true);
s.setDatabaseEnabled(true);
s.setAllowFileAccess(true);
s.setAllowUniversalAccessFromFileURLs(true);
s.setMediaPlaybackRequiresUserGesture(false);
s.setGeolocationEnabled(true);
web.addJavascriptInterface(new Bridge(), "Android");
web.setWebViewClient(new WebViewClient());
web.setWebChromeClient(new WebChromeClient() {
@Override public void onGeolocationPermissionsShowPrompt(String o, GeolocationPermissions.Callback cb) {
boolean ok = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == 0
|| checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == 0;
if (!ok) requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 2);
cb.invoke(o, ok, false);
}
@Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
if (chooser != null) chooser.onReceiveValue(null);
chooser = cb;
startActivityForResult(p.createIntent(), 3);
return true;
}
});
setContentView(web);
web.loadUrl(HOME);
web.postDelayed(() -> {
File f = new File(getFilesDir(), "www/index.html");
if (!ready && f.exists()) { f.delete(); web.loadUrl(HOME); }  // broken update: fall back to the built-in page
}, 20000);
if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
}

@Override protected void onActivityResult(int req, int res, Intent data) {
if (req == 3 && chooser != null) {
chooser.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
chooser = null;
}
if (req == 4 && res == RESULT_OK && data != null) {
Uri u = data.getData();
new Thread(() -> {
try { save(getContentResolver().openInputStream(u)); Alarms.prefs(this).edit().putString("adhanUrl", "file").apply(); toast("✅ انحفظ ملف الأذان"); }
catch (Exception e) { toast("❌ ما انحفظ الملف"); }
}).start();
}
}

/* back button hides the app so audio keeps playing */
@Override public void onBackPressed() { moveTaskToBack(true); }

private static String get(String u) throws Exception {
HttpURLConnection c = (HttpURLConnection) new URL(u + "?t=" + System.currentTimeMillis()).openConnection();
c.setConnectTimeout(15000);
c.setReadTimeout(30000);
if (c.getResponseCode() != 200) throw new Exception("http");
try (InputStream i = c.getInputStream()) {
ByteArrayOutputStream o = new ByteArrayOutputStream();
byte[] b = new byte[16384];
for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
return o.toString("UTF-8");
}
}

private void checkUpdate() {
new Thread(() -> {
try {
int n = Integer.parseInt(get(BASE + "version.txt").trim());
if (n <= Alarms.prefs(this).getInt("uv", 0)) return;
String h = get(BASE + "index.html");
if (h.length() < 5000 || !h.contains("</html>")) return;
File d = new File(getFilesDir(), "www");
d.mkdirs();
File tmp = new File(d, "t"), dst = new File(d, "index.html");
try (OutputStream o = new FileOutputStream(tmp)) { o.write(h.getBytes("UTF-8")); }
if (!tmp.renameTo(dst)) { dst.delete(); if (!tmp.renameTo(dst)) return; }
Alarms.prefs(this).edit().putInt("uv", n).apply();
runOnUiThread(() -> web.evaluateJavascript("window.__upd&&window.__upd()", null));
} catch (Exception ignored) { }
}).start();
}

private void toast(String t) { runOnUiThread(() -> Toast.makeText(this, t, Toast.LENGTH_LONG).show()); }

private synchronized void save(InputStream in) throws Exception {
File tmp = new File(getFilesDir(), "adhan.tmp");
try (InputStream i = in; OutputStream o = new FileOutputStream(tmp)) {
byte[] b = new byte[16384];
for (int n; (n = i.read(b)) > 0; ) o.write(b, 0, n);
}
if (tmp.length() < 10000 || !tmp.renameTo(new File(getFilesDir(), "adhan"))) throw new Exception("bad file");
}

private void service(Intent i) {
if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
}

class Bridge {
@JavascriptInterface public void ready() { }

@JavascriptInterface public void applyUpdate() { runOnUiThread(() -> web.reload()); }

@JavascriptInterface public void scheduleAlarms(String json) { Alarms.schedule(MainActivity.this, json); }

@JavascriptInterface public void testAdhan(int seconds) {
try {
JSONObject o = new JSONObject().put("type", "adhan").put("title", "تجربة الأذان").put("body", "");
Alarms.set(MainActivity.this, o, 9999, System.currentTimeMillis() + seconds * 1000L);
} catch (Exception e) { toast("❌ ما انضبطت التجربة"); }
}

/* downloads the chosen muezzin once so the adhan works offline and with the app closed */
@JavascriptInterface public void setAdhan(String sect, String url) {
Alarms.prefs(MainActivity.this).edit().putString("sect", sect).apply();
if (url.equals(Alarms.prefs(MainActivity.this).getString("adhanUrl", ""))) return;
new File(getFilesDir(), "adhan").delete();
Alarms.prefs(MainActivity.this).edit().remove("adhanUrl").apply();
new Thread(() -> {
try {
HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
c.setConnectTimeout(20000);
c.setReadTimeout(30000);
c.setRequestProperty("User-Agent", "Mozilla/5.0");
if (c.getResponseCode() != 200 || String.valueOf(c.getContentType()).startsWith("text")) throw new Exception("bad");
save(c.getInputStream());
Alarms.prefs(MainActivity.this).edit().putString("adhanUrl", url).apply();
toast("✅ انحمل الأذان");
} catch (Exception e) { toast("⚠️ ما انحمل المؤذن، اختار غيره أو ملف من تلفونك"); }
}).start();
}

@JavascriptInterface public void pickAdhan() {
startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), 4);
}

@JavascriptInterface public void playing(boolean on) {
runOnUiThread(() -> {
Intent i = new Intent(MainActivity.this, PlayService.class)
.setAction(on ? PlayService.WEB : PlayService.WEBSTOP).putExtra("title", "أذاني").putExtra("body", "التلاوة شغالة");
try { if (on) service(i); else startService(i); } catch (Exception e) { android.util.Log.e("adhani", "svc", e); }
});
}

@JavascriptInterface public void stopSound() {
try { startService(new Intent(MainActivity.this, PlayService.class).setAction(PlayService.STOP)); } catch (Exception ignored) { }
}

@JavascriptInterface public void askPermissions() {
runOnUiThread(() -> {
if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
PowerManager p = (PowerManager) getSystemService(POWER_SERVICE);
if (!p.isIgnoringBatteryOptimizations(getPackageName())) {
startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
} else toast("✅ البطارية مضبوطة");
});
}
}
}
