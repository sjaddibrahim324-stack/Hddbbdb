package com.adhani.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class AlarmReceiver extends BroadcastReceiver {
@Override public void onReceive(Context c, Intent in) {
Intent s = new Intent(c, PlayService.class).setAction(PlayService.ALARM);
if (in.getExtras() != null) s.putExtras(in.getExtras());
if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s); else c.startService(s);
}
}
