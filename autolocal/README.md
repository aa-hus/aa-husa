# AutoLocal

Run Android Auto directly on the current phone and automatically start the Head Unit Server via AccessibilityService when needed.

## Project Configuration
- **Package Name:** `dev.autolocal.headunit`
- **Loopback Port:** `127.0.0.1:5277`
- **Video Output:** `1920x1080 @ 160 dpi`
- **Orientation:** `sensorLandscape`

## Build Options

### Option A: Android Studio (Local)
1. Open this unzipped folder in **Android Studio Ladybug (2024.2+)**.
2. Let Gradle sync (JDK 17, compileSdk 35).
3. Connect your Android 8.0+ phone over USB or wireless ADB.
4. Click **Run** to install `AutoLocal`.

### Option B: GitHub Actions (No Local Studio Needed)
1. Push this folder to a GitHub repository.
2. Open the **Actions** tab and run **Build Debug APK**.
3. Download `AutoLocal-debug-apk` from the completed workflow run.

## First-Time Phone Setup
1. Open **Android Auto** in your phone's Settings app.
2. Scroll to **Version** and tap it **10 times** to unlock Developer mode (or allow AutoLocal's auto-unlock toggle).
3. On Android 13+, if sideloaded APKs show *"Restricted setting"* under Accessibility:
   - Open **Settings → Apps → AutoLocal → ⋮ (More options) → Allow restricted settings**.
4. Enable **AutoLocal Server Automation** under **Settings → Accessibility**.
5. Tap **Launch Android Auto** inside AutoLocal. If port `5277` is not already listening, the service opens Android Auto settings, taps **Developer settings → ⋮ → Start head unit server**, returns, and launches the projection screen.

## Notes on AAP Video Decoding
This template provides the full Kotlin app scaffold, AccessibilityService state machine, foreground session service, `MediaCodec` H.264 surface decoder, and loopback socket framer. To complete encrypted TLS projection against stock Android Auto, bundle your loopback TLS client certificate/key pair with `SSLEngine` inside `HeadUnitClient.kt` or pair it with an OpenAuto protocol handler library.
