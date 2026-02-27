package com.antideepdischarge.battery;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.WindowManager;
import android.widget.TextView;

import java.util.Locale;

/**
 * ─── ALERT AT 10 % ────────────────────────────────────────────────────────────
 * Full-screen, non-dismissable shutdown countdown.
 *
 *  • Shows a 10-second countdown in the device language (+ the other language).
 *  • After the countdown the app attempts to shut down the device using every
 *    available technique (root / system broadcast / goToSleep fallback).
 *  • If the user connects a charger during the countdown and reaches ≥ 40 %,
 *    the shutdown is cancelled.
 *
 * ── Shutdown strategy ──────────────────────────────────────────────────────────
 *   1. Root shell:  su -c "reboot -p"
 *      Works on rooted devices (most custom-ROM devices).
 *   2. System broadcast: android.intent.action.ACTION_REQUEST_SHUTDOWN
 *      Works on some OEM ROMs when the app holds SHUTDOWN permission.
 *   3. PowerManager.goToSleep() – puts screen off / deep sleep on non-root devices.
 *   The device owner/admin lockNow() is also called as a last resort.
 */
public class Alert10Activity extends Activity {

    private static final int    COUNTDOWN_SECONDS = 10;
    private static final long   TICK_MS           = 1000L;

    private CountDownTimer    countdownTimer;
    private BroadcastReceiver batteryWatcher;
    private TextView          tvCountdown;
    private boolean           cancelled = false;

    // ────────────────────────────────────────────────────────────────── onCreate
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        applyWindowFlags();
        setContentView(R.layout.activity_alert10);

        tvCountdown = findViewById(R.id.tv_countdown);

        setupLanguage();
        registerBatteryWatcher();
        startCountdown();
    }

    // ── Window flags ───────────────────────────────────────────────────────────
    private void applyWindowFlags() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
                        | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        );
    }

    // ── Language detection ─────────────────────────────────────────────────────
    private void setupLanguage() {
        String lang = Locale.getDefault().getLanguage();

        TextView primary   = findViewById(R.id.tv_primary_message);
        TextView secondary = findViewById(R.id.tv_secondary_message);

        if ("es".equalsIgnoreCase(lang)) {
            primary.setText(getString(R.string.alert10_es));
            secondary.setText(getString(R.string.alert10_en));
        } else {
            primary.setText(getString(R.string.alert10_en));
            secondary.setText(getString(R.string.alert10_es));
        }
    }

    // ── 10-second countdown ────────────────────────────────────────────────────
    private void startCountdown() {
        countdownTimer = new CountDownTimer(COUNTDOWN_SECONDS * TICK_MS, TICK_MS) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (cancelled) { cancel(); return; }
                int secs = (int) Math.ceil(millisUntilFinished / 1000.0);
                tvCountdown.setText(String.valueOf(secs));
            }

            @Override
            public void onFinish() {
                if (!cancelled) shutdownDevice();
            }
        }.start();
    }

    // ── Shutdown ───────────────────────────────────────────────────────────────
    @SuppressWarnings("deprecation")
    private void shutdownDevice() {
        // ── Strategy 1: Root shutdown ──────────────────────────────────────────
        if (tryRootShutdown()) return;

        // ── Strategy 2: System broadcast (works on some OEM / system-signed apps)
        try {
            Intent shutdown = new Intent("android.intent.action.ACTION_REQUEST_SHUTDOWN");
            shutdown.putExtra("android.intent.extra.KEY_CONFIRM", false);
            shutdown.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(shutdown);
            return;
        } catch (Exception ignored) {}

        // ── Strategy 3: Device Admin lockNow (locks screen on all admin-enabled devices)
        try {
            DevicePolicyManager dpm =
                    (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
            ComponentName admin = new ComponentName(this, AdminReceiver.class);
            if (dpm != null && dpm.isAdminActive(admin)) {
                dpm.lockNow();
                return;
            }
        } catch (Exception ignored) {}

        // ── Strategy 4: Hide activity and turn off screen via reflection (hidden API)
        try {
            android.os.PowerManager pm =
                    (android.os.PowerManager) getSystemService(POWER_SERVICE);
            if (pm != null) {
                java.lang.reflect.Method m = pm.getClass()
                        .getMethod("goToSleep", long.class);
                m.invoke(pm, System.currentTimeMillis());
            }
        } catch (Exception ignored) {}

        finish();
    }

    // Returns true if the root command was dispatched successfully
    private boolean tryRootShutdown() {
        try {
            Process p = Runtime.getRuntime().exec(new String[]{"su", "-c", "reboot -p"});
            p.waitFor();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ── Battery watcher: cancel if phone is charged in time ───────────────────
    private void registerBatteryWatcher() {
        batteryWatcher = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int pct   = (int) Math.floor((level * 100.0) / scale);
                if (pct >= 40 && !cancelled) {
                    cancelled = true;
                    if (countdownTimer != null) countdownTimer.cancel();
                    SharedPreferences prefs = getSharedPreferences(
                            BatteryReceiver.PREFS, Context.MODE_PRIVATE);
                    prefs.edit()
                            .putBoolean(BatteryReceiver.KEY_ALERT_10, false)
                            .putBoolean(BatteryReceiver.KEY_ALERT_15, false)
                            .apply();
                    finish();
                }
            }
        };
        registerReceiver(batteryWatcher, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    // ────────────────────────────────────────────────────────────────── cleanup
    @Override
    protected void onDestroy() {
        if (batteryWatcher != null) {
            try { unregisterReceiver(batteryWatcher); } catch (Exception ignored) {}
        }
        if (countdownTimer != null) countdownTimer.cancel();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // Blocked – shutdown cannot be cancelled via back button
    }
}
