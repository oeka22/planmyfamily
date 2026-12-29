package de.planmyfamily.app;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * PlanMyFamily für Android-Tablets.
 * Die App zeigt die Web-App aus assets/www unter https://app.planmyfamily.local/ (eigene Adresse,
 * damit Speicher, Supabase und CORS wie auf einer echten Webseite funktionieren) und bietet über
 * die JavaScript-Schnittstelle "AndroidPMF" Gerätefunktionen an (siehe Bridge.java).
 */
public class MainActivity extends Activity {

    static final String HOST = "app.planmyfamily.local";
    static final String START_URL = "https://" + HOST + "/index.html";
    static final String CHANNEL = "pmf";
    static final int REQ_PERMS = 10, REQ_FILE = 11, REQ_CAL = 12, REQ_MIC = 13, REQ_CAM = 14, REQ_CAM_FILE = 15, REQ_SPEECH = 16;

    static MainActivity instance;
    WebView web;
    Bridge bridge;
    volatile boolean shown = false; // gerade im Vordergrund
    private ValueCallback<Uri[]> fileCallback;
    private final BroadcastReceiver screenOn = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { js("window.__pmfScreenOn&&window.__pmfScreenOn()"); }
    };
    private Uri cameraUri;
    private PermissionRequest camRequest;                    // Gesichtserkennung wartet auf die Kamera-Erlaubnis
    private WebChromeClient.FileChooserParams camChooser;    // Fotoauswahl wartet auf die Kamera-Erlaubnis

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Als Startbildschirm und über das Symbol geöffnet, hält Android zwei Fenster der App offen, das ältere mit altem Stand. Nur das neue bleibt.
        MainActivity old = instance;
        instance = this;
        if (old != null && old != this) old.retire();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        createChannel();

        web = new WebView(this);
        setContentView(web);
        WebView.setWebContentsDebuggingEnabled(true);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false); // Wecker/Timer dürfen ohne Antippen klingeln
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setTextZoom(100);
        s.setUserAgentString(s.getUserAgentString() + " PlanMyFamilyApp");

        bridge = new Bridge(this);
        web.addJavascriptInterface(bridge, "AndroidPMF");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (HOST.equals(u.getHost())) {
                    String path = u.getPath();
                    if (path == null || path.equals("/") || path.isEmpty()) path = "/index.html";
                    try {
                        InputStream in = getAssets().open("www" + path);
                        return new WebResourceResponse(mime(path), "utf-8", in);
                    } catch (Exception e) {
                        return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, null);
                    }
                }
                return null;
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (HOST.equals(u.getHost())) return false;
                // Externe Links (tel:, https:// zu anderen Seiten) im passenden System-App öffnen
                try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (Exception ignored) { }
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                // Seit die App die Kamera-Berechtigung nennt, startet Android die Kamera-App nur noch mit erteilter Erlaubnis
                if (wantsImage(p) && !canShoot()) {
                    camChooser = p;
                    requestPermissions(Build.VERSION.SDK_INT < 29
                            ? new String[]{Manifest.permission.CAMERA, Manifest.permission.WRITE_EXTERNAL_STORAGE}
                            : new String[]{Manifest.permission.CAMERA}, REQ_CAM_FILE);
                } else MainActivity.this.openFileChooser(p);
                return true;
            }

            /** Kamera für die Gesichtserkennung: nur für die eigene Seite und nur das Bild, nie der Ton. */
            @Override
            public void onPermissionRequest(PermissionRequest r) {
                boolean video = false;
                for (String x : r.getResources()) video |= PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(x);
                if (!video || !HOST.equals(r.getOrigin().getHost())) { r.deny(); return; }
                if (has(Manifest.permission.CAMERA)) { grantCamera(r); return; }
                if (camRequest != null) camRequest.deny();
                camRequest = r;
                requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAM);
            }

            @Override
            public void onPermissionRequestCanceled(PermissionRequest r) { if (camRequest == r) camRequest = null; }

            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                android.util.Log.d("PMF", m.message() + " @" + m.lineNumber());
                return true;
            }
        });

        registerReceiver(screenOn, new IntentFilter(Intent.ACTION_SCREEN_ON)); // Systemmeldung: Display ging an (Ein/Aus-Taste oder Weckzeit)
        immersive(true);
        askBasicPermissions();
        web.loadUrl(START_URL);
    }

    static String mime(String p) {
        p = p.toLowerCase();
        if (p.endsWith(".html")) return "text/html";
        if (p.endsWith(".js")) return "application/javascript";
        if (p.endsWith(".css")) return "text/css";
        if (p.endsWith(".json") || p.endsWith(".webmanifest")) return "application/json";
        if (p.endsWith(".png")) return "image/png";
        if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
        if (p.endsWith(".svg")) return "image/svg+xml";
        return "application/octet-stream";
    }

    /* ---------- Vollbild / Kiosk ---------- */
    void immersive(boolean on) {
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c == null) return;
            if (on) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            } else {
                c.show(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
            }
        } else {
            int f = on ? (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION) : 0;
            getWindow().getDecorView().setSystemUiVisibility(f);
        }
    }

    void setOrientation(String o) {
        int v = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        if ("landscape".equals(o)) v = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE;
        else if ("portrait".equals(o)) v = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT;
        setRequestedOrientation(v);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && bridge != null && bridge.immersiveOn) immersive(true);
    }

    @Override
    public void onBackPressed() {
        // Zurück-Taste: Dialog schließen bzw. Ruhebild zeigen – die App wird nicht beendet
        js("window.__pmfBack&&window.__pmfBack()");
    }

    @Override
    protected void onResume() {
        super.onResume();
        shown = true;
        BackService.stop(this); // wieder da: schwebenden Zurück-Knopf wegnehmen
        if (bridge != null) bridge.luxVisible(true);
        js("window.__pmfResume&&window.__pmfResume()");
    }

    @Override
    protected void onPause() {
        shown = false;
        super.onPause();
    }

    @Override
    protected void onStop() {
        js("window.__pmfStop&&window.__pmfStop()"); // Kamera sofort ausschalten, wenn die App in den Hintergrund geht
        if (bridge != null) bridge.luxVisible(false);
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        try { unregisterReceiver(screenOn); } catch (Exception ignored) { }
        if (bridge != null) bridge.shutdown();
        if (instance == this) instance = null;
        closeWeb();
        super.onDestroy();
    }

    /** Dieses Fenster durch ein neueres ersetzen. */
    private void retire() { closeWeb(); finish(); }

    /** Web-Ansicht wirklich beenden: sonst läuft sie unsichtbar weiter (Hinweise doppelt, alter Stand). */
    private void closeWeb() {
        if (web == null) return;
        WebView w = web;
        web = null;
        setContentView(new View(this));
        w.destroy();
    }

    /** JavaScript im WebView ausführen (immer im UI-Thread). */
    void js(final String code) {
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript(code, null); });
    }

    /* ---------- Berechtigungen ---------- */
    void askBasicPermissions() {
        List<String> p = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            p.add(Manifest.permission.POST_NOTIFICATIONS);
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
            p.add(Manifest.permission.RECORD_AUDIO);
        if (!p.isEmpty()) requestPermissions(p.toArray(new String[0]), REQ_PERMS);
    }

    boolean has(String perm) { return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED; }

    void requestCalendar() {
        if (has(Manifest.permission.READ_CALENDAR) && has(Manifest.permission.WRITE_CALENDAR)) {
            js("window.__pmfPerm&&window.__pmfPerm('calendar',true)");
            return;
        }
        requestPermissions(new String[]{Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR}, REQ_CAL);
    }

    void requestMic() {
        if (has(Manifest.permission.RECORD_AUDIO)) { js("window.__pmfPerm&&window.__pmfPerm('mic',true)"); return; }
        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
    }

    static void grantCamera(PermissionRequest r) { r.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE}); }

    /** Foto mit der Kamera-App möglich? Bis Android 9 braucht der Speicherplatz dafür eine eigene Erlaubnis. */
    boolean canShoot() {
        return has(Manifest.permission.CAMERA) && (Build.VERSION.SDK_INT >= 29 || has(Manifest.permission.WRITE_EXTERNAL_STORAGE));
    }

    static boolean wantsImage(WebChromeClient.FileChooserParams p) {
        String[] t = p.getAcceptTypes();
        return t != null && t.length > 0 && t[0] != null && t[0].startsWith("image");
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        boolean ok = res.length > 0;
        for (int r : res) ok &= r == PackageManager.PERMISSION_GRANTED;
        if (code == REQ_CAL) js("window.__pmfPerm&&window.__pmfPerm('calendar'," + ok + ")");
        if (code == REQ_MIC) js("window.__pmfPerm&&window.__pmfPerm('mic'," + ok + ")");
        if (code == REQ_CAM && camRequest != null) {
            PermissionRequest r = camRequest;
            camRequest = null;
            if (ok) grantCamera(r); else r.deny();
        }
        if (code == REQ_CAM_FILE && camChooser != null) {
            WebChromeClient.FileChooserParams p = camChooser;
            camChooser = null;
            if (fileCallback != null) openFileChooser(p); // ohne Erlaubnis bleibt die Galerie
        }
    }

    /* ---------- Fotos: Kamera oder Galerie für <input type=file> ---------- */
    void openFileChooser(WebChromeClient.FileChooserParams p) {
        Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        String[] types = p.getAcceptTypes();
        pick.setType(types != null && types.length > 0 && types[0] != null && !types[0].isEmpty() ? types[0] : "*/*");
        if (p.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);

        List<Intent> extra = new ArrayList<>();
        boolean image = pick.getType().startsWith("image");
        if (image && canShoot()) {
            try {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Images.Media.DISPLAY_NAME, "pmf_" + System.currentTimeMillis() + ".jpg");
                cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                if (Build.VERSION.SDK_INT >= 29) cv.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PlanMyFamily");
                cameraUri = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
                Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
                cam.putExtra(MediaStore.EXTRA_OUTPUT, cameraUri);
                cam.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                extra.add(cam);
            } catch (Exception e) { cameraUri = null; }
        }
        Intent chooser = Intent.createChooser(pick, image ? "Foto aufnehmen oder auswählen" : "Datei auswählen");
        if (!extra.isEmpty()) chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, extra.toArray(new Intent[0]));
        try {
            startActivityForResult(chooser, REQ_FILE);
        } catch (Exception e) {
            fileCallback.onReceiveValue(null);
            fileCallback = null;
        }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == REQ_SPEECH) { bridge.dialogResult(result, data); return; }
        if (code != REQ_FILE || fileCallback == null) return;
        Uri[] out = null;
        if (result == RESULT_OK) {
            if (data != null && data.getClipData() != null) {
                int n = data.getClipData().getItemCount();
                out = new Uri[n];
                for (int i = 0; i < n; i++) out[i] = data.getClipData().getItemAt(i).getUri();
            } else if (data != null && data.getData() != null) {
                out = new Uri[]{data.getData()};
            } else if (cameraUri != null) {
                out = new Uri[]{cameraUri};
            }
        } else if (cameraUri != null) {
            try { getContentResolver().delete(cameraUri, null, null); } catch (Exception ignored) { }
        }
        fileCallback.onReceiveValue(out);
        fileCallback = null;
        cameraUri = null;
    }

    /* ---------- Benachrichtigungskanal ---------- */
    void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return; // Kanäle gibt es erst ab Android 8
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Hinweise, Wecker und Termine", NotificationManager.IMPORTANCE_HIGH);
        ch.enableVibration(true);
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null) nm.createNotificationChannel(ch);
    }
}
