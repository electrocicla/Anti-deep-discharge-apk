package com.antideepdischarge.battery;

import android.app.Activity;
import android.content.BroadcastReceiver;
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
 *   2. Full-screen/heads-up notification entry point on modern Android.
 *   3. Device-admin / sleep fallback when platform shutdown is not available.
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
        Intent cancelIntent = new Intent(this, BatteryMonitorService.class);
        cancelIntent.setAction(BatteryMonitorService.ACTION_CANCEL_ALERT_10);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(cancelIntent);
        } else {
            startService(cancelIntent);
        }
        BatteryAlertHelper.executeShutdownProtection(this);
        finish();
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
                    Intent cancelIntent = new Intent(Alert10Activity.this, BatteryMonitorService.class);
                    cancelIntent.setAction(BatteryMonitorService.ACTION_CANCEL_ALERT_10);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        startForegroundService(cancelIntent);
                    } else {
                        startService(cancelIntent);
                    }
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
