package com.example.earthclock;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.IBinder;
public class NavService extends Service {
    static final String CH = "nav";
    static final int ID = 7;
    static Notification build(Context c, String title, String text) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(CH) == null)
            nm.createNotificationChannel(new NotificationChannel(CH, "Navigation", NotificationManager.IMPORTANCE_LOW));
        Intent open = new Intent(c, LensActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent po = PendingIntent.getActivity(c, 0, open, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Intent stop = new Intent(c, LensActivity.class).setAction("STOP_NAV").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent ps = PendingIntent.getActivity(c, 1, stop, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Action act = new Notification.Action.Builder(Icon.createWithResource(c, android.R.drawable.ic_menu_close_clear_cancel), "Stop", ps).build();
        return new Notification.Builder(c, CH).setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle(title).setContentText(text).setContentIntent(po).setOngoing(true).setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_NAVIGATION).addAction(act).build();
    }
    @Override public int onStartCommand(Intent i, int f, int id) {
        String t = (i != null && i.getStringExtra("t") != null) ? i.getStringExtra("t") : "Navigating";
        String x = (i != null && i.getStringExtra("x") != null) ? i.getStringExtra("x") : "";
        try {
            Notification n = build(this, t, x);
            if (Build.VERSION.SDK_INT >= 29) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
            else startForeground(ID, n);
        } catch (Exception e) { stopSelf(); }
        return START_NOT_STICKY;
    }
    @Override public IBinder onBind(Intent i) { return null; }
}
