# Anti Deep Discharge – Battery Protection APK

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
[![Platform](https://img.shields.io/badge/Platform-Android%205.0%2B-green.svg)](https://android.com)

## What is this app?

**Anti Deep Discharge** is an Android app designed to help users get more reliable daily
use out of mobile devices that have degraded or problematic batteries. When a phone's
battery is old or damaged, letting it reach 0 % can cause it to fall into **deep discharge**
— a state where the battery can no longer power the device on its own, requiring special
chargers or making the phone permanently unusable.

This app runs as a persistent background service and fires **three escalating alerts**
when your battery is dangerously low, protecting it from deep-discharge damage before
it is too late. On modern Android versions it uses **high-priority notifications / full-screen intents**
instead of forbidden background activity launches, so the protection logic still works on
Android 10+ and apps targeting recent SDK levels. It is especially useful for:

- Older Android phones whose batteries have lost significant capacity.
- Devices used as secondary phones, clocks, or fixed installations.
- Any phone that tends to die unexpectedly due to battery health issues.

---

## Alert summary

| Level | What happens |
|-------|-------------|
| **20 %** | Full-screen warning in device language + other language: *"Charge to 80 % for better battery life safety"* |
| **15 %** | Full-screen lock for **1 minute OR until battery ≥ 40 %**: *"RISK OF DEEP BATTERY DISCHARGE"* |
| **10 %** | Full-screen **10-second countdown** → phone shuts down to protect battery |

All messages are shown in **English AND Spanish** (primary language = device locale).

On Android 10+ / recent target SDKs, the alert entry point is delivered through a
notification or full-screen intent because Android blocks direct activity launches from
background services and broadcast receivers.

---

## Modern Android behavior

Recent Android versions do **not** allow apps to open arbitrary activities directly from a
background `BroadcastReceiver` or `Service`. This project therefore uses the following runtime model:

- `BatteryReceiver` detects the threshold crossing.
- `BatteryMonitorService` posts a high-priority battery alert notification.
- At **15 %**, the app also attempts to **lock the device immediately** if Device Admin is active.
- At **10 %**, the app starts a **service-side fallback countdown**, so protection still runs even if
    the alert UI is not shown by the system.

This makes the low-battery protections much more reliable on Android 10+ and `targetSdk 34` builds.

---

## APK location

After building the project the compiled APK file is located at:

```
app/build/outputs/apk/debug/app-debug.apk
```

This is the path **relative to the project root**. You can sideload it on any Android 5.0+
device by enabling *"Install from unknown sources"* in Settings and opening the file.

> **Note:** The `build/` folder is excluded from version control (`.gitignore`). You must
> build the project yourself to obtain the APK — see the *How to build the APK* section below.

---

## How to build the APK

### Requirements
- [Android Studio](https://developer.android.com/studio) (Hedgehog / Iguana or newer), OR
- JDK 17 + Android SDK (command-line tools)

### Option A – Android Studio (recommended)

1. Open Android Studio → **File → Open** → select this folder.
2. Wait for Gradle sync to finish.
3. Build → **Build Bundle(s) / APK(s) → Build APK(s)**.
4. The signed debug APK is at:
   `app/build/outputs/apk/debug/app-debug.apk`

### Option B – Command line (Linux / macOS / WSL)

```bash
# Make gradlew executable (Linux/Mac only)
chmod +x gradlew

# Build debug APK
./gradlew assembleDebug
```

On **Windows PowerShell**:
```powershell
.\gradlew assembleDebug
```

The APK will be at `app\build\outputs\apk\debug\app-debug.apk`.

---

## First-run setup (REQUIRED after installing)

The app walks you through three setup steps in its main screen:

| Step | Why it's needed |
|------|----------------|
| **Grant Overlay Permission** | Allows alert screens to show above the lock screen |
| **Activate Device Admin** | Enables `lockNow()` call at 15 % battery |
| **Disable Battery Optimisation** | Stops Android from killing the background service |
| **Allow Notifications** | Required on Android 13+ so urgent battery alerts can appear |

Without these steps the app will still run, but:
- Screen lock at 15 % will only *request* admin instead of locking immediately.
- The service may be stopped by the OS on some devices.
- Urgent alerts may be hidden if notifications are denied.

---

## Shutdown at 10 % – device compatibility

The 10 % shutdown uses the following strategy in order:

1. **Root shell** – `su -c "reboot -p"` (rooted devices only — most MIUI / LineageOS)
2. **System shutdown intent** – `ACTION_REQUEST_SHUTDOWN` (some OEM ROMs / system-signed builds)
3. **Screen lock** – `DevicePolicyManager.lockNow()` (Device Admin fallback)
4. **Screen sleep** – `PowerManager.goToSleep()` (best-effort hidden API fallback)

On non-rooted stock Android the phone will go to deep sleep / lock screen rather than
actually power off (Android restricts shutdown to system apps). The screen-off state still
protects the battery from further drain.

To improve reliability, the 10 % path also starts a **service-side 10-second fallback countdown**.
If the battery recovers to **≥ 40 %**, the countdown is cancelled and the alert flags are reset.

---

## Permissions explained

| Permission | Purpose |
|-----------|---------|
| `FOREGROUND_SERVICE` | Keep monitoring service alive |
| `RECEIVE_BOOT_COMPLETED` | Auto-start after reboot |
| `SYSTEM_ALERT_WINDOW` | Show alerts above lock screen |
| `BIND_DEVICE_ADMIN` | Lock screen at 15 % |
| `WAKE_LOCK` | Prevent CPU sleeping mid-alert |
| `SHUTDOWN` / `REBOOT` | Shutdown at 10 % (system/root only) |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Keep service alive |
| `POST_NOTIFICATIONS` | Android 13+ urgent battery alerts and foreground notification |

---

## Project structure

```
app/src/main/
├── AndroidManifest.xml
├── java/com/antideepdischarge/battery/
│   ├── MainActivity.java          ← Setup launcher UI
│   ├── BatteryMonitorService.java ← Persistent foreground service
│   ├── BatteryReceiver.java       ← Handles ACTION_BATTERY_CHANGED thresholds
│   ├── BatteryAlertHelper.java    ← Shared alert notification / lock / shutdown helpers
│   ├── Alert20Activity.java       ← 20 % full-screen warning
│   ├── Alert15Activity.java       ← 15 % lock-screen alert
│   ├── Alert10Activity.java       ← 10 % countdown + shutdown
│   ├── AdminReceiver.java         ← Device Admin receiver
│   └── BootReceiver.java          ← Auto-start on boot
└── res/
    ├── layout/                    ← UI layouts for all screens
    ├── values/                    ← strings, colors, themes
    ├── drawable/                  ← vector icons + countdown circle
    └── xml/device_admin.xml       ← Device Admin policy declaration
```

---

## License

This project is licensed under the [MIT License](LICENSE).

