# Build Instructions – JEEL WIRELESS PC

## 1. Android & Android TV APK (`app/`)

1. Ensure JDK 17+ and Android SDK (API 36) are installed.
2. Build Debug APK:
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Output: `app/build/outputs/apk/debug/app-debug.apk`
3. Build Release APK / AAB (configure signing keystore environment variables `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`):
   ```bash
   ./gradlew :app:assembleRelease
   ./gradlew :app:bundleRelease
   ```
4. Run unit & Robolectric tests:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
   The single APK automatically supports Android Smartphones, Android Tablets, and Android Smart TVs (`LEANBACK_LAUNCHER`).

## 2. Windows 10 / 11 Receiver (`receivers/windows/`)

1. Install Python 3.11+ on Windows.
2. Run directly:
   ```powershell
   cd receivers\windows
   pip install -r requirements.txt
   python jeel_windows_receiver.py
   ```
3. Or build standalone `.exe`:
   ```powershell
   .\build_windows.ps1
   ```
   Output: `receivers\windows\dist\JEELWindowsReceiver.exe`

## 3. Linux Receiver (`receivers/linux/`)

1. Install Python 3.10+ and optional fallbacks (`xdotool`, `xclip`, `wl-clipboard`, `playerctl`, `pulseaudio-utils`):
   ```bash
   cd receivers/linux
   chmod +x install_linux.sh
   ./install_linux.sh
   python3 jeel_linux_receiver.py
   ```

## 4. macOS Receiver (`receivers/macos/`)

1. Install Python 3.11+ (Xcode Command Line Tools recommended):
   ```bash
   cd receivers/macos
   pip3 install -r requirements.txt
   python3 jeel_macos_receiver.py
   ```
2. Or build `.app` bundle:
   ```bash
   chmod +x build_macos.sh
   ./build_macos.sh
   ```

## 5. Internet Relay Server (`relay-server/`)

1. Using Node.js 18+:
   ```bash
   cd relay-server
   npm install
   PORT=8443 node server.js
   ```
2. Or with Docker:
   ```bash
   docker build -t jeel-relay ./relay-server
   docker run -d -p 8443:8443 jeel-relay
   ```
   Place Caddy, Nginx, or Cloud Run in front of the relay server to terminate TLS (`wss://`).

## 6. Web-Based Controller (`web-controller/`)

The Web Controller is automatically served on `http://<RECEIVER_IP>:47892` whenever any Android, Windows, Linux, or macOS receiver is running. You can also serve `web-controller/` from any static HTTPS host.
