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
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

import java.util.Locale;

/**
 * ─── ALERT AT 20 % ────────────────────────────────────────────────────────────
 * Full-screen warning asking the user to charge to 80 % for better battery life.
 * Language auto-detected from device locale; both ES and EN are always shown.
 * Dismissed by the user pressing a button or when battery rises above 80 %.
 */
public class Alert20Activity extends Activity {

    private BroadcastReceiver batteryWatcher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Show above lock screen and turn screen on
        applyWindowFlags();
        setContentView(R.layout.activity_alert20);

        setupLanguage();
        setupDismissButton();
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
        String lang = Locale.getDefault().getLanguage();   // e.g. "es", "en"

        TextView primary   = findViewById(R.id.tv_primary_message);
        TextView secondary = findViewById(R.id.tv_secondary_message);

        if ("es".equalsIgnoreCase(lang)) {
            primary.setText(getString(R.string.alert20_es));
            secondary.setText(getString(R.string.alert20_en));
        } else {
            primary.setText(getString(R.string.alert20_en));
            secondary.setText(getString(R.string.alert20_es));
        }
    }

    // ── Dismiss button ─────────────────────────────────────────────────────────
    private void setupDismissButton() {
        Button btn = findViewById(R.id.btn_dismiss);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
    }

    // ── Battery watcher: dismiss when battery ≥ 80 % ──────────────────────────
    private void registerBatteryWatcher() {
        batteryWatcher = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
                int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                int pct = (int) Math.floor((level * 100.0) / scale);
                if (pct >= 80) {
                    // Battery reached 80% – reset the alert flag and close
                    SharedPreferences prefs = getSharedPreferences(
                            BatteryReceiver.PREFS, Context.MODE_PRIVATE);
                    prefs.edit().putBoolean(BatteryReceiver.KEY_ALERT_20, false).apply();
                    finish();
                }
            }
        };
        registerReceiver(batteryWatcher, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
    }

    @Override
    protected void onDestroy() {
        if (batteryWatcher != null) {
            try { unregisterReceiver(batteryWatcher); } catch (Exception ignored) {}
        }
        super.onDestroy();
    }

    // Prevent back-button dismissal so the user must press the button
    @Override
    public void onBackPressed() {
        // intentionally blocked
    }
}
