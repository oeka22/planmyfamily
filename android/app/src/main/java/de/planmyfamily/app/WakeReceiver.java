package de.planmyfamily.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

/** Schaltet das Display nach der Nacht (oder kurz vor einem Wecker) wieder ein, auch wenn das Tablet schläft. */
public class WakeReceiver extends BroadcastReceiver {
    private static PendingIntent intent(Context c) {
        return PendingIntent.getBroadcast(c, 0, new Intent(c, WakeReceiver.class), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** false = Android lässt keinen Weckzeitpunkt zu; dann darf das Display nicht ausgehen. */
    static boolean schedule(Context c, long at) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return false;
        PendingIntent show = PendingIntent.getActivity(c, 2, BackService.home(c), PendingIntent.FLAG_IMMUTABLE);
        try { am.setAlarmClock(new AlarmManager.AlarmClockInfo(at, show), intent(c)); return true; } catch (Exception ignored) { }
        try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(c)); return true; } catch (Exception e) { return false; }
    }

    static void cancel(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(intent(c));
    }

    @SuppressWarnings("deprecation") // nur diese Sperre schaltet das Display von sich aus ein
    static void screenOn(Context c) {
        PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
        if (pm == null || pm.isInteractive()) return;
        pm.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP | PowerManager.ON_AFTER_RELEASE, "pmf:an").acquire(10000);
    }

    @Override
    public void onReceive(Context c, Intent i) {
        screenOn(c);
        try { c.startActivity(BackService.home(c)); } catch (Exception ignored) { } // falls Android die App nachts beendet hat
    }
}
