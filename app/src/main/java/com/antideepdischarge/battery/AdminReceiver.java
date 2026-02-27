package com.antideepdischarge.battery;

import android.app.admin.DeviceAdminReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Device Admin receiver.
 * Must be declared in the manifest with the device_admin meta-data resource.
 * Required to call DevicePolicyManager.lockNow() when the battery drops to 15 %.
 */
public class AdminReceiver extends DeviceAdminReceiver {

    @Override
    public void onEnabled(Context context, Intent intent) {
        // Device Admin activated by the user
    }

    @Override
    public void onDisabled(Context context, Intent intent) {
        // Device Admin deactivated – screen lock at 15% will fall back to the
        // permission request dialog on the next trigger.
    }
}
