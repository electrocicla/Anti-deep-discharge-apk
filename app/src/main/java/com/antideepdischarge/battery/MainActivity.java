package com.antideepdischarge.battery;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Launcher activity.
 *
 * Guides the user through the one-time setup steps required for the app to
 * work correctly:
 *   1. Start the background monitoring service.
 *   2. Grant SYSTEM_ALERT_WINDOW (Draw Over Other Apps) – needed on Android 6+.
 *   3. Activate this app as a Device Administrator    – needed to lock screen at 15%.
 *   4. Disable battery optimisation                  – prevents service from being killed.
 *
 * After setup the user can close the launcher; protection runs in the background.
 */
public class MainActivity extends Activity {

    private static final int REQUEST_ADMIN = 77;

    private DevicePolicyManager dpm;
    private ComponentName       adminComponent;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dpm            = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        adminComponent = new ComponentName(this, AdminReceiver.class);

        startMonitoringService();

        Button btnOverlay = findViewById(R.id.btn_overlay);
        Button btnAdmin   = findViewById(R.id.btn_admin);
        Button btnBatOpt  = findViewById(R.id.btn_battery_opt);

        updateStatusLabels();

        btnOverlay.setOnClickListener(v -> requestOverlayPermission());
        btnAdmin.setOnClickListener(v   -> requestDeviceAdmin());
        btnBatOpt.setOnClickListener(v  -> requestIgnoreBatteryOptimizations());
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateStatusLabels();
    }

    // ── Start / restart foreground service ────────────────────────────────────
    private void startMonitoringService() {
        Intent svc = new Intent(this, BatteryMonitorService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(svc);
        } else {
            startService(svc);
        }
    }

    // ── SYSTEM_ALERT_WINDOW permission ─────────────────────────────────────────
    private void requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && !Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } else {
            Toast.makeText(this, "Overlay permission already granted ✓", Toast.LENGTH_SHORT).show();
        }
    }

    // ── Device Admin ───────────────────────────────────────────────────────────
    private void requestDeviceAdmin() {
        if (dpm.isAdminActive(adminComponent)) {
            Toast.makeText(this, "Device Admin already active ✓", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
        intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent);
        intent.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Anti-Deep-Discharge needs Device Admin to lock your screen " +
                "when the battery drops to 15 % to prevent deep discharge damage.");
        startActivityForResult(intent, REQUEST_ADMIN);
    }

    // ── Battery optimisation whitelist ─────────────────────────────────────────
    private void requestIgnoreBatteryOptimizations() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName()));
            try {
                startActivity(intent);
            } catch (Exception e) {
                // Some devices don't support this intent directly
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
        } else {
            Toast.makeText(this, "Not required on this Android version.", Toast.LENGTH_SHORT).show();
        }
    }

    // ── Update status indicators ───────────────────────────────────────────────
    private void updateStatusLabels() {
        TextView tvService = findViewById(R.id.tv_service_status);
        TextView tvOverlay = findViewById(R.id.tv_overlay_status);
        TextView tvAdmin   = findViewById(R.id.tv_admin_status);

        tvService.setText("✅ Background service running");

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            tvOverlay.setText(Settings.canDrawOverlays(this)
                    ? "✅ Overlay permission: GRANTED"
                    : "⚠️  Overlay permission: NOT GRANTED – tap button above");
        } else {
            tvOverlay.setText("✅ Overlay permission: N/A (Android < 6)");
        }

        tvAdmin.setText(dpm.isAdminActive(adminComponent)
                ? "✅ Device Admin: ACTIVE"
                : "⚠️  Device Admin: INACTIVE – tap button above");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_ADMIN) updateStatusLabels();
    }
}
