package com.antideepdischarge.battery;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;

/**
 * Listens to every ACTION_BATTERY_CHANGED broadcast and fires the appropriate
 * alert activity when the battery crosses one of the thresholds (20 / 15 / 10 %).
 *
 * Alert logic:
 *   ≤ 10 % → Alert10Activity  (10-second countdown then shutdown)
 *   ≤ 15 % → Alert15Activity  (lock screen 1 min or until ≥ 40 %)
 *   ≤ 20 % → Alert20Activity  (full-screen charge-now warning)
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
        }
        if (pct > RECOVERY_15 && alert15Shown) {
            editor.putBoolean(KEY_ALERT_15, false);
            alert15Shown = false;
        }
        if (pct > RECOVERY_10 && alert10Shown) {
            editor.putBoolean(KEY_ALERT_10, false);
            alert10Shown = false;
        }
        editor.apply();

        // ── Fire alerts (highest priority first) ───────────────────────────────
        if (pct <= 10 && !alert10Shown) {
            prefs.edit().putBoolean(KEY_ALERT_10, true).apply();
            launchAlert(context, Alert10Activity.class);

        } else if (pct <= 15 && !alert15Shown) {
            prefs.edit().putBoolean(KEY_ALERT_15, true).apply();
            launchAlert(context, Alert15Activity.class);

        } else if (pct <= 20 && !alert20Shown) {
            prefs.edit().putBoolean(KEY_ALERT_20, true).apply();
            launchAlert(context, Alert20Activity.class);
        }
    }

    // ──────────────────────────────────────────────────────────────────────────
    private void launchAlert(Context context, Class<?> activityClass) {
        Intent i = new Intent(context, activityClass);
        // These flags are mandatory to start an Activity from a non-Activity context
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        context.startActivity(i);
    }
}
