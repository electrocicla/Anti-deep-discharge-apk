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
 * ─── ALERT AT 15 % ────────────────────────────────────────────────────────────
 * Full-screen, non-dismissable warning that LOCKS the screen.
 *
 *  • Uses Device Policy Manager (lockNow) to lock the screen.
 *  • If the app is not yet a Device Admin, a request dialog is shown as fallback.
 *  • The lock is released automatically when:
 *       (a) 1 minute has elapsed, OR
 *       (b) battery level rises to ≥ 40 %
 *  • Back button is disabled while the lock is active.
 */
public class Alert15Activity extends Activity {

    private static final long LOCK_DURATION_MS = 60_000L;   // 1 minute

    private DevicePolicyManager dpm;
    private ComponentName       adminComponent;
    private CountDownTimer      lockTimer;
    private BroadcastReceiver   batteryWatcher;
    private TextView            tvTimer;
    private boolean             unlocked = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        applyWindowFlags();
        setContentView(R.layout.activity_alert15);

        tvTimer         = findViewById(R.id.tv_timer);
        dpm             = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        adminComponent  = new ComponentName(this, AdminReceiver.class);

        setupLanguage();
        lockScreenNow();
        startLockTimer();
        registerBatteryWatcher();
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
            primary.setText(getString(R.string.alert15_es));
            secondary.setText(getString(R.string.alert15_en));
        } else {
            primary.setText(getString(R.string.alert15_en));
            secondary.setText(getString(R.string.alert15_es));
        }
    }

    // ── Lock screen ────────────────────────────────────────────────────────────
    private void lockScreenNow() {
        if (dpm != null && dpm.isAdminActive(adminComponent)) {
            dpm.lockNow();
        } else {
            // Prompt user to activate Device Admin if not already done
            Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent);
            intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Required to lock the screen when battery is critically low.");
            try { startActivity(intent); } catch (Exception ignored) {}
        }
    }

    // ── 1-minute countdown timer ───────────────────────────────────────────────
    private void startLockTimer() {
        lockTimer = new CountDownTimer(LOCK_DURATION_MS, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (!unlocked) {
                    long secs = millisUntilFinished / 1000;
                    String lang = Locale.getDefault().getLanguage();
                    String label = "es".equalsIgnoreCase(lang)
                            ? "Desbloqueo en " + secs + "s"
                            : "Unlocking in " + secs + "s";
                    tvTimer.setText(label);
                }
            }

            @Override
            public void onFinish() {
                if (!unlocked) unlock();
            }
        }.start();
    }

    // ── Battery watcher  ───────────────────────────────────────────────────────
    private void registerBatteryWatcher() {
        batteryWatcher = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int pct   = (int) Math.floor((level * 100.0) / scale);
                if (pct >= 40 && !unlocked) {
                    // Battery high enough – release lock
                    SharedPreferences prefs = getSharedPreferences(
                            BatteryReceiver.PREFS, Context.MODE_PRIVATE);
                    prefs.edit().putBoolean(BatteryReceiver.KEY_ALERT_15, false).apply();
                    unlock();
                }
            }
        };
        registerReceiver(batteryWatcher, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    // ── Unlock / cleanup ───────────────────────────────────────────────────────
    private void unlock() {
        unlocked = true;
        if (lockTimer != null) { lockTimer.cancel(); lockTimer = null; }
        finish();
    }

    @Override
    protected void onDestroy() {
        if (batteryWatcher != null) {
            try { unregisterReceiver(batteryWatcher); } catch (Exception ignored) {}
        }
        if (lockTimer != null) { lockTimer.cancel(); }
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        // Blocked – user cannot dismiss this alert manually
    }
}
