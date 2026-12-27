package de.planmyfamily.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Startet PlanMyFamily nach dem Einschalten des Tablets (zuverlässig, wenn PlanMyFamily als Startbildschirm gewählt ist) und nach einem Update aus der App heraus. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) { Updater.updated(c); return; }
        if (!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) return;
        try {
            c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) { }
    }
}
