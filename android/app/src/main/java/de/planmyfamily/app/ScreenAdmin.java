package de.planmyfamily.app;

import android.app.admin.DeviceAdminReceiver;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;

/** Geräteadministrator nur mit dem Recht „Bildschirm sperren“: Anders darf eine App das Display nicht ausschalten. */
public class ScreenAdmin extends DeviceAdminReceiver {
    static ComponentName name(Context c) { return new ComponentName(c, ScreenAdmin.class); }

    static DevicePolicyManager dpm(Context c) { return (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE); }

    static boolean active(Context c) { return dpm(c) != null && dpm(c).isAdminActive(name(c)); }
}
