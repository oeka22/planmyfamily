package de.planmyfamily.app;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * Update aus der App heraus: lädt die neue APK vom eigenen GitHub-Repository, prüft sie und übergibt sie dem
 * Installationsfenster von Android. Installiert wird erst, wenn man dort zustimmt; Android prüft dabei den Signaturschlüssel.
 */
class Updater {
    /** Auskunft über die neueste Version (für Bridge.httpGet freigegeben). */
    static final String LATEST = "https://api.github.com/repos/oeka22/planmyfamily/releases/latest";
    private static final String FILES = "https://github.com/oeka22/planmyfamily/releases/download/";
    private static final String PREFS = "update", STARTED = "started";

    private final MainActivity act;
    private boolean busy = false;

    Updater(MainActivity a) {
        act = a;
        file(a).delete(); // Rest vom letzten Update
    }

    static File file(Context c) { return new File(new File(c.getCacheDir(), "update"), "PlanMyFamily.apk"); }

    String version() {
        try { return act.getPackageManager().getPackageInfo(act.getPackageName(), 0).versionName; }
        catch (Exception e) { return ""; }
    }

    /** Darf PlanMyFamily Apps installieren? Ab Android 8 gilt die Erlaubnis je App, davor für das ganze Tablet. */
    @SuppressWarnings("deprecation")
    boolean allowed() {
        if (Build.VERSION.SDK_INT >= 26) return act.getPackageManager().canRequestPackageInstalls();
        return Settings.Secure.getInt(act.getContentResolver(), Settings.Secure.INSTALL_NON_MARKET_APPS, 1) == 1;
    }

    /** Android-Seite mit dieser Erlaubnis öffnen. */
    boolean ask() {
        try {
            act.startActivity(Build.VERSION.SDK_INT >= 26
                    ? new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + act.getPackageName()))
                    : new Intent(Settings.ACTION_SECURITY_SETTINGS));
            return true;
        } catch (Exception e) { return false; }
    }

    /** Laden, prüfen, Installationsfenster öffnen. Meldet sich über window.__pmfUpd(Zustand, Wert). */
    synchronized boolean start(String url, String sha256) {
        if (busy || url == null || !url.startsWith(FILES) || url.contains("..")) return false;
        busy = true;
        new Thread(() -> {
            try {
                File f = file(act);
                load(url, f, sha256);
                if (!newer(f)) throw new Exception("check");
                act.runOnUiThread(() -> install());
            } catch (Exception e) {
                file(act).delete();
                tell("error", "check".equals(e.getMessage()) ? "check" : "load");
            } finally {
                synchronized (this) { busy = false; }
            }
        }).start();
        return true;
    }

    private void load(String url, File f, String sha256) throws Exception {
        File dir = f.getParentFile();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new Exception("Speicher");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000); c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "PlanMyFamily (Android)");
        c.setRequestProperty("Accept-Encoding", "identity"); // sonst fehlt die Größe für die Prozentanzeige
        try {
            if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
            long size = c.getContentLength(), done = 0;
            int shown = -1;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(f)) {
                byte[] buf = new byte[32768];
                for (int n; (n = in.read(buf)) > 0; ) {
                    out.write(buf, 0, n);
                    md.update(buf, 0, n);
                    done += n;
                    int p = size > 0 ? (int) (done * 100 / size) : 0;
                    if (p != shown) tell("load", String.valueOf(shown = p));
                }
            }
            if (size > 0 && done != size) throw new Exception("unvollständig");
            if (sha256 != null && !sha256.isEmpty()) {
                StringBuilder hex = new StringBuilder();
                for (byte b : md.digest()) hex.append(String.format("%02x", b));
                if (!hex.toString().equalsIgnoreCase(sha256)) throw new Exception("check");
            }
        } finally { c.disconnect(); }
    }

    /** Ist die geladene Datei wirklich PlanMyFamily und neuer als die installierte App? */
    @SuppressWarnings("deprecation")
    private boolean newer(File f) throws Exception {
        PackageManager pm = act.getPackageManager();
        PackageInfo p = pm.getPackageArchiveInfo(f.getPath(), 0);
        return p != null && act.getPackageName().equals(p.packageName)
                && p.versionCode > pm.getPackageInfo(act.getPackageName(), 0).versionCode;
    }

    private void install() {
        act.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(STARTED, System.currentTimeMillis()).commit();
        try {
            act.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(ApkProvider.uri(act), ApkProvider.MIME)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            tell("open", "");
        } catch (Exception e) { tell("error", "install"); }
    }

    /** Nach einem hier gestarteten Update die App wieder öffnen. Neuere Android-Versionen lassen das nur mit „Über anderen Apps einblenden“ zu. */
    static void updated(Context c) {
        android.content.SharedPreferences p = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long ago = System.currentTimeMillis() - p.getLong(STARTED, 0);
        p.edit().remove(STARTED).apply();
        if (ago < 0 || ago > 30 * 60000) return;
        try { c.startActivity(BackService.home(c)); } catch (Exception ignored) { }
    }

    private void tell(String state, String value) {
        act.js("window.__pmfUpd&&window.__pmfUpd(" + JSONObject.quote(state) + "," + JSONObject.quote(value) + ")");
    }
}
