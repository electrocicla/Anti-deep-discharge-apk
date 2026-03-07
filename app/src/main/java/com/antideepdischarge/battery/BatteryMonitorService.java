package com.antideepdischarge.battery;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.CountDownTimer;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;

/**
 * Persistent foreground service that registers a battery receiver and keeps the
 * app alive in the background.  Android's system will restart this service
 * whenever it is killed thanks to START_STICKY + the BootReceiver.
 */
public class BatteryMonitorService extends Service {

    public static final String CHANNEL_ID        = "battery_protection_channel";
    private static final int   FOREGROUND_ID     = 1001;

    public static final String ACTION_TRIGGER_ALERT_20 = "com.antideepdischarge.battery.action.TRIGGER_ALERT_20";
    public static final String ACTION_TRIGGER_ALERT_15 = "com.antideepdischarge.battery.action.TRIGGER_ALERT_15";
    public static final String ACTION_TRIGGER_ALERT_10 = "com.antideepdischarge.battery.action.TRIGGER_ALERT_10";
    public static final String ACTION_CANCEL_ALERT_10  = "com.antideepdischarge.battery.action.CANCEL_ALERT_10";

    private BatteryReceiver batteryReceiver;
    private CountDownTimer shutdownCountdown;

    private static volatile boolean shutdownCountdownActive;

    // ------------------------------------------------------------------ lifecycle

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        BatteryAlertHelper.ensureAlertChannel(this);
        startForeground(FOREGROUND_ID, buildForegroundNotification());

        // Register the battery-change receiver dynamically so it fires even when
        // the screen is off (static registration misses this on modern Android).
        batteryReceiver = new BatteryReceiver();
        IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
        registerReceiver(batteryReceiver, filter);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && intent.getAction() != null) {
            handleAction(intent.getAction());
        }
        // START_STICKY ensures Android restarts us if it kills us for memory.
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        cancelShutdownCountdown();
        if (batteryReceiver != null) {
            try { unregisterReceiver(batteryReceiver); } catch (Exception ignored) {}
        }
        super.onDestroy();

        // Self-restart: schedule a restart via BootReceiver / alarm approach.
        Intent restart = new Intent(getApplicationContext(), BatteryMonitorService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(restart);
        } else {
            startService(restart);
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ------------------------------------------------------------------ helpers

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Battery Protection",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Monitors battery to prevent deep discharge");
            channel.setShowBadge(false);
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }

    private Notification buildForegroundNotification() {
        Intent openApp = new Intent(this, MainActivity.class);
        int flags = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                ? PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
                : PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent pi = PendingIntent.getActivity(this, 0, openApp, flags);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("Battery Protection Active")
                .setContentText("Watching battery level…  |  Protección de batería activa")
                .setSmallIcon(android.R.drawable.ic_lock_idle_low_battery)
                .setContentIntent(pi)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build();
    }

    public static boolean isShutdownCountdownActive() {
        return shutdownCountdownActive;
    }

    private void handleAction(String action) {
        switch (action) {
            case ACTION_TRIGGER_ALERT_20:
                BatteryAlertHelper.showAlertNotification(
                        this,
                        BatteryAlertHelper.NOTIFICATION_ID_20,
                        "Battery at 20%",
                        "Charge now and recover to 80% to avoid deep discharge damage.",
                        Alert20Activity.class,
                        false,
                        false
                );
                break;

            case ACTION_TRIGGER_ALERT_15:
                BatteryAlertHelper.showAlertNotification(
                        this,
                        BatteryAlertHelper.NOTIFICATION_ID_15,
                        "Battery at 15%",
                        "Critical level reached. Charge now. Screen protection has been activated.",
                        Alert15Activity.class,
                        true,
                        true
                );
                break;

            case ACTION_TRIGGER_ALERT_10:
                BatteryAlertHelper.showAlertNotification(
                        this,
                        BatteryAlertHelper.NOTIFICATION_ID_10,
                        "Battery at 10%",
                        "Critical battery protection countdown started.",
                        Alert10Activity.class,
                        true,
                        true
                );
                startShutdownCountdown();
                break;

            case ACTION_CANCEL_ALERT_10:
                cancelShutdownCountdown();
                BatteryAlertHelper.cancelAlertNotification(this, BatteryAlertHelper.NOTIFICATION_ID_10);
                break;

            default:
                break;
        }
    }

    private void startShutdownCountdown() {
        if (shutdownCountdown != null) {
            return;
        }

        shutdownCountdownActive = true;
        shutdownCountdown = new CountDownTimer(10_000L, 1_000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                // Countdown is also displayed in the full-screen activity when shown.
            }

            @Override
            public void onFinish() {
                shutdownCountdown = null;
                shutdownCountdownActive = false;
                BatteryAlertHelper.executeShutdownProtection(BatteryMonitorService.this);
                BatteryAlertHelper.cancelAlertNotification(
                        BatteryMonitorService.this,
                        BatteryAlertHelper.NOTIFICATION_ID_10
                );
            }
        }.start();
    }

    private void cancelShutdownCountdown() {
        if (shutdownCountdown != null) {
            shutdownCountdown.cancel();
            shutdownCountdown = null;
        }
        shutdownCountdownActive = false;
    }
}
