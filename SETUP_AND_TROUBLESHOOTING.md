# Setup, OS Restrictions & Troubleshooting – JEEL WIRELESS PC

## OS Restrictions & Required Permissions Matrix

| Platform | Required Permissions / Setup | Known OS Restrictions |
|---|---|---|
| **Android & Android TV (Controller)** | `CAMERA` (QR scanning), `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`, `BLUETOOTH_ADVERTISE` (Android 12+), `INTERNET` | Bluetooth HID Device Profile (`BluetoothProfile.HID_DEVICE`) requires Android 9+ and OEM firmware support; some budget/TV devices disable the HID device role in their Bluetooth stack. |
| **Android & Android TV (Receiver)** | Foreground Service notification (`POST_NOTIFICATIONS`), **Accessibility Service** (`JEEL Wireless`), and **Input Method** (`JEEL Remote Keyboard`) | Android strictly prohibits third-party apps from injecting touch gestures or keystrokes into other apps without user-enabled AccessibilityService or IME. Media/Volume controls work without Accessibility. |
| **Windows 10 / 11 Receiver** | Allow TCP ports `47891` (WS), `47892` (HTTP Web UI), and UDP `47890` (Discovery) in Windows Defender Firewall | Windows UIPI blocks `SendInput` into elevated (Administrator) windows unless `JEELWindowsReceiver` is also run as Administrator. |
| **Linux Receiver (X11 & Wayland)** | Read/write access to `/dev/uinput` (via `install_linux.sh` `input` group + udev rule), or `xdotool` (X11) / `ydotool` (Wayland) | Wayland compositors prohibit X11-based tools (`xdotool`) from moving the cursor or injecting keys across windows; `/dev/uinput` kernel injection works on both X11 and Wayland. |
| **macOS Receiver** | Grant **Accessibility** and **Input Monitoring** permissions to Terminal / `JEELMacReceiver.app` in *System Settings -> Privacy & Security* | macOS silently drops `CGEventPost` mouse/keyboard events until Accessibility permission is explicitly toggled ON by the user. |
| **Smart TVs (Samsung Tizen, LG webOS, Roku, etc.)** | Same Wi-Fi subnet for SSDP/DIAL discovery | Proprietary Smart TV OSes block unauthenticated third-party remote input unless an official vendor pairing token or companion app is used. JEEL discovers these TVs via SSDP/DIAL and clearly notes compatibility rather than faking unsupported control. For full universal control on TV, install the JEEL APK on Android TV / Google TV or connect via Bluetooth HID where supported. |

## Network Ports Reference

- **UDP `47890`**: LAN device discovery beacon (`JEEL_DISCOVER` / `JEEL_ANNOUNCE`).
- **TCP `47891`**: WebSocket control channel (`ws://` or `wss://`).
- **TCP `47892`**: Embedded HTTP server hosting the Web Controller UI (`http://<ip>:47892`).
- **TCP `8443` (configurable)**: Cross-network Internet Relay (`wss://`).

## Troubleshooting

1. **Discovery finds no devices on Wi-Fi**:
   - Confirm controller and receiver are on the same Wi-Fi subnet and **AP / Client Isolation** is disabled on your router (guest Wi-Fi networks often block multicast/broadcast).
   - Check Windows Firewall / Linux `ufw` for UDP `47890` and TCP `47891`.
   - Use **Manual IP & PIN** or **QR Code Pairing** as an immediate direct fallback.
2. **Controller connects across different networks (4G/5G to Home PC)**:
   - Start the Relay Server (`relay-server/`) behind a `wss://` endpoint.
   - Start the receiver with `--relay-url wss://your-relay-host --relay-room MYROOM` (or tap **Join Relay** in Android Receiver Mode).
   - In Controller Discovery -> **Internet Relay**, enter the same Relay URL, Room Code, and 6-digit PIN.
3. **Bluetooth HID fails to register on Android**:
   - Verify Bluetooth is enabled and `BLUETOOTH_CONNECT` / `BLUETOOTH_ADVERTISE` permissions are granted.
   - If the status reports *Device firmware denied HID_DEVICE registration*, use **Bluetooth RFCOMM** (with the receiver) or **Wi-Fi WebSocket** instead.
4. **"Decryption failed" or "Invalid pairing PIN"**:
   - Regenerate a fresh PIN on the Receiver and re-scan the QR code or re-enter the exact 6-digit PIN.
