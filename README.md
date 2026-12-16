# JEEL WIRELESS PC – Universal Device Control

**JEEL WIRELESS PC** is a cross-platform wireless input, remote-control, and receiver ecosystem supporting Android phones, Android tablets, Android TVs, Windows 10/11, Linux (X11 & Wayland), macOS, and Web browsers.

## Repository Structure

- `app/` — Complete Android & Android TV Jetpack Compose APK project (Controller Mode + Receiver Mode + Accessibility Service + Remote IME Keyboard + Bluetooth HID/RFCOMM/BLE + Embedded Web Controller server).
- `receivers/common/jeel_protocol.py` — Shared Python WebSocket/HTTP/mDNS/UDP/Relay/AES-256-GCM receiver core.
- `receivers/windows/` — Windows 10/11 native Win32 `SendInput` receiver + `build_windows.ps1`.
- `receivers/linux/` — Linux `/dev/uinput` (`evdev`) + `xdotool`/`ydotool` receiver + `install_linux.sh`.
- `receivers/macos/` — macOS native Quartz `CGEvent` receiver + `build_macos.sh`.
- `web-controller/` — Responsive HTML/CSS/JavaScript Web Controller (also bundled inside `app/src/main/assets/web_controller/`).
- `relay-server/` — Node.js cross-network WebSocket relay server + `Dockerfile`.
- `BUILD.md` — Build instructions for Android APK, Windows `.exe`, Linux, macOS `.app`, and Relay Server.
- `SETUP_AND_TROUBLESHOOTING.md` — Setup guide, OS restrictions matrix, permissions, and firewall/network troubleshooting.

## Security & Protocol Highlights

1. **HMAC-SHA256 Authentication**: Every controller authenticates using a per-session nonce + timestamp HMAC derived from the 6-digit pairing PIN.
2. **AES-256-GCM Payload Encryption**: Control commands and clipboard payloads are encrypted end-to-end using PBKDF2-HMAC-SHA256 (`10,000` iterations) key derivation.
3. **Host Pairing Approval & Disconnect Controls**: Receivers can require explicit approval before accepting a new controller and can disconnect individual or all controllers at any time.
4. **Consent-Gated Clipboard Sync**: Receiving devices prompt before writing incoming clipboard text when consent is enabled.
