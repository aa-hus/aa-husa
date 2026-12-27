# Head Unit Bridge

An Android Accessibility Service utility that opens Android Auto settings and automatically starts, toggles, or cycles (**Stop → Pause → Start**) the **Head Unit Server**.

## 1. Enable Android Auto Developer Mode
1. Open **Settings → Connected devices → Connection preferences → Android Auto** (or search for **Android Auto** in Settings).
2. Scroll down to **Version** and tap it **10 times** until Developer Mode unlocks.
3. Confirm the prompt to allow development settings.

## 2. Get the APK

### Option A: Build in the cloud (no Android Studio required)
This project includes `.github/workflows/build-apk.yml`.
1. Create a new GitHub repository and upload the unzipped project files (including the `.github` folder).
2. Open the repository's **Actions** tab and run **Build Android APK**.
3. When the build finishes (~2 minutes), download **HeadUnitBridge-debug-apk** from the run's **Artifacts** section and install `app-debug.apk` on your phone.

### Option B: Build locally in Android Studio
1. Unzip this project and open the folder in **Android Studio**.
2. Wait for Gradle Sync to finish.
3. Connect your Android phone with USB debugging enabled and click **Run** (or **Build → Build Bundle(s) / APK(s) → Build APK(s)**).

## 3. Enable Accessibility Service (Android 13–15)
Because sideloaded apps use restricted settings on modern Android:
1. Open **Settings → Apps → Head Unit Bridge**.
2. Tap the **⋮** menu in the top-right corner and select **Allow restricted settings**.
3. Open **Settings → Accessibility → Installed apps → Head Unit Bridge Automation** and toggle it **On**.

### Fast ADB Alternative
```bash
adb shell settings put secure enabled_accessibility_services com.headunit.bridge/com.headunit.bridge.HeadUnitAccessibilityService
adb shell settings put secure accessibility_enabled 1
```

## 4. Automation Modes
- **Ensure On**: Starts the server if stopped; leaves it running if already on.
- **Toggle**: Starts when stopped, stops when running.
- **Cycle (Off then On)**: If already running, stops the server, pauses **1200 ms**, and starts it again cleanly.

## 5. External Triggers (Tasker / MacroDroid / ADB)
Send any of these broadcast intents:
- `com.headunit.bridge.ACTION_ENSURE_ON`
- `com.headunit.bridge.ACTION_TOGGLE`
- `com.headunit.bridge.ACTION_CYCLE`

Example via ADB:
```bash
adb shell am broadcast -a com.headunit.bridge.ACTION_CYCLE -p com.headunit.bridge
```
