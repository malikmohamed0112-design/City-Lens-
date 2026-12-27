package com.example.earthclock;
import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
public class LensActivity extends Activity implements SensorEventListener, LocationListener {
    WebView wv; SensorManager sm; LocationManager lm; Location loc; long lastOri = 0; boolean started = false; boolean navActive = false;
    final float[] R = new float[9];
    boolean granted(String p) { return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }
    class Bridge {
        @JavascriptInterface public void nav(final String title, final String text, final boolean alert) {
            runOnUiThread(() -> {
                boolean first = !navActive;
                if (first) {
                    if (!granted(Manifest.permission.ACCESS_FINE_LOCATION)) return;
                    navActive = true;
                    Intent i = new Intent(LensActivity.this, NavService.class).putExtra("t", title).putExtra("x", text);
                    try { startForegroundService(i); } catch (Exception e) { navActive = false; }
                } else {
                    NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                    nm.notify(NavService.ID, NavService.build(LensActivity.this, title, text));
                }
                if (alert && !first) {
                    Vibrator vb = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
                    if (vb != null) vb.vibrate(VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE));
                }
            });
        }
        @JavascriptInterface public void navStop() { runOnUiThread(() -> stopNavService()); }
    }
    void stopNavService() { navActive = false; stopService(new Intent(this, NavService.class)); }
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        wv = new WebView(this);
        setContentView(wv);
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        wv.addJavascriptInterface(new Bridge(), "Android");
        wv.setWebChromeClient(new WebChromeClient() {
            @Override public void onPermissionRequest(final PermissionRequest r) {
                runOnUiThread(() -> { if (granted(Manifest.permission.CAMERA)) r.grant(r.getResources()); else r.deny(); });
            }
        });
        wv.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                Uri u = req.getUrl();
                String sc = u.getScheme();
                if ("file".equals(sc)) return false;
                if ("share".equals(sc)) {
                    Intent i = new Intent(Intent.ACTION_SEND);
                    i.setType("text/plain");
                    i.putExtra(Intent.EXTRA_TEXT, u.getSchemeSpecificPart());
                    try { startActivity(Intent.createChooser(i, "Share place")); } catch (Exception e) { }
                    return true;
                }
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception e) { }
                return true;
            }
            @Override public void onPageFinished(WebView v, String u) { if (loc != null) push(loc); }
        });
        sm = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (!granted(Manifest.permission.CAMERA) || !granted(Manifest.permission.ACCESS_FINE_LOCATION))
            requestPermissions(new String[]{Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.POST_NOTIFICATIONS}, 1);
        else start();
    }
    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if ("STOP_NAV".equals(i.getAction())) {
            wv.evaluateJavascript("window.__lens&&__lens.stop()", null);
            stopNavService();
        }
    }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { start(); }
    void start() { if (started) return; started = true; wv.loadUrl("file:///android_asset/lens.html"); hook(); }
    void hook() {
        sm.unregisterListener(this); lm.removeUpdates(this);
        Sensor rv = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (rv != null) sm.registerListener(this, rv, SensorManager.SENSOR_DELAY_GAME);
        if (!granted(Manifest.permission.ACCESS_FINE_LOCATION)) return;
        try {
            for (String p : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
                if (lm.getAllProviders().contains(p) && lm.isProviderEnabled(p)) {
                    lm.requestLocationUpdates(p, 2000, 3, this);
                    Location l = lm.getLastKnownLocation(p);
                    if (l != null) onLocationChanged(l);
                }
            }
        } catch (SecurityException e) { }
    }
    @Override protected void onResume() { super.onResume(); wv.onResume(); if (started) hook(); }
    @Override protected void onPause() {
        sm.unregisterListener(this);
        if (!navActive) { lm.removeUpdates(this); wv.onPause(); }
        super.onPause();
    }
    @Override protected void onDestroy() { if (isFinishing()) stopNavService(); super.onDestroy(); }
    void push(Location l) {
        final String js = "window.onLoc&&onLoc(" + l.getLatitude() + "," + l.getLongitude() + "," + l.getAccuracy() + ")";
        wv.post(() -> wv.evaluateJavascript(js, null));
    }
    @Override public void onLocationChanged(Location l) { loc = l; push(l); }
    @Override public void onStatusChanged(String p, int s, Bundle e) { }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { }
    @Override public void onSensorChanged(SensorEvent e) {
        long now = System.currentTimeMillis();
        if (now - lastOri < 40) return;
        lastOri = now;
        SensorManager.getRotationMatrixFromVector(R, e.values);
        double wx = -R[2], wy = -R[5], wz = -R[8];
        double az = Math.toDegrees(Math.atan2(wx, wy));
        double el = Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, wz))));
        if (loc != null) az += new GeomagneticField((float) loc.getLatitude(), (float) loc.getLongitude(), (float) loc.getAltitude(), now).getDeclination();
        az = (az + 360) % 360;
        final String js = "window.onOri&&onOri(" + az + "," + el + ")";
        wv.post(() -> wv.evaluateJavascript(js, null));
    }
    @Override public void onAccuracyChanged(Sensor s, int a) { }
}
