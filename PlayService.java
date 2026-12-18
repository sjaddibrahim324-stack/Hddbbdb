package com.adhani.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;
import java.io.File;

public class PlayService extends Service {
static final String ALARM = "alarm", WEB = "web", STOP = "stop", WEBSTOP = "webstop";
private MediaPlayer mp;
private PowerManager.WakeLock lock;
private boolean web;

@Override public IBinder onBind(Intent i) { return null; }

@Override public int onStartCommand(Intent in, int flags, int id) {
String a = in == null || in.getAction() == null ? STOP : in.getAction();
if (a.equals(STOP) || a.equals(WEBSTOP)) {
// WEBSTOP: the page paused its audio; keep a running adhan alive
if (a.equals(STOP) || mp == null) finish();
return START_NOT_STICKY;
}
String title = in.getStringExtra("title"), body = in.getStringExtra("body");
show(title == null ? "أذاني" : title, body == null ? "" : body);
if (lock == null) {
lock = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "adhani:play");
lock.setReferenceCounted(false);
}
lock.acquire(3 * 60 * 60 * 1000L);
if (a.equals(WEB)) { web = true; return START_NOT_STICKY; }
release();
String type = in.getStringExtra("type");
if ("imsak".equals(type)) { playAsset("imsak.mp3"); }
else if ("suhoor".equals(type)) { tone(); }
else if ("quran".equals(type)) {
String url = in.getStringExtra("url");
if (url == null || url.isEmpty() || !start(url, AudioAttributes.USAGE_MEDIA)) finish();
} else {
playAdhan();
}
return START_NOT_STICKY;
}

/* chosen file, then bundled file, then the phone's alarm tone */
private void playAdhan() {
File f = new File(getFilesDir(), "adhan");
if (f.length() > 0 && start(f.getAbsolutePath(), AudioAttributes.USAGE_ALARM)) return;
String sect = Alarms.prefs(this).getString("sect", "shia");
try (AssetFileDescriptor d = getAssets().openFd(sect + ".mp3")) {
mp = create(AudioAttributes.USAGE_ALARM);
mp.setDataSource(d.getFileDescriptor(), d.getStartOffset(), d.getLength());
mp.prepare();
mp.start();
return;
} catch (Exception e) { release(); }
Uri tone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
if (tone == null || !start(tone.toString(), AudioAttributes.USAGE_ALARM)) finish();
}

private void playAsset(String name) {
try (AssetFileDescriptor d = getAssets().openFd(name)) {
mp = create(AudioAttributes.USAGE_ALARM);
mp.setDataSource(d.getFileDescriptor(), d.getStartOffset(), d.getLength());
mp.prepare();
mp.start();
} catch (Exception e) { release(); tone(); }
}

private void tone() {
Uri t = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
if (t == null || !start(t.toString(), AudioAttributes.USAGE_ALARM)) finish();
}

private MediaPlayer create(int usage) {
MediaPlayer p = new MediaPlayer();
p.setAudioAttributes(new AudioAttributes.Builder().setUsage(usage).build());
p.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
p.setOnCompletionListener(x -> done());
p.setOnErrorListener((x, w, e) -> { done(); return true; });
return p;
}

private boolean start(String src, int usage) {
try {
mp = create(usage);
if (src.startsWith("content:")) mp.setDataSource(this, Uri.parse(src)); else mp.setDataSource(src);
mp.setOnPreparedListener(MediaPlayer::start);
if (src.startsWith("http")) mp.prepareAsync(); else { mp.prepare(); mp.start(); }
return true;
} catch (Exception e) { release(); return false; }
}

private void done() { release(); if (!web) finish(); }
private void release() { if (mp != null) { mp.release(); mp = null; } }

private void finish() {
web = false;
release();
if (lock != null && lock.isHeld()) lock.release();
stopForeground(true);
stopSelf();
}

private void show(String title, String body) {
Notification.Builder b;
if (Build.VERSION.SDK_INT >= 26) {
getSystemService(NotificationManager.class).createNotificationChannel(
new NotificationChannel("play", "الأذان والتلاوة", NotificationManager.IMPORTANCE_LOW));
b = new Notification.Builder(this, "play");
} else b = new Notification.Builder(this);
PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, PlayService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
b.setSmallIcon(R.drawable.icon).setContentTitle(title).setContentText(body).setContentIntent(open).setOngoing(true)
.addAction(new Notification.Action.Builder(null, "⏹ إيقاف", stop).build());
startForeground(1, b.build());
}

@Override public void onDestroy() { release(); if (lock != null && lock.isHeld()) lock.release(); }
}
