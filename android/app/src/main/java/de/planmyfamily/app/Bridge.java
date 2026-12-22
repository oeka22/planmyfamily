package de.planmyfamily.app;

import android.Manifest;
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
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.speech.RecognitionListener;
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

    Bridge(MainActivity a) {
        act = a;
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
    @JavascriptInterface public void setOrientation(String o) { act.runOnUiThread(() -> act.setOrientation(o)); }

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

    @JavascriptInterface public boolean speechAvailable() { return SpeechRecognizer.isRecognitionAvailable(act); }

    @JavascriptInterface public void startListening(final String lang) {
        act.runOnUiThread(() -> {
            if (!act.has(Manifest.permission.RECORD_AUDIO)) { act.requestMic(); act.js("window.__pmfVoice&&__pmfVoice.end('no_permission')"); return; }
            try {
                if (sr != null) sr.destroy();
                sr = SpeechRecognizer.createSpeechRecognizer(act);
                sr.setRecognitionListener(new RecognitionListener() {
                    @Override public void onReadyForSpeech(Bundle b) { act.js("window.__pmfVoice&&__pmfVoice.listening()"); }
                    @Override public void onBeginningOfSpeech() { }
                    @Override public void onRmsChanged(float v) { }
                    @Override public void onBufferReceived(byte[] b) { }
                    @Override public void onEndOfSpeech() { }
                    @Override public void onError(int e) { act.js("window.__pmfVoice&&__pmfVoice.end(" + q("error_" + e) + ")"); }
                    @Override public void onResults(Bundle b) {
                        ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        String t = r != null && !r.isEmpty() ? r.get(0) : "";
                        act.js("window.__pmfVoice&&(__pmfVoice.final(" + q(t) + "),__pmfVoice.end('stopped'))");
                    }
                    @Override public void onPartialResults(Bundle b) {
                        ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if (r != null && !r.isEmpty()) act.js("window.__pmfVoice&&__pmfVoice.partial(" + q(r.get(0)) + ")");
                    }
                    @Override public void onEvent(int t, Bundle b) { }
                });
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang == null || lang.isEmpty() ? "de-DE" : lang);
                i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
                i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
                i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
                sr.startListening(i);
            } catch (Exception e) {
                act.js("window.__pmfVoice&&__pmfVoice.end('error')");
            }
        });
    }

    @JavascriptInterface public void stopListening() { act.runOnUiThread(() -> { try { if (sr != null) sr.stopListening(); } catch (Exception ignored) { } }); }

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
                if (!"https".equals(u.getProtocol()) || !allowed(u.getHost())) throw new Exception("nicht erlaubt");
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
