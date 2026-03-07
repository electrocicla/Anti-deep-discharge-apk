package com.antideepdischarge.battery;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

/**
 * Shared utilities for critical battery alerts.
 *
 * Modern Android blocks arbitrary activity launches from background services and
 * broadcast receivers, so the app uses high-priority notifications (optionally
 * with full-screen intents) as the safe entry point for alert activities.
 */
public final class BatteryAlertHelper {

    public static final String ALERT_CHANNEL_ID = "battery_alert_channel";

    public static final int NOTIFICATION_ID_20 = 1020;
    public static final int NOTIFICATION_ID_15 = 1015;
    public static final int NOTIFICATION_ID_10 = 1010;

    private BatteryAlertHelper() {
        // Utility class
    }

    public static void ensureAlertChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    ALERT_CHANNEL_ID,
                    "Critical Battery Alerts",
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Urgent alerts for anti deep-discharge protection");
            channel.enableLights(true);
            channel.enableVibration(true);
            channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);

            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.createNotificationChannel(channel);
            }
        }
    }

    public static void showAlertNotification(
            Context context,
            int notificationId,
            String title,
            String message,
            Class<?> activityClass,
            boolean fullScreen,
            boolean ongoing
    ) {
        ensureAlertChannel(context);

        Intent alertIntent = new Intent(context, activityClass);
        alertIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        int pendingIntentFlags = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M)
                ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                : PendingIntent.FLAG_UPDATE_CURRENT;

        PendingIntent alertPendingIntent = PendingIntent.getActivity(
                context,
                notificationId,
                alertIntent,
                pendingIntentFlags
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_low_battery)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(alertPendingIntent)
                .setAutoCancel(!ongoing)
                .setOngoing(ongoing);

        if (fullScreen) {
            builder.setFullScreenIntent(alertPendingIntent, true);
        }

        NotificationManagerCompat.from(context).notify(notificationId, builder.build());
    }

    public static void cancelAlertNotification(Context context, int notificationId) {
        NotificationManagerCompat.from(context).cancel(notificationId);
    }

    public static boolean lockDeviceNow(Context context) {
        try {
            DevicePolicyManager dpm =
                    (DevicePolicyManager) context.getSystemService(Context.DEVICE_POLICY_SERVICE);
            ComponentName adminComponent = new ComponentName(context, AdminReceiver.class);
            if (dpm != null && dpm.isAdminActive(adminComponent)) {
                dpm.lockNow();
                return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    public static void executeShutdownProtection(Context context) {
        if (tryRootShutdown()) return;

        try {
            Intent shutdown = new Intent("android.intent.action.ACTION_REQUEST_SHUTDOWN");
            shutdown.putExtra("android.intent.extra.KEY_CONFIRM", false);
            shutdown.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(shutdown);
            return;
        } catch (Exception ignored) {
        }

        if (lockDeviceNow(context)) {
            return;
        }

        try {
            PowerManager pm = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                java.lang.reflect.Method method = pm.getClass().getMethod("goToSleep", long.class);
                method.invoke(pm, System.currentTimeMillis());
            }
        } catch (Exception ignored) {
        }
    }

    private static boolean tryRootShutdown() {
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"su", "-c", "reboot -p"});
            process.waitFor();
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }
}