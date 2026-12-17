package de.planmyfamily.app;

import android.app.Notification;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Locale;

/**
 * Liest Benachrichtigungen der Ortungs-App (Standard: Paketname enthält "findmykids"),
 * z. B. „Elyas hat MCG verlassen“, und gibt sie an PlanMyFamily weiter.
 * Nur aktiv, wenn der Nutzer in den Android-Einstellungen den Benachrichtigungszugriff erlaubt.
 */
public class NotifListener extends NotificationListenerService {

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            String pkg = sbn.getPackageName();
            SharedPreferences p = Bridge.prefs(this);
            String filter = p.getString("filter", "findmykids");
            if (pkg == null || !pkg.toLowerCase(Locale.ROOT).contains(filter)) return;

            Bundle ex = sbn.getNotification().extras;
            CharSequence t = ex.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence x = ex.getCharSequence(Notification.EXTRA_BIG_TEXT);
            if (x == null) x = ex.getCharSequence(Notification.EXTRA_TEXT);
            String title = t == null ? "" : t.toString(), text = x == null ? "" : x.toString();
            if (title.isEmpty() && text.isEmpty()) return;

            JSONObject o = new JSONObject();
            o.put("pkg", pkg); o.put("title", title); o.put("text", text); o.put("at", sbn.getPostTime());

            MainActivity a = MainActivity.instance;
            if (a != null && a.web != null) {
                a.js("window.__pmfNotif&&window.__pmfNotif(" + o + ")");
            } else {
                JSONArray q = new JSONArray(p.getString("queue", "[]"));
                q.put(o);
                while (q.length() > 30) q.remove(0);
                p.edit().putString("queue", q.toString()).apply();
            }
        } catch (Exception ignored) { }
    }
}
