package de.planmyfamily.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.ImageView;

/**
 * Schwebender Zurück-Knopf über anderen Apps (z. B. NewPipe), solange PlanMyFamily im Hintergrund ist.
 * Nötig für Wandtablets ohne Android-Leisten. Als Vordergrunddienst, damit Android PlanMyFamily bei wenig
 * Speicher nicht beendet und der Knopf nicht verschwindet. Endet, sobald PlanMyFamily wieder zu sehen ist.
 */
public class BackService extends Service {
    private static final String CHANNEL = "pmf_back";
    private static final int NOTE_ID = 7001;
    private WindowManager wm;
    private View button;

    static boolean allowed(Context c) { return Settings.canDrawOverlays(c); }

    static void start(Context c) {
        try { c.startService(new Intent(c, BackService.class)); } catch (Exception ignored) { }
    }

    static void stop(Context c) {
        try { c.stopService(new Intent(c, BackService.class)); } catch (Exception ignored) { }
    }

    static Intent home(Context c) {
        return new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        try { startForeground(NOTE_ID, note()); } catch (Exception ignored) { } // der Knopf geht auch ohne
        if (button == null) show();
        if (button == null) { stopSelf(); return START_NOT_STICKY; }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (button != null) try { wm.removeView(button); } catch (Exception ignored) { }
        button = null;
        super.onDestroy();
    }

    private Notification note() {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Zurück zu PlanMyFamily", NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, CHANNEL);
        } else b = new Notification.Builder(this).setPriority(Notification.PRIORITY_LOW);
        return b.setSmallIcon(android.R.drawable.ic_menu_revert)
                .setContentTitle("Zurück zu PlanMyFamily").setContentText("Hier oder auf den schwebenden Knopf tippen.")
                .setContentIntent(PendingIntent.getActivity(this, 1, home(this), PendingIntent.FLAG_IMMUTABLE)).setOngoing(true).build();
    }

    private void show() {
        if (!allowed(this)) return;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        final float dp = getResources().getDisplayMetrics().density;
        final int size = Math.round(64 * dp), pad = Math.round(8 * dp);
        ImageView v = new ImageView(this);
        v.setImageResource(R.mipmap.ic_launcher);
        v.setPadding(pad, pad, pad, pad);
        v.setContentDescription("Zurück zu PlanMyFamily");
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xFFFFFFFF);
        bg.setStroke(Math.round(2 * dp), 0xFFFF6B4A);
        v.setBackground(bg);
        v.setAlpha(.85f);

        final WindowManager.LayoutParams p = new WindowManager.LayoutParams(size, size,
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON, // Bildschirm bleibt an wie in PlanMyFamily
                PixelFormat.TRANSLUCENT);
        // Abstand von links und von der Mitte: bleibt auch nach dem Drehen im Bild
        final SharedPreferences sp = getSharedPreferences("back", MODE_PRIVATE);
        p.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        p.x = sp.getInt("x", pad);
        p.y = sp.getInt("y", 0);
        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        v.setOnClickListener(x -> { try { startActivity(home(this)); } catch (Exception ignored) { } });
        v.setOnTouchListener(new View.OnTouchListener() {
            private float downX, downY;
            private int startX, startY;
            private boolean drag;
            @Override public boolean onTouch(View t, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX(); downY = e.getRawY(); startX = p.x; startY = p.y; drag = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - downX, dy = e.getRawY() - downY;
                        if (!drag && Math.hypot(dx, dy) < slop) return true;
                        drag = true;
                        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
                        int maxY = Math.max(0, (m.heightPixels - size) / 2);
                        p.x = Math.max(0, Math.min(m.widthPixels - size, startX + Math.round(dx)));
                        p.y = Math.max(-maxY, Math.min(maxY, startY + Math.round(dy)));
                        try { wm.updateViewLayout(t, p); } catch (Exception ignored) { }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (drag) sp.edit().putInt("x", p.x).putInt("y", p.y).apply(); else t.performClick();
                        return true;
                }
                return false;
            }
        });
        try { wm.addView(v, p); button = v; } catch (Exception ignored) { }
    }
}
