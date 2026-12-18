package com.adhani.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;

class Alarms {
static SharedPreferences prefs(Context c) { return c.getSharedPreferences("a", 0); }

static PendingIntent pending(Context c, int id, JSONObject o) {
Intent i = new Intent(c, AlarmReceiver.class);
if (o != null) i.putExtra("type", o.optString("type")).putExtra("title", o.optString("title"))
.putExtra("body", o.optString("body")).putExtra("url", o.optString("url"));
return PendingIntent.getBroadcast(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
}

static void set(Context c, JSONObject o, int id, long time) {
AlarmManager m = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
try {
m.setAlarmClock(new AlarmManager.AlarmClockInfo(time, open), pending(c, id, o));
} catch (SecurityException e) {
m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pending(c, id, o));
}
}

static void schedule(Context c, String json) {
try {
AlarmManager m = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
JSONArray old = new JSONArray(prefs(c).getString("items", "[]"));
for (int i = 0; i < old.length(); i++) m.cancel(pending(c, old.getJSONObject(i).getInt("id"), null));
JSONArray now = new JSONArray(json);
for (int i = 0; i < now.length(); i++) {
JSONObject o = now.getJSONObject(i);
if (o.getLong("time") > System.currentTimeMillis()) set(c, o, o.getInt("id"), o.getLong("time"));
}
prefs(c).edit().putString("items", json).apply();
} catch (Exception e) {
android.util.Log.e("adhani", "schedule", e);
}
}
}
