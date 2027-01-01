package de.planmyfamily.app;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognitionService;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.webkit.JavascriptInterface;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * JavaScript-Schnittstelle "AndroidPMF". Alle Antworten an die Web-App laufen über
 * window.__pmfVoice / __pmfTts / __pmfPerm / __pmfNotif / __pmfHttp (siehe index.html).
 */
public class Bridge {
    private final MainActivity act;
    private SpeechRecognizer sr;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    boolean immersiveOn = true;
    private final Updater updater;

    Bridge(MainActivity a) {
        act = a;
        updater = new Updater(a);
        tts = new TextToSpeech(a, status -> {
            ttsReady = status == TextToSpeech.SUCCESS;
            if (ttsReady) tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { act.js("window.__pmfTts&&window.__pmfTts('done')"); }
                @Override public void onError(String id) { act.js("window.__pmfTts&&window.__pmfTts('error')"); }
            });
        });
    }

    void shutdown() {
        ui.removeCallbacksAndMessages(null);
        luxOff();
        try { if (awake != null && awake.isHeld()) awake.release(); } catch (Exception ignored) { }
        try { if (sr != null) sr.destroy(); } catch (Exception ignored) { }
        try { if (tts != null) tts.shutdown(); } catch (Exception ignored) { }
    }

    static String q(String s) { return JSONObject.quote(s == null ? "" : s); }

    /* ================= Allgemein ================= */
    @JavascriptInterface public String version() { return "1.9"; }
    @JavascriptInterface public void keepScreenOn(boolean on) {
        act.runOnUiThread(() -> {
            if (on) act.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            else act.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        });
    }
    @JavascriptInterface public void immersive(boolean on) { immersiveOn = on; act.runOnUiThread(() -> act.immersive(on)); }
    /** Android-Einstellungen öffnen: "display", "home" (Startbildschirm wählen), sonst die Übersicht. Fehlt eine Seite, kommt die Übersicht. */
    @JavascriptInterface public boolean openSettings(String page) {
        String a = "display".equals(page) ? Settings.ACTION_DISPLAY_SETTINGS : "home".equals(page) ? Settings.ACTION_HOME_SETTINGS : Settings.ACTION_SETTINGS;
        return openSettingsPage(a) || openSettingsPage(Settings.ACTION_SETTINGS);
    }
    private boolean openSettingsPage(String action) {
        // Eigene, frische Aufgabe: sonst zeigt Android womöglich die zuletzt offene Unterseite
        try { act.startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)); return true; }
        catch (Exception e) { return false; }
    }

    /* ================= Update der App (siehe Updater) ================= */
    /** Installierte Version, z. B. "1.10.31", bei den Varianten mit "-alt" oder "-ortung" am Ende. */
    @JavascriptInterface public String appVersion() { return updater.version(); }
    @JavascriptInterface public boolean canInstall() { return updater.allowed(); }
    /** Erlaubnis zum Installieren holen. Nach dem Einschalten kommt PlanMyFamily von selbst zurück. */
    @JavascriptInterface public boolean askInstall() { return updater.ask() && comeBack(updater::allowed); }
    /** Neue Version laden und das Installationsfenster öffnen; false = läuft schon oder falsche Adresse. */
    @JavascriptInterface public boolean startUpdate(String url, String sha256) { return updater.start(url, sha256); }

    /* ================= Andere Apps öffnen (z. B. NewPipe, AirPlay-Empfänger) ================= */
    /** Alle Apps mit eigenem Startsymbol, auch solche nur für Fernseher: [{id,name}]. */
    @JavascriptInterface public String apps() {
        JSONArray out = new JSONArray();
        try {
            PackageManager pm = act.getPackageManager();
            java.util.Set<String> seen = new java.util.HashSet<>();
            seen.add(act.getPackageName());
            for (String cat : new String[]{Intent.CATEGORY_LAUNCHER, Intent.CATEGORY_LEANBACK_LAUNCHER})
                for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0))
                    if (seen.add(r.activityInfo.packageName))
                        out.put(new JSONObject().put("id", r.activityInfo.packageName).put("name", String.valueOf(r.loadLabel(pm))));
        } catch (Exception ignored) { }
        return out.toString();
    }
    /** Symbol einer App als kleines PNG (data:-Adresse), leer = keins. */
    @JavascriptInterface public String appIcon(String id) {
        try {
            android.graphics.drawable.Drawable d = act.getPackageManager().getApplicationIcon(id);
            android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, 96, 96);
            d.draw(new android.graphics.Canvas(b));
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o);
            return "data:image/png;base64," + android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP);
        } catch (Exception e) { return ""; }
    }
    /** App nach vorne holen; back = schwebenden Zurück-Knopf zeigen (nur mit Erlaubnis). false = App fehlt oder startet nicht. */
    @JavascriptInterface public boolean openApp(String id, boolean back) {
        PackageManager pm = act.getPackageManager();
        Intent i = pm.getLaunchIntentForPackage(id);
        if (i == null) i = pm.getLeanbackLaunchIntentForPackage(id);
        if (i == null) return false;
        if (back && BackService.allowed(act)) BackService.start(act); // vor dem Wechsel: aus dem Hintergrund darf Android den Dienst ablehnen
        try { act.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
        catch (Exception e) { BackService.stop(act); return false; }
    }
    @JavascriptInterface public boolean canFloat() { return BackService.allowed(act); }
    /** Erlaubnis „Über anderen Apps einblenden“ holen. Nach dem Einschalten kommt PlanMyFamily von selbst zurück. */
    @JavascriptInterface public boolean askFloat() {
        try { act.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + act.getPackageName()))); }
        catch (Exception e) { return false; }
        return comeBack(() -> BackService.allowed(act));
    }
    /** Wartet bis zu zwei Minuten auf eine Erlaubnis und holt PlanMyFamily dann nach vorne (Tablets ohne Android-Leisten haben keine Zurück-Taste). */
    private boolean comeBack(java.util.function.BooleanSupplier granted) {
        ui.post(() -> {
            if (backCheck != null) ui.removeCallbacks(backCheck);
            backCheck = new Runnable() {
                private int left = 240;
                @Override public void run() {
                    if (granted.getAsBoolean()) { try { act.startActivity(BackService.home(act)); } catch (Exception ignored) { } }
                    else if (--left > 0) ui.postDelayed(this, 500);
                }
            };
            ui.postDelayed(backCheck, 500);
        });
        return true;
    }
    private Runnable backCheck;

    @JavascriptInterface public void setOrientation(String o) { act.runOnUiThread(() -> act.setOrientation(o)); }

    /** Beleuchtung nur für diese App: 1–100 Prozent, 0 = wieder wie im System eingestellt, -1 = aus (manche Tablets lassen nur „ganz dunkel“ zu). Braucht keine Berechtigung. */
    @JavascriptInterface public void setBrightness(int percent) {
        act.runOnUiThread(() -> {
            android.view.WindowManager.LayoutParams p = act.getWindow().getAttributes();
            p.screenBrightness = percent < 0 ? 0f : percent == 0 ? android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE : Math.min(percent, 100) / 100f;
            p.buttonBrightness = percent < 0 ? 0f : android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
            act.getWindow().setAttributes(p);
        });
    }

    /* ================= Display nachts ganz ausschalten ================= */
    private android.os.PowerManager.WakeLock awake; // hält nur den Prozessor wach, damit Wecker und Timer weiterlaufen

    @JavascriptInterface public boolean canScreenOff() { return ScreenAdmin.active(act); }
    /** Android-Seite, auf der man PlanMyFamily das Ausschalten des Displays erlaubt. */
    @JavascriptInterface public boolean askScreenOff() {
        try {
            act.startActivity(new Intent(android.app.admin.DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_DEVICE_ADMIN, ScreenAdmin.name(act))
                    .putExtra(android.app.admin.DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Damit PlanMyFamily nachts das Display ausschalten darf. Weitere Rechte bekommt die App nicht."));
            return true;
        } catch (Exception e) { return false; }
    }
    /** Display aus bis zum Zeitpunkt until (Millisekunden seit 1970). Nur wenn PlanMyFamily gerade zu sehen ist; false = nicht ausgeschaltet. */
    @JavascriptInterface public synchronized boolean screenOff(double until) {
        if (!act.shown || !ScreenAdmin.active(act) || until <= System.currentTimeMillis() || !WakeReceiver.schedule(act, (long) until)) return false;
        try {
            if (awake == null) {
                awake = ((android.os.PowerManager) act.getSystemService(Context.POWER_SERVICE)).newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "pmf:nacht");
                awake.setReferenceCounted(false);
            }
            awake.acquire((long) until - System.currentTimeMillis() + 60000);
        } catch (Exception ignored) { }
        ui.post(() -> {
            // Beim Einschalten gleich PlanMyFamily zeigen, nicht den Sperrbildschirm
            act.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED | android.view.WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
            try { ScreenAdmin.dpm(act).lockNow(); }
            catch (Exception e) { screenOn(); act.js("window.__pmfScreenOn&&window.__pmfScreenOn()"); }
        });
        return true;
    }
    @JavascriptInterface public synchronized void screenOn() {
        WakeReceiver.cancel(act);
        WakeReceiver.screenOn(act);
        try { if (awake != null && awake.isHeld()) awake.release(); } catch (Exception ignored) { }
    }

    /* Raumhelligkeit für das Abdunkeln am Tag. Braucht keine Berechtigung; läuft nur, solange die App zu sehen ist. */
    private volatile float lux = -2;
    private volatile boolean luxShown = true;
    private boolean luxOn = false;
    private final android.hardware.SensorEventListener luxListener = new android.hardware.SensorEventListener() {
        @Override public void onSensorChanged(android.hardware.SensorEvent e) { lux = e.values[0]; }
        @Override public void onAccuracyChanged(android.hardware.Sensor s, int accuracy) { }
    };

    /** Lux vom Lichtsensor; -1 = kein Lichtsensor, -2 = noch kein Wert. Der erste Aufruf schaltet den Sensor ein. */
    @JavascriptInterface public synchronized double lux() {
        if (!luxOn && luxShown) {
            android.hardware.SensorManager m = (android.hardware.SensorManager) act.getSystemService(Context.SENSOR_SERVICE);
            android.hardware.Sensor s = m == null ? null : m.getDefaultSensor(android.hardware.Sensor.TYPE_LIGHT);
            if (s == null || !m.registerListener(luxListener, s, android.hardware.SensorManager.SENSOR_DELAY_NORMAL, ui)) return -1;
            luxOn = true;
        }
        return lux;
    }

    @JavascriptInterface public synchronized void luxOff() {
        if (!luxOn) return;
        android.hardware.SensorManager m = (android.hardware.SensorManager) act.getSystemService(Context.SENSOR_SERVICE);
        if (m != null) m.unregisterListener(luxListener);
        luxOn = false;
        lux = -2;
    }

    void luxVisible(boolean on) { luxShown = on; if (!on) luxOff(); }

    /** Am Tablet eingestellte Helligkeit in Prozent; 100 bei automatischer Helligkeit oder wenn sie nicht lesbar ist. */
    @JavascriptInterface public int sysBrightness() {
        try {
            ContentResolver r = act.getContentResolver();
            if (Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, 0) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) return 100;
            return Math.max(1, Math.min(100, Math.round(Settings.System.getInt(r, Settings.System.SCREEN_BRIGHTNESS) / 2.55f)));
        } catch (Exception e) { return 100; }
    }

    /** Systembenachrichtigung (z. B. Wecker, Termin, Gebetszeit), wenn die App nicht sichtbar ist. */
    @JavascriptInterface public void showNotification(String title, String text) {
        try {
            Intent i = new Intent(act, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent pi = PendingIntent.getActivity(act, 0, i, PendingIntent.FLAG_IMMUTABLE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(act, MainActivity.CHANNEL)
                    : new Notification.Builder(act).setPriority(Notification.PRIORITY_HIGH).setDefaults(Notification.DEFAULT_ALL);
            Notification n = b
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle(title).setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true).setContentIntent(pi).build();
            NotificationManager nm = act.getSystemService(NotificationManager.class);
            if (nm != null) nm.notify((int) (System.currentTimeMillis() % 100000), n);
        } catch (Exception ignored) { }
    }

    /* ================= Spracheingabe (Android SpeechRecognizer) ================= */
    /* Gesichtsdaten (nur Zahlenwerte, keine Bilder) – im Ordner no_backup, den Android nie in die Google-Sicherung aufnimmt */
    private File faceFile() { return new File(act.getNoBackupFilesDir(), "faces.json"); }
    @JavascriptInterface public String faceLoad() {
        try (InputStream in = new FileInputStream(faceFile())) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            for (int n; (n = in.read(buf)) > 0; ) o.write(buf, 0, n);
            return new String(o.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) { return "{}"; }
    }
    @JavascriptInterface public boolean faceSave(String json) {
        try (FileOutputStream o = new FileOutputStream(faceFile())) { o.write(json.getBytes(StandardCharsets.UTF_8)); return true; } catch (Exception e) { return false; }
    }

    /* Familiendaten als Datei: Der Speicher der Web-Ansicht schreibt verzögert und verliert beim plötzlichen Beenden die letzten Änderungen.
       AtomicFile schreibt sofort auf die Platte und behält beim Abbruch den vorherigen Stand. */
    private static final Object DATA = new Object();
    private android.util.AtomicFile dataFile() { return new android.util.AtomicFile(new File(act.getFilesDir(), "data.json")); }
    /** Gespeicherte Daten als JSON; leer = noch keine. */
    @JavascriptInterface public String dataLoad() {
        synchronized (DATA) {
            try { return new String(dataFile().readFully(), StandardCharsets.UTF_8); } catch (Exception e) { return ""; }
        }
    }
    @JavascriptInterface public boolean dataSave(String json) {
        synchronized (DATA) {
            android.util.AtomicFile f = dataFile();
            FileOutputStream o = null;
            try { o = f.startWrite(); o.write(json.getBytes(StandardCharsets.UTF_8)); f.finishWrite(o); return true; }
            catch (Exception e) { if (o != null) f.failWrite(o); return false; }
        }
    }

    @JavascriptInterface public boolean speechAvailable() { return SpeechRecognizer.isRecognitionAvailable(act); }
    @JavascriptInterface public int sdk() { return Build.VERSION.SDK_INT; }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private Runnable watchdog;
    private String partial = "";

    /** Dienst für die Spracherkennung: der im Gerät eingestellte; fehlt er (alte Tablets), der von Google, sonst der erste. null = keiner. */
    private ComponentName speechService() {
        List<ResolveInfo> all = act.getPackageManager().queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE), 0);
        String set = Settings.Secure.getString(act.getContentResolver(), "voice_recognition_service");
        ComponentName chosen = set == null || set.isEmpty() ? null : ComponentName.unflattenFromString(set), google = null, first = null;
        for (ResolveInfo r : all) {
            ComponentName c = new ComponentName(r.serviceInfo.packageName, r.serviceInfo.name);
            if (c.equals(chosen)) return c;
            if (first == null) first = c;
            if (google == null && c.getPackageName().startsWith("com.google.android.")) google = c;
        }
        return google != null ? google : first;
    }

    private void voiceEnd(String reason) {
        if (watchdog != null) ui.removeCallbacks(watchdog);
        watchdog = null;
        dropRecognizer();
        act.js("window.__pmfVoice&&__pmfVoice.end(" + q(reason) + ")");
    }
    private void voiceFinal(String text) { act.js("window.__pmfVoice&&__pmfVoice.final(" + q(text) + ")"); }

    /** Meldet sich der Dienst gar nicht, bliebe die App sonst ohne Hinweis im Zuhören stehen. */
    private void watch(long ms) {
        if (watchdog != null) ui.removeCallbacks(watchdog);
        watchdog = () -> voiceEnd("error_silent");
        ui.postDelayed(watchdog, ms);
    }
    private void dropRecognizer() {
        SpeechRecognizer old = sr;
        sr = null;
        try { if (old != null) old.destroy(); } catch (Exception ignored) { }
    }

    private static Intent speechIntent(String lang) {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang == null || lang.isEmpty() ? "de-DE" : lang);
        return i;
    }

    @JavascriptInterface public void startListening(final String lang) {
        act.runOnUiThread(() -> {
            if (!act.has(Manifest.permission.RECORD_AUDIO)) { act.requestMic(); voiceEnd("no_permission"); return; }
            try {
                dropRecognizer();
                ComponentName service = speechService();
                if (service == null) { voiceEnd("error_no_service"); return; }
                final SpeechRecognizer me = SpeechRecognizer.createSpeechRecognizer(act, service);
                sr = me;
                partial = "";
                me.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle b) {
                        if (sr != me) return;
                        if (watchdog != null) ui.removeCallbacks(watchdog);
                        act.js("window.__pmfVoice&&__pmfVoice.listening()");
                    }
                    @Override public void onBeginningOfSpeech() { }
                    @Override public void onRmsChanged(float v) { }
                    @Override public void onBufferReceived(byte[] b) { }
                    @Override public void onEndOfSpeech() { }
                    @Override public void onError(int e) {
                        if (sr != me) return;
                        // Ältere Dienste brechen manchmal ab, obwohl schon Text da war: diesen Text behalten
                        if (!partial.isEmpty()) { voiceFinal(partial); partial = ""; voiceEnd("stopped"); }
                        else voiceEnd("error_" + e);
                    }
                    @Override public void onResults(Bundle b) {
                        if (sr != me) return;
                        String t = firstText(b);
                        voiceFinal(t.isEmpty() ? partial : t);
                        partial = "";
                        voiceEnd("stopped");
                    }
                    @Override public void onPartialResults(Bundle b) {
                        if (sr != me) return;
                        String t = firstText(b);
                        if (!t.isEmpty()) { partial = t; act.js("window.__pmfVoice&&__pmfVoice.partial(" + q(t) + ")"); }
                    }
                    @Override public void onEvent(int t, Bundle b) { }
                });
                Intent i = speechIntent(lang);
                i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, act.getPackageName());
                i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
                i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
                i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
                watch(8000);
                me.startListening(i);
            } catch (Exception e) {
                voiceEnd("error");
            }
        });
    }

    private static String firstText(Bundle b) {
        ArrayList<String> r = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return r == null || r.isEmpty() || r.get(0) == null ? "" : r.get(0);
    }

    @JavascriptInterface public void stopListening() {
        act.runOnUiThread(() -> {
            if (sr == null) return;
            try { sr.stopListening(); watch(5000); } catch (Exception ignored) { }
        });
    }

    /** Spracheingabe im eigenen Fenster der Google-App: Ersatzweg, wenn der Dienst im Hintergrund nichts hört. */
    @JavascriptInterface public void listenDialog(final String lang) {
        act.runOnUiThread(() -> {
            dropRecognizer();
            if (watchdog != null) ui.removeCallbacks(watchdog);
            try { act.startActivityForResult(speechIntent(lang), MainActivity.REQ_SPEECH); }
            catch (Exception e) { voiceEnd("dialog_missing"); }
        });
    }
    void dialogResult(int result, Intent data) {
        ArrayList<String> r = data == null ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (result == Activity.RESULT_OK && r != null && !r.isEmpty()) { voiceFinal(r.get(0)); voiceEnd("stopped"); }
        else voiceEnd("dialog_cancelled");
    }

    /** Für „Mikrofon prüfen“: {app, service, pkg, serviceMic}. */
    @JavascriptInterface public String micInfo() {
        JSONObject o = new JSONObject();
        try {
            o.put("app", act.has(Manifest.permission.RECORD_AUDIO));
            ComponentName s = speechService();
            if (s != null) {
                PackageManager pm = act.getPackageManager();
                o.put("pkg", s.getPackageName());
                o.put("service", String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(s.getPackageName(), 0))));
                o.put("serviceMic", pm.checkPermission(Manifest.permission.RECORD_AUDIO, s.getPackageName()) == PackageManager.PERMISSION_GRANTED);
            }
        } catch (Exception ignored) { }
        return o.toString();
    }
    /** Einstellungsseite der App, die die Spracherkennung liefert (dort: Berechtigungen → Mikrofon). */
    @JavascriptInterface public void openSpeechSettings() {
        ComponentName s = speechService();
        if (s == null) return;
        try { act.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", s.getPackageName(), null))); } catch (Exception ignored) { }
    }

    /** Drei Sekunden nur die Lautstärke messen (nichts wird gespeichert): höchster Wert 0–32767, -1 = Mikrofon lässt sich nicht öffnen. */
    @JavascriptInterface public void micTest() {
        act.runOnUiThread(() -> {
            dropRecognizer();
            new Thread(() -> act.js("window.__pmfMic&&window.__pmfMic(" + measureMic() + ")")).start();
        });
    }
    private int measureMic() {
        if (!act.has(Manifest.permission.RECORD_AUDIO)) return -1;
        AudioRecord rec = null;
        try {
            int size = Math.max(6400, AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT));
            rec = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size);
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) return -1;
            rec.startRecording();
            if (rec.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING) return -1;
            short[] buf = new short[1600];
            int peak = 0, total = 0;
            while (total < 48000) {
                int n = rec.read(buf, 0, buf.length);
                if (n <= 0) return -1;
                // Die ersten 0,3 s auslassen: Beim Einschalten knackt es oft
                if (total >= 4800) for (int k = 0; k < n; k++) peak = Math.max(peak, Math.min(32767, Math.abs(buf[k])));
                total += n;
            }
            return peak;
        } catch (Exception e) { return -1; }
        finally { if (rec != null) { try { rec.stop(); } catch (Exception ignored) { } rec.release(); } }
    }

    /* ================= Sprachausgabe (Android TextToSpeech, z. B. Google-Stimmen) ================= */
    @JavascriptInterface public String voices(String lang) {
        JSONArray a = new JSONArray();
        try {
            if (!ttsReady) return "[]";
            String l = lang == null ? "de" : lang.substring(0, Math.min(2, lang.length()));
            for (Voice v : tts.getVoices()) {
                if (!v.getLocale().getLanguage().equals(l)) continue;
                JSONObject o = new JSONObject();
                o.put("name", v.getName());
                o.put("quality", v.getQuality());
                o.put("network", v.isNetworkConnectionRequired());
                a.put(o);
            }
        } catch (Exception ignored) { }
        return a.toString();
    }

    @JavascriptInterface public void speak(String text, String lang, float rate, String voiceName) {
        if (!ttsReady) { act.js("window.__pmfTts&&window.__pmfTts('error')"); return; }
        try {
            Locale loc = Locale.forLanguageTag(lang == null || lang.isEmpty() ? "de-DE" : lang);
            tts.setLanguage(loc);
            Voice best = null;
            for (Voice v : tts.getVoices()) {
                if (!v.getLocale().getLanguage().equals(loc.getLanguage())) continue;
                if (voiceName != null && !voiceName.isEmpty()) { if (v.getName().equals(voiceName)) { best = v; break; } continue; }
                if (best == null || v.getQuality() > best.getQuality()) best = v;
            }
            if (best != null) tts.setVoice(best);
            tts.setSpeechRate(rate > 0 ? rate : 1f);
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "pmf" + System.currentTimeMillis());
        } catch (Exception e) { act.js("window.__pmfTts&&window.__pmfTts('error')"); }
    }

    @JavascriptInterface public void stopSpeaking() { try { tts.stop(); } catch (Exception ignored) { } }

    /* ================= Gerätekalender (Google-Konten des Tablets über CalendarContract) ================= */
    @JavascriptInterface public boolean hasCalendar() {
        return act.has(Manifest.permission.READ_CALENDAR) && act.has(Manifest.permission.WRITE_CALENDAR);
    }
    @JavascriptInterface public void requestCalendar() { act.runOnUiThread(act::requestCalendar); }

    @JavascriptInterface public String calendars() {
        JSONArray a = new JSONArray();
        if (!hasCalendar()) return "[]";
        String[] proj = {CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                CalendarContract.Calendars.ACCOUNT_NAME, CalendarContract.Calendars.CALENDAR_COLOR,
                CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.IS_PRIMARY};
        try (Cursor c = act.getContentResolver().query(CalendarContract.Calendars.CONTENT_URI, proj, null, null, null)) {
            while (c != null && c.moveToNext()) {
                JSONObject o = new JSONObject();
                o.put("id", "n" + c.getLong(0));
                o.put("summary", c.getString(1));
                o.put("account", c.getString(2));
                o.put("backgroundColor", String.format("#%06X", 0xFFFFFF & c.getInt(3)));
                int lvl = c.getInt(4);
                o.put("accessRole", lvl >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR ? "owner" : "reader");
                o.put("primary", c.getInt(5) == 1);
                a.put(o);
            }
        } catch (Exception ignored) { }
        return a.toString();
    }

    /** Termine (inkl. Serien) im Zeitraum; calIds = "n12,n15". */
    @JavascriptInterface public String events(double fromMs, double toMs, String calIds) {
        JSONArray a = new JSONArray();
        if (!hasCalendar() || calIds == null || calIds.isEmpty()) return "[]";
        StringBuilder in = new StringBuilder();
        for (String id : calIds.split(",")) {
            String n = id.trim().replaceFirst("^n", "");
            if (!n.matches("\\d+")) continue;
            if (in.length() > 0) in.append(',');
            in.append(n);
        }
        if (in.length() == 0) return "[]";
        Uri.Builder b = CalendarContract.Instances.CONTENT_URI.buildUpon();
        ContentUris.appendId(b, (long) fromMs);
        ContentUris.appendId(b, (long) toMs);
        String[] proj = {CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.CALENDAR_ID,
                CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.DESCRIPTION};
        try (Cursor c = act.getContentResolver().query(b.build(), proj,
                CalendarContract.Instances.CALENDAR_ID + " IN (" + in + ")", null, CalendarContract.Instances.BEGIN + " ASC")) {
            while (c != null && c.moveToNext()) {
                JSONObject o = new JSONObject();
                o.put("id", c.getLong(0));
                o.put("title", c.getString(1));
                o.put("begin", c.getLong(2));
                o.put("end", c.getLong(3));
                o.put("allDay", c.getInt(4) == 1);
                o.put("cal", "n" + c.getLong(5));
                o.put("loc", c.getString(6));
                o.put("desc", c.getString(7));
                a.put(o);
            }
        } catch (Exception ignored) { }
        return a.toString();
    }

    /** Termin anlegen. json: {cal,title,desc,date:"YYYY-MM-DD",start:"HH:MM"|"",end:"HH:MM"|"",rrule:""}. Rückgabe: Event-ID oder "error:…". */
    @JavascriptInterface public String insertEvent(String json) {
        if (!hasCalendar()) return "error:Kalender-Berechtigung fehlt";
        try {
            JSONObject j = new JSONObject(json);
            long cal = Long.parseLong(j.getString("cal").replaceFirst("^n", ""));
            String[] d = j.getString("date").split("-");
            int y = Integer.parseInt(d[0]), mo = Integer.parseInt(d[1]) - 1, da = Integer.parseInt(d[2]);
            String start = j.optString("start", ""), end = j.optString("end", ""), rrule = j.optString("rrule", "");
            ContentValues v = new ContentValues();
            v.put(CalendarContract.Events.CALENDAR_ID, cal);
            v.put(CalendarContract.Events.TITLE, j.optString("title", "Termin"));
            v.put(CalendarContract.Events.DESCRIPTION, j.optString("desc", ""));
            java.util.Calendar c;
            long dtStart, dtEnd;
            if (start.isEmpty()) {
                c = java.util.Calendar.getInstance(TimeZone.getTimeZone("UTC"));
                c.clear(); c.set(y, mo, da, 0, 0, 0);
                dtStart = c.getTimeInMillis(); dtEnd = dtStart + 86400000L;
                v.put(CalendarContract.Events.ALL_DAY, 1);
                v.put(CalendarContract.Events.EVENT_TIMEZONE, "UTC");
            } else {
                TimeZone tz = TimeZone.getTimeZone("Europe/Berlin");
                c = java.util.Calendar.getInstance(tz);
                String[] s = start.split(":");
                c.clear(); c.set(y, mo, da, Integer.parseInt(s[0]), Integer.parseInt(s[1]), 0);
                dtStart = c.getTimeInMillis();
                if (!end.isEmpty()) {
                    String[] e = end.split(":");
                    c.set(java.util.Calendar.HOUR_OF_DAY, Integer.parseInt(e[0]));
                    c.set(java.util.Calendar.MINUTE, Integer.parseInt(e[1]));
                    dtEnd = c.getTimeInMillis();
                    if (dtEnd <= dtStart) dtEnd = dtStart + 3600000L;
                } else dtEnd = dtStart + 3600000L;
                v.put(CalendarContract.Events.EVENT_TIMEZONE, tz.getID());
            }
            v.put(CalendarContract.Events.DTSTART, dtStart);
            if (rrule.isEmpty()) v.put(CalendarContract.Events.DTEND, dtEnd);
            else {
                v.put(CalendarContract.Events.RRULE, rrule);
                long mins = Math.max(1, (dtEnd - dtStart) / 60000L);
                v.put(CalendarContract.Events.DURATION, start.isEmpty() ? "P1D" : "PT" + mins + "M");
            }
            Uri u = act.getContentResolver().insert(CalendarContract.Events.CONTENT_URI, v);
            return u == null ? "error:nicht gespeichert" : String.valueOf(ContentUris.parseId(u));
        } catch (Exception e) {
            return "error:" + e.getMessage();
        }
    }

    @JavascriptInterface public boolean deleteEvent(double id) {
        if (!hasCalendar()) return false;
        try {
            ContentResolver r = act.getContentResolver();
            return r.delete(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, (long) id), null, null) > 0;
        } catch (Exception e) { return false; }
    }

    /* ================= Findmykids & andere Ortungs-Apps: Benachrichtigungen mitlesen ================= */
    /** true nur in der Variante „ortung“ (Dienst im Manifest vorhanden). */
    @JavascriptInterface public boolean hasListenerFeature() {
        try { act.getPackageManager().getServiceInfo(new ComponentName(act, NotifListener.class), 0); return true; }
        catch (Exception e) { return false; }
    }
    @JavascriptInterface public boolean hasNotificationAccess() {
        String flat = Settings.Secure.getString(act.getContentResolver(), "enabled_notification_listeners");
        return flat != null && flat.contains(new ComponentName(act, NotifListener.class).flattenToString());
    }
    @JavascriptInterface public void openNotificationAccess() {
        try { act.startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); } catch (Exception ignored) { }
    }
    @JavascriptInterface public void setNotifFilter(String f) {
        prefs(act).edit().putString("filter", f == null || f.trim().isEmpty() ? "findmykids" : f.trim().toLowerCase(Locale.ROOT)).apply();
    }
    @JavascriptInterface public String notifFilter() { return prefs(act).getString("filter", "findmykids"); }
    /** Meldungen, die eingingen, während die App geschlossen war (JSON-Array), danach geleert. */
    @JavascriptInterface public String drainNotifications() {
        SharedPreferences p = prefs(act);
        String s = p.getString("queue", "[]");
        p.edit().putString("queue", "[]").apply();
        return s;
    }
    /* ================= E-Mail-Erinnerung ================= */
    /* Zugang zum Postfach: nur auf diesem Gerät, im Ordner no_backup (nie in der Google-Sicherung). Das Passwort geht nie an die Web-App zurück. */
    private static final Object MAIL = new Object();
    private android.util.AtomicFile mailFile() { return new android.util.AtomicFile(new File(act.getNoBackupFilesDir(), "mail.json")); }
    private JSONObject mailLoad() {
        synchronized (MAIL) {
            try { return new JSONObject(new String(mailFile().readFully(), StandardCharsets.UTF_8)); } catch (Exception e) { return new JSONObject(); }
        }
    }
    /** {user, host}; leer = noch kein Postfach eingerichtet. */
    @JavascriptInterface public String mailInfo() {
        JSONObject a = mailLoad(), o = new JSONObject();
        try { if (a.has("user")) o.put("user", a.getString("user")).put("host", a.getString("host")); } catch (Exception ignored) { }
        return o.toString();
    }
    @JavascriptInterface public boolean mailSetup(String user, String pass, String host) {
        synchronized (MAIL) {
            android.util.AtomicFile f = mailFile();
            FileOutputStream o = null;
            try {
                byte[] b = new JSONObject().put("user", user).put("pass", pass).put("host", host).toString().getBytes(StandardCharsets.UTF_8);
                o = f.startWrite(); o.write(b); f.finishWrite(o); return true;
            } catch (Exception e) { if (o != null) f.failWrite(o); return false; }
        }
    }
    @JavascriptInterface public void mailClear() { synchronized (MAIL) { mailFile().delete(); } }
    /** Antwort über __pmfMail(id, Ergebnis, Text des Servers), siehe Mailer. */
    @JavascriptInterface public void mailSend(final String id, final String to, final String subject, final String text) {
        new Thread(() -> {
            Mailer.Result r;
            try {
                JSONObject a = mailLoad();
                r = Mailer.send((javax.net.ssl.SSLSocketFactory) javax.net.ssl.SSLSocketFactory.getDefault(), a.getString("host"), 465, a.getString("user"), a.getString("pass"), to, subject, text);
            } catch (Exception e) { r = new Mailer.Result("auth", "Kein Postfach eingerichtet"); }
            act.js("window.__pmfMail&&window.__pmfMail(" + q(id) + "," + q(r.state) + "," + q(r.detail) + ")");
        }).start();
    }

    /* ================= Push aufs Handy über ntfy.sh ================= */
    /** json = {topic, title, message, priority}; Antwort über __pmfPush(id, HTTP-Code), 0 = keine Verbindung. Geht immer nur an ntfy.sh. */
    @JavascriptInterface public void pushSend(final String id, final String json) {
        new Thread(() -> {
            int code = 0;
            HttpURLConnection c = null;
            try {
                c = (HttpURLConnection) new URL("https://ntfy.sh/").openConnection();
                c.setConnectTimeout(15000); c.setReadTimeout(20000);
                c.setRequestMethod("POST"); c.setDoOutput(true);
                c.setRequestProperty("User-Agent", "PlanMyFamily (Android)");
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (java.io.OutputStream o = c.getOutputStream()) { o.write(json.getBytes(StandardCharsets.UTF_8)); }
                code = Math.max(0, c.getResponseCode());
            } catch (Exception ignored) { } finally { if (c != null) c.disconnect(); }
            act.js("window.__pmfPush&&window.__pmfPush(" + q(id) + "," + code + ")");
        }).start();
    }

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("pmf", Context.MODE_PRIVATE); }

    /* ================= Abruf fremder Dienste ohne CORS-Sperre (nur freigegebene Adressen) ================= */
    private static boolean allowed(String host) {
        return host != null && (host.equals("mawaqit.net") || host.endsWith(".mawaqit.net") || host.endsWith("open-meteo.com"));
    }

    @JavascriptInterface public void httpGet(final String reqId, final String url) {
        new Thread(() -> {
            int code = 0; String body = "";
            try {
                URL u = new URL(url);
                if (!"https".equals(u.getProtocol()) || !(allowed(u.getHost()) || url.equals(Updater.LATEST))) throw new Exception("nicht erlaubt");
                HttpURLConnection c = (HttpURLConnection) u.openConnection();
                c.setConnectTimeout(10000); c.setReadTimeout(15000);
                c.setRequestProperty("User-Agent", "PlanMyFamily/1.9 (Android)");
                c.setRequestProperty("Accept", "application/json,text/html");
                code = c.getResponseCode();
                InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                byte[] buf = new byte[8192]; int n, total = 0;
                while (in != null && (n = in.read(buf)) > 0 && total < 3_000_000) { bo.write(buf, 0, n); total += n; }
                body = bo.toString("UTF-8");
            } catch (Exception e) { body = String.valueOf(e.getMessage()); }
            act.js("window.__pmfHttp&&window.__pmfHttp(" + q(reqId) + "," + code + "," + q(body) + ")");
        }).start();
    }
}
