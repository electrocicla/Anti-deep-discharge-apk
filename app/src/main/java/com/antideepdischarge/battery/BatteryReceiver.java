package com.antideepdischarge.battery;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;

/**
 * Listens to every ACTION_BATTERY_CHANGED broadcast and dispatches the
 * appropriate alert workflow when the battery crosses one of the thresholds
 * (20 / 15 / 10 %).
 *
 * Alert logic:
 *   ≤ 10 % → Critical notification + Alert10Activity + shutdown protection
 *   ≤ 15 % → Immediate screen lock + Alert15Activity notification
 *   ≤ 20 % → Charge-now notification + Alert20Activity entry point
 *
 * Each alert is shown only ONCE per discharge cycle.  The flags reset when the
 * battery rises back above the recovery thresholds.
 */
public class BatteryReceiver extends BroadcastReceiver {

    // Recovery thresholds – above these levels the corresponding alert is re-armed
    private static final int RECOVERY_10  = 20;
    private static final int RECOVERY_15  = 40;
    private static final int RECOVERY_20  = 80;

    // SharedPreferences keys
    public static final String PREFS           = "battery_prefs";
    public static final String KEY_ALERT_10    = "alert10_shown";
    public static final String KEY_ALERT_15    = "alert15_shown";
    public static final String KEY_ALERT_20    = "alert20_shown";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!Intent.ACTION_BATTERY_CHANGED.equals(intent.getAction())) return;

        int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        if (level < 0 || scale <= 0) return;

        int pct = (int) Math.floor((level * 100.0) / scale);

        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();

        boolean alert10Shown = prefs.getBoolean(KEY_ALERT_10, false);
        boolean alert15Shown = prefs.getBoolean(KEY_ALERT_15, false);
        boolean alert20Shown = prefs.getBoolean(KEY_ALERT_20, false);

        // ── Reset flags when battery recovers ──────────────────────────────────
        if (pct > RECOVERY_20 && alert20Shown) {
            editor.putBoolean(KEY_ALERT_20, false);
            alert20Shown = false;
            BatteryAlertHelper.cancelAlertNotification(context, BatteryAlertHelper.NOTIFICATION_ID_20);
        }
        if (pct > RECOVERY_15 && alert15Shown) {
            editor.putBoolean(KEY_ALERT_15, false);
            alert15Shown = false;
            BatteryAlertHelper.cancelAlertNotification(context, BatteryAlertHelper.NOTIFICATION_ID_15);
        }
        if (pct > RECOVERY_10 && alert10Shown) {
            editor.putBoolean(KEY_ALERT_10, false);
            alert10Shown = false;
        }
        editor.apply();

        if (pct >= 40 && BatteryMonitorService.isShutdownCountdownActive()) {
            dispatchServiceAction(context, BatteryMonitorService.ACTION_CANCEL_ALERT_10);
            BatteryAlertHelper.cancelAlertNotification(context, BatteryAlertHelper.NOTIFICATION_ID_10);
        }

        // ── Fire alerts (highest priority first) ───────────────────────────────
        if (pct <= 10 && !alert10Shown) {
            prefs.edit().putBoolean(KEY_ALERT_10, true).apply();
            BatteryAlertHelper.cancelAlertNotification(context, BatteryAlertHelper.NOTIFICATION_ID_15);
            BatteryAlertHelper.cancelAlertNotification(context, BatteryAlertHelper.NOTIFICATION_ID_20);
            dispatchServiceAction(context, BatteryMonitorService.ACTION_TRIGGER_ALERT_10);

        } else if (pct <= 15 && !alert15Shown) {
            prefs.edit().putBoolean(KEY_ALERT_15, true).apply();
            BatteryAlertHelper.cancelAlertNotification(context, BatteryAlertHelper.NOTIFICATION_ID_20);
            BatteryAlertHelper.lockDeviceNow(context);
            dispatchServiceAction(context, BatteryMonitorService.ACTION_TRIGGER_ALERT_15);

        } else if (pct <= 20 && !alert20Shown) {
            prefs.edit().putBoolean(KEY_ALERT_20, true).apply();
            dispatchServiceAction(context, BatteryMonitorService.ACTION_TRIGGER_ALERT_20);
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    private void dispatchServiceAction(Context context, String action) {
        Intent serviceIntent = new Intent(context, BatteryMonitorService.class);
        serviceIntent.setAction(action);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(serviceIntent);
        } else {
            context.startService(serviceIntent);
        }
    }
}
