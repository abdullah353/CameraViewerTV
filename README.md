# CameraViewerTV

Android TV app for viewing Hikvision NVR camera streams with D-pad remote navigation.

## Features

- 🎥 Grid view of all cameras (auto-adjusts: 2x2, 3x3)
- 🎮 D-pad/remote navigation with visual selection
- 📺 Fullscreen mode with high-quality stream
- 🔄 Auto-discovery of cameras from NVR
- 🎬 H.265 & H.264 support via LibVLC
- 🔇 Muted grid view, audio in fullscreen

## Quick Start

### 1. Configure Credentials

Copy the example credentials file:
```bash
cp Credentials.example.kt app/src/main/java/com/home/cameraviewer/data/Credentials.kt
```

Edit `Credentials.kt` with your NVR details:
```kotlin
object Credentials {
    const val USER = "your_username"
    const val PASS = "your_password"
    const val NVR_IP = "192.168.1.100"
}
```

> ⚠️ **Never commit `Credentials.kt` to git** - it's in `.gitignore`

### 2. Build

**Option A: Android Studio**
1. Open project in Android Studio
2. Build → Build APK

**Option B: Command Line**
```bash
# Set Android SDK path
export ANDROID_HOME=/path/to/android-sdk

# Build
./gradlew assembleDebug
```

APK location: `app/build/outputs/apk/debug/app-debug.apk`

### 3. Install on TV (Wireless)

**Enable ADB on TV:**
1. Settings → Device Preferences → About → Press "Build" 7 times
2. Settings → Developer Options → USB Debugging → ON

**Install from computer:**
```bash
# Connect to TV
adb connect <TV-IP>:5555

# Install APK
adb install app/build/outputs/apk/debug/app-debug.apk

# Disconnect and disable debugging
adb disconnect <TV-IP>:5555
```

**Alternative: HTTP download**
```bash
# On your computer - serve APK
cd app/build/outputs/apk/debug
python3 -m http.server 8080

# On TV browser, go to:
# http://<YOUR-COMPUTER-IP>:8080/app-debug.apk
```

## Controls

| Button | Action |
|--------|--------|
| ↑↓←→ | Navigate between cameras |
| OK/Enter | Open camera fullscreen |
| BACK | Return to grid / Exit |

## RTSP URL Format

For Hikvision NVR, channels are numbered:
```
Channel 101 = Camera 1, Main stream (high quality)
Channel 102 = Camera 1, Sub stream (lower bandwidth)
Channel 201 = Camera 2, Main stream
Channel 202 = Camera 2, Sub stream
...
```

The app uses sub-streams for grid view (less bandwidth) and main streams for fullscreen (better quality).

## Troubleshooting

**Camera shows "Offline":**
- Verify NVR IP and credentials in `Credentials.kt`
- Check camera is online in NVR web interface
- Ensure TV is on same network as NVR

**H.265 streams not working:**
- This app uses LibVLC which supports H.265
- If still failing, check NVR codec settings

**App not in launcher:**
- Clear TV launcher cache
- Reboot TV

## Security

- Credentials are stored in `Credentials.kt` (gitignored)
- No data leaves your local network
- Disable Developer Options after installation

## License

MIT
