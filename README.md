<p align="center">
  <img src="assets/glassport-icon-512.png" alt="GlassPort" width="112" />
</p>

# GlassPort

**[⬇ Download APK (GitHub Releases)](https://github.com/fanzhh/mac-remote-android/releases/latest)** · [中文文档](README.zh.md) · [Website](https://glassport.devlabsapp.com/)

**100% free & open source (GPLv3)** Android client for macOS built-in Screen Sharing — **zero install on the Mac**, a phone-fitted **Apple Virtual Display with Retina HiDPI 2x** by default, precision touchpad with on-screen mouse L/R buttons, opt-in two-way clipboard sync (off by default), low-latency direct mode over LAN/Tailscale, SSH tunneling, hardware keyboard support, picture-in-picture, and a **5-language UI (English, 中文, 日本語, 한국어, العربية RTL)**.

<p align="center">
  <img src="docs/media/glassport-virtual-display.jpg" alt="GlassPort virtual display fitted to the phone screen" width="360" />
</p>
<!-- TODO: comparison image — plain VNC mirroring the Mac physical display (large black bars, tiny text) vs GlassPort virtual display + Retina 2x (fills the phone screen, sharp and tappable) -->

- Website / Download: https://glassport.devlabsapp.com/
- Package ID: `com.fanzhh.glassport`
- Version: `0.1.1` (`versionCode = 2`, see [CHANGELOG.md](CHANGELOG.md))
- License: **GNU GPLv3** (100% free & open source, no ads, no tracking)
- Author: `fanzhh@gmail.com`
- Min Android: Android 8.0 (API 26), Target API 35
- Stack: Kotlin + Jetpack Compose (Material 3) + custom RFB client + sshj

> Early-stage software (v0.1.1). No audio, no file transfer yet. Compatibility reports across phone models, foldables, and macOS versions are very welcome as GitHub issues.

## Features

| Capability | Status | Notes |
| --- | --- | --- |
| macOS Screen Sharing (RFB/ARD) | Supported | RFB 3.3 / 3.7 / 3.8; Raw, CopyRect, DesktopSize, ZRLE encodings |
| Apple account authentication | Supported | Security type 30 (DH + MD5 + AES-128-ECB), wire-compatible with libvncclient's `HandleARDAuth` |
| VNC password authentication | Supported | Classic 16-byte DES challenge/response |
| No authentication | Supported | Only for servers that explicitly allow it |
| SSH encrypted tunnel | Supported | Password / private-key auth, local port forwarding; host key pinned via TOFU |
| Bonjour discovery | Supported | `_rfb._tcp.`; manual address/port also supported; no auto-scan on launch |
| Host reachability check | Supported | Parallel TCP probe of saved hosts on launch and manual refresh; unreachable hosts are greyed out, long-press still opens their config |
| Touchpad mode | Supported | One finger moves the cursor, tap = left click, two-finger tap = right click, two-finger scroll, pinch to zoom |
| Direct touch mode | Supported | Tap where you want to click, drag to press-and-drag; two-finger scroll / right click |
| Fit / zoom / pan | Supported | Fit to screen, zoom in/out, pan within the canvas |
| On-screen keyboard toolbar | Supported | Type with your system IME; a bar above the keyboard offers ⌃⌥⌘⇧, Esc/Tab/arrows/⌫/⏎ and a shortcut panel; can be collapsed |
| Chinese text input channel | Supported | By default sent via an SSH session writing the Mac clipboard; per-host option to use the in-connection RFB clipboard instead (experimental) |
| Hardware keyboard | Supported | Full key mapping with modifier reference counting; system-level combos are not intercepted |
| Text input (incl. Chinese) | Supported | Text committed by the IME goes straight to the Mac's focused field; Chinese and emoji are pasted as a whole via the configured channel |
| Clipboard sync | Supported, **off by default** | Two-way text sync; enable it manually in-session or in Settings |
| View-only mode | Supported | Watch without sending mouse/keyboard events |
| Picture-in-picture | Supported | Enters automatically when leaving the app (can be disabled), or manually |
| Keep screen on / immersive | Supported | Toggleable in Settings |
| Multiple host profiles | Supported | Name, address, port, auth method, SSH, view-only |
| Encrypted credential storage | Supported | Android Keystore AES-GCM, `allowBackup=false` |

Not yet implemented: file transfer, cloud sync, Shortcuts integration, Tailscale directory, multi-display switching, audio, image/file clipboard, external mouse buttons and wheel.

## Preparing your Mac

1. Open **System Settings → General → Sharing → Screen Sharing**, turn it on, and use ⓘ to choose which users may connect.
2. For "Mac login account" authentication, use the Mac's **local account short name** as the username and the login password as the password.
3. For "VNC password", tick "VNC viewers may control screen with password" under the Screen Sharing computer settings and set a password.
4. For the SSH tunnel, also turn on **System Settings → General → Sharing → Remote Login**.
5. Make sure the Mac firewall allows Screen Sharing and Remote Login, and that phone and Mac are on the same LAN (or a routable network).

> macOS Screen Sharing listens on **5900/tcp** by default; SSH on **22/tcp**.

## Install & build

### Install directly

Download the latest signed APK from [Releases](../../releases), or install with ADB:

```bash
adb install -r app/build/outputs/apk/release/app-release.apk
```

### Build from source

Requirements:

- JDK 17 or newer (developed with JDK 21)
- Android SDK Platform 35, Build-Tools 35.0.0
- Gradle is fetched by the wrapper (8.10.2)

```bash
# Create local.properties in the project root pointing at your SDK
echo "sdk.dir=/path/to/Android/Sdk" > local.properties

./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

### Release signing

Create `keystore.properties` in the project root (git-ignored; never commit it):

```properties
storeFile=/absolute/path/to/glassport-release.jks
storePassword=your_store_password
keyAlias=glassport
keyPassword=your_key_password
```

Alternatively pass `GLASSPORT_KEYSTORE_PATH`, `GLASSPORT_KEYSTORE_PASSWORD`, `GLASSPORT_KEY_ALIAS`, `GLASSPORT_KEY_PASSWORD` as environment variables (GitHub Actions release builds read `GLASSPORT_KEYSTORE_BASE64` plus the three password/alias secrets from repository Secrets).

Outputs:
- Release (R8-minified): `app/build/outputs/apk/release/app-release.apk`
- Debug: `app/build/outputs/apk/debug/app-debug.apk`

## Usage

1. Open the app. The first time you enter "Nearby computers" it asks for the Nearby Wi-Fi devices permission (Android 13+) or Location (Android 12 and below) for Bonjour discovery.
2. Tap a discovered Mac, or tap "Add computer" and enter address/port manually.
3. Pick an authentication method:
   - **Auto**: prefers Apple authentication (type 30) when a Mac username and password are present, otherwise tries the VNC password;
   - **Mac account**: local account short name + login password;
   - **VNC password**: password only;
   - **None**: when the server allows it.
4. For untrusted networks or the public internet, enable the **SSH tunnel**, fill in SSH host/port/user, and choose password or private key (importable from a file).
5. Sessions start in **touchpad mode** by default, with translucent **mouse left/right buttons** pinned at the bottom (tap and press-drag both work) and a **system keyboard** button on the right. Expand the right control bar to switch to direct touch, view-only, zoom, refresh, or picture-in-picture.
6. Move the cursor or tap a text field on the Mac first, then tap the keyboard button to open your IME. Committed text goes to the Mac's current focus; a control bar above the keyboard provides Esc/Tab/arrows/⌫/⏎ and ⌃⌥⌘⇧ and can be collapsed. With an empty draft, IME backspace/enter are passed through to the Mac. Text is sent immediately by default; tap "Stage" to compose a longer draft first, then "Send". When the keyboard opens, the remote picture pans at the same scale to center your last tap; closing it restores the view. Drafts survive disconnects and send failures. Chinese and emoji go through a separate out-of-band SSH clipboard channel by default; per host you can switch the "Chinese input channel" to the RFB clipboard (experimental).

### Phone display & connection rate

The remote picture is letterboxed to fit the phone window. The receive-rate readout shows how much data the session is receiving; on a static screen it may approach zero. Standard Screen Sharing keeps the Mac's framebuffer size; phone-side zoom only affects display.

The **Mac virtual display (experimental)** lets a session render at its own size with Retina HiDPI 2x sharpness while the Mac's physical screen keeps its current mode. Connect with a Mac login account to enable it per host: on LAN or Tailscale (already WireGuard-encrypted) you can turn SSH off for direct mode and lower latency further; on the public internet, keep the SSH tunnel on. It starts at the lowest-bandwidth tier and adapts across tiers with screen activity; the "Display & sharpness" panel switches **Retina HiDPI 2x** and the **default reading zoom (1.0x / 1.6x / 2.0x)** to help with text-dense screens on slab phones. The actual size is whatever the Mac negotiates.

### Networking & multiple addresses

Save the same Mac as multiple records: a LAN address at home (e.g. `192.168.1.20:5900`), a Tailscale address on the road (e.g. `100.x.y.z:5900`), or a public forwarded address. On launch and manual refresh the app probes saved hosts' ports in parallel (about 0.8 s timeout on LAN, 2.5 s elsewhere) and marks each host online/offline. Offline hosts are greyed out and tapping them does not connect; long-press still opens the config. Tap the record that is online.

Which address to use is your call: the app never rewrites host configs and does not run Bonjour scans on launch. If phone and Mac can only meet through a Tailscale DERP relay (no direct path), each SSH round trip can take seconds and frame intervals grow accordingly — that is a network-path property, not app logic. A shared LAN or a direct hole-punched path cuts latency dramatically.

### Gestures

| Gesture | Touchpad mode | Direct mode |
| --- | --- | --- |
| One-finger move | Move remote cursor | — |
| One-finger tap | Left click | Left click at tap position |
| One-finger drag | — | Press and drag |
| Two-finger tap | Right click | Right click |
| Two-finger swipe | Vertical scroll wheel when fitted; pan when zoomed | Vertical scroll wheel when fitted; pan when zoomed |
| Pinch | Zoom picture | Zoom picture |

## Security notes

- Host passwords, SSH passwords, private keys and passphrases are encrypted with an AES-GCM key in the Android Keystore before being written to local config; app backup is disabled.
- SSH host keys use **TOFU (trust on first use)**: the SHA-256 fingerprint is recorded on first connection and a later mismatch aborts the connection. If you genuinely reinstalled macOS, delete the computer on the home screen and re-add it to trust the new fingerprint.
- Plain RFB does not encrypt the picture or input (VNC password auth only protects the handshake). On public Wi-Fi or the internet, always enable the SSH tunnel.
- Apple authentication (type 30) protects credential transport but not the subsequent session; SSH is still recommended.
- Clipboard sync is **off by default**; turn it on manually only if you want text copied on one side to appear on the other.

## Known limitations

- One desktop per session. The Mac virtual display is experimental.
- No file transfer, cloud sync, Shortcuts integration, or Tailscale directory.
- Clipboard sync covers text only, not images or files, and is off by default.
- No audio.
- External mouse buttons/wheel are not handled (external keyboards work).
- v0.1.0 was verified on a real Android device connecting over SSH to hosts using Mac login-account authentication.
- Picture-in-picture behavior depends on Android version and vendor customization.
- No self-signed TLS / gateway relay support (this implementation connects to RFB directly or through an SSH tunnel).

## Project layout

```
app/src/main/java/com/fanzhh/screenport/
├── MainActivity.kt            # Entry point, PiP lifecycle
├── data/                      # Host profiles, Keystore-encrypted storage
├── net/                       # RFB / SSH transports, Bonjour discovery
├── protocol/                  # RFB client, ZRLE, VNC DES, X11 keysyms
└── ui/                        # Compose: home, editor, session, settings
```

Protocol tests live in `app/src/test/java/com/fanzhh/screenport/protocol/` and cover:

- RFB 3.8 handshake / auth / SetPixelFormat / frame updates (Raw, CopyRect, DesktopSize)
- Apple ARD authentication (DH, MD5, AES-128-ECB, username/password layout)
- ZRLE solid / raw / packed palette / plain RLE / palette RLE
- VNC DES challenge/response
- X11 keysym mapping

## References

- RFC 6143 — The Remote Framebuffer Protocol: https://www.rfc-editor.org/rfc/rfc6143.html
- LibVNC `HandleARDAuth` (Apple auth wire format): https://github.com/LibVNC/libvncserver/blob/master/src/libvncclient/rfbclient.c
- LibVNC DH / MD5 / AES implementation: https://github.com/LibVNC/libvncserver/blob/master/src/common/crypto_openssl.c
- sshj (SSH client): https://github.com/hierynomus/sshj
- Android Network Service Discovery: https://developer.android.com/develop/connectivity/wifi/use-nsd
- Android 13 nearby Wi-Fi devices permission: https://developer.android.com/about/versions/13/features/nearby-wifi-devices-permission

## License

Copyright © 2026 fanzhh (`fanzhh@gmail.com`). Open source under the GNU GPLv3; see [LICENSE](LICENSE). macOS and Apple Remote Desktop are trademarks of Apple Inc.
