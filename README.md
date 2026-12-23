# ToolCuts Raft

![Version](https://img.shields.io/badge/version-1.3-E11D48)
![Platform](https://img.shields.io/badge/platform-Android-3DDC84)
![Min SDK](https://img.shields.io/badge/minSdk-24-0A0A0C)
![Target SDK](https://img.shields.io/badge/targetSdk-36.1-0A0A0C)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF)

**ToolCuts Raft** is an all-in-one Android utility toolbox built with **Kotlin** and **Jetpack Compose (Material 3)**. Styled in an Obsidian Black and Crimson Red theme, it bundles casting, QR scanning/creation, offline translation, local Wi-Fi/Bluetooth file sharing, and network/hardware diagnostics into a single app.

---

## Features

### Hub
- Live network interface card (Wi-Fi / Cellular / Ethernet, local IP, link speed, and frequency).
- Quick-launch tiles for every module with saved record counters.
- Theme switcher (Obsidian Black & Crimson Red default plus light/system options).
- **App Update Center** showing the installed version (`v1.3`), installer source, and one-tap update checks.

### Cast (Universal Cast)
- **Live Screen Mirroring**: Stream your screen over local Wi-Fi to any Smart TV or PC browser via MJPEG (`MediaProjection` foreground service) or open system Wireless Display / Chromecast settings.
- **Media Casting**: Stream photos, videos, audio, and any file over HTTP with full byte-range seeking.
- **URL & Board Casting**: Push direct stream links (`MP4`, `HLS .m3u8`, audio, images, web links) or presentation text boards to the built-in `/tv` browser receiver.
- **Device Discovery**: Scans local DLNA, Roku (ECP), Google Cast, AirPlay, Fire TV, and mDNS/NSD receivers, plus manual IP probing.

### QR (QR & Barcode Suite)
- **Live Scanner**: Real-time CameraX + ML Kit barcode/QR scanner with torch toggle and crimson reticle overlay.
- **Photo Scanner**: Scan QR codes or barcodes directly from gallery images using the zero-permission Android Photo Picker.
- **Generator**: Create high-contrast QR codes for URLs, plain text, or properly escaped Wi-Fi credentials (`WPA` and open `nopass` networks), then save or share as PNG.
- **History**: Persistent local Room history with one-tap copy, translate, open link, and delete.

### Translate (`Lang` tab)
- Powered by **Google ML Kit** with **59+ languages** and automatic language detection.
- Download and manage **offline language packs** (~30 MB each) for offline translation.
- Voice dictation input and **Text-to-Speech** playback with language-pack availability checks.
- Saved translation history with favorites/pinning and one-tap reload.

### Share (Fast File Share)
- **Wi-Fi & Hotspot Drop Portal**: Embedded local HTTP server (port `8787` with ephemeral fallback) with QR code access. Any phone or PC on the same network can download queued files or upload files back to the device (up to 50 MB per upload).
- **Nearby ToolCuts Peers**: Automatic NSD/mDNS discovery of other devices running ToolCuts Raft on the same Wi-Fi.
- **Bluetooth & System Share**: View paired Bluetooth devices (Android 12+ scoped permissions) and beam single or multiple queued files via Bluetooth / Quick Share.
- **Activity Log**: Tracks sent and received transfers locally.

### Tools (Utility Lab)
- **Internet Speed Test**: Measures ping latency, jitter, download speed (multi-server failover across Cloudflare 10 MB / 5 MB, CacheFly 10 MB, and OVH 10 MB with Range probing), and upload speed, complete with server selector, Quick mode, live throughput sparkline, quality rating (`4K Video`, `HD Calls`, `Gaming`), download time estimator, and clearable history.
- **Network Diagnostic & Explainer**: Inspects Wi-Fi RSSI, band, gateway, DNS resolution, captive portals, public IP/edge location, and HTTP status codes, with a searchable plain-English guide to metrics, ports, HTTP errors, and fixes.
- **LAN Subnet Scanner**: Concurrent `/24` sweep detecting reachable devices and common open ports (`80`, `443`, `22`, `445`, `8060`, `8008`, `8787`).
- **Wake-on-LAN & Ping Probe**: Send UDP magic packets to wake sleeping PCs/NAS devices and probe hosts or specific TCP ports.
- **OCR & PDF Scanner**: Extract editable text from camera snaps or photos using ML Kit, translate/copy it, or export directly as a PDF.
- **Image Compressor & PDF Merger**: Resize/compress JPEGs and merge multiple images into a single shareable PDF.
- **Sound & dB Lab**: Live microphone decibel meter and sine-wave tone generator (`60 Hz – 16 kHz`).
- **Compass, Level & GPS**: Accelerometer/magnetometer azimuth compass, bubble spirit level, and live GPS coordinates/altitude/speed.
- **Security & Timer**: Cryptographically strong password generator (`SecureRandom`, guaranteed character classes, entropy estimate), SHA-256 / MD5 file hash verifier, and millisecond stopwatch with laps.
- **Torch & Units**: Hardware LED flashlight (`STEADY`, adjustable `STROBE`, `SOS`) and unit converter (Data Size, Speed/Bandwidth, Temperature, Length).
- **Device & Battery Inspector**: Live readout of device model, Android/SDK version, ABI, battery level/status/temperature/voltage/health, RAM, storage, and screen resolution/DPI.
- **IPv4 CIDR Subnet Calculator**: Computes network/broadcast addresses, subnet & wildcard masks, usable host range, total/usable counts, IP class, and private-range detection.
- **Base64 & URL Codec**: Offline Base64 and URL encoder/decoder with error handling and clipboard copy.
- **JSON Formatter & Validator**: Pretty-print (2-space indent), minify, validate syntax, and report top-level object keys or array items.
- **Color Picker & WCAG Contrast Checker**: Interactive RGB/hex color picker with live WCAG 2.1 luminance contrast ratios and AA/AAA badges against white and black.
- **Wi-Fi Channel & Signal Analyzer**: Live RSSI history graph, 2.4 GHz channel congestion bar chart, nearby AP list, and recommended clean channel advice for `2.4 GHz` (`1 / 6 / 11`) and `5 GHz`.
- **EXIF Metadata Viewer & Stripper**: Inspect camera, date, lens, and GPS coordinates on photos picked via Android Photo Picker, and export a clean JPEG with sensitive metadata stripped.
- **Regex Tester**: Live regex matching with highlight preview, capture groups, flags (`i`, `m`, `s`), and common presets (`Email`, `URL`, `IPv4`, `Hex Color`, `MAC`).
- **Markdown Editor & Live Preview**: Write Markdown with native live preview, safe escaped HTML copy/share export, and PDF export.
- **NFC Tag Reader & Writer**: Read tag UID, technologies, capacity, and NDEF records, or write URL, Text, and native Wi-Fi (`WFA WSC`) credentials to writable NFC tags.

---

## Tech Stack

- **UI**: Jetpack Compose, Material 3, adaptive `NavigationBar` (compact) / `NavigationRail` (expanded), Navigation Compose (`@Serializable` type-safe routes)
- **State & Concurrency**: MVVM (`ViewModel`), Kotlin Coroutines & `StateFlow` / `collectAsStateWithLifecycle`
- **Persistence**: Room (history & logs) and DataStore Preferences (theme & language settings)
- **Media, Vision & ML**: CameraX, Google ML Kit (Barcode Scanning, Text Recognition, Language ID, Translation), ZXing Core
- **Updates & Location**: Google Play In-App Updates, Google Play Services Location
- **Testing**: JUnit 4, `kotlinx-coroutines-test`, Robolectric (`sdk = 36`), Compose UI Test (`junit4`)

---

## Project Structure

```text
.
├── .github/workflows/android-apk.yml   # Automated APK build & GitHub Release workflow
├── app/
│   ├── build.gradle.kts                # App config (applicationId, versionCode/Name, deps)
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/example/
│       │   │   ├── MainActivity.kt
│       │   │   ├── core/               # Networking, HTTP/TV server, speed test, audio, PDF, ML Kit, updates
│       │   │   ├── data/local/         # Room database, DAOs, entities, DataStore preferences
│       │   │   └── ui/
│       │   │       ├── components/     # Reusable Material 3 cards, pills, gauges, logo mark
│       │   │       ├── navigation/     # Type-safe routes & TopDestination enum
│       │   │       ├── screens/        # Hub, Cast, QR, Translate, Share, and Tools cards
│       │   │       ├── theme/          # ColorScheme, Typography, Shapes
│       │   │       └── viewmodel/      # Screen ViewModels
│       │   └── res/                    # Strings, launcher icons, drawables, FileProvider paths
│       └── test/java/com/example/      # JVM unit & Robolectric tests
├── build.gradle.kts
├── settings.gradle.kts
└── metadata.json
```

---

## Getting Started

### Prerequisites
- **JDK 21**
- **Android SDK** with **Platform `android-36.1`** and **Build-Tools `36.0.0`**

### Build & Run Tests Locally

```bash
# Run JVM unit tests and Robolectric tests
./gradlew :app:testDebugUnitTest

# Build the Debug APK
./gradlew assembleDebug
```

The built APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

---

## Automated GitHub Actions APK Builds

The workflow in `.github/workflows/android-apk.yml` automatically builds the debug APK on pushes and pull requests to `main`/`master`, on `v*` tag pushes, or via manual `workflow_dispatch`:

1. Sets up **JDK 21** and **Android SDK 36.1**.
2. Restores `debug.keystore` from `debug.keystore.base64` (or generates a fallback debug keystore).
3. Runs `./gradlew assembleDebug --no-daemon --stacktrace`.
4. Uploads `ToolCuts-Raft-debug-apk` as a workflow artifact.
5. Publishes `app-debug.apk` to **GitHub Releases** on pushes to `main`/`master` or `v*` tags.

> **Updating on your phone:** Download the latest release APK from GitHub Releases (or export from AI Studio) and install it over the previous build. Open the **Hub** tab and check **App Updates** to confirm it reports **`Local APK v1.3`** (and that the bottom bar displays **`Lang`** instead of `Trans...`).

---

## Permissions

| Permission | Purpose |
| :--- | :--- |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` | Speed test, diagnostics, local HTTP portal, TV casting/SSDP/mDNS discovery, and ML Kit model downloads |
| `CAMERA` | Live QR/barcode scanning, OCR document capture, and rear LED torch/strobe/SOS |
| `RECORD_AUDIO` | Live decibel sound meter (processed locally in memory, not recorded or uploaded) |
| `ACCESS_COARSE_LOCATION`, `ACCESS_FINE_LOCATION` | Live GPS coordinates, altitude, and speed readout tool |
| `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT` (Android 12+) / `BLUETOOTH`, `BLUETOOTH_ADMIN` (≤ Android 11) | Viewing paired Bluetooth devices for direct file sharing (`neverForLocation`) |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `POST_NOTIFICATIONS` | Foreground notification while live Wi-Fi screen mirroring is active |
| `NFC` (optional) | Reading and writing NDEF tags (URL, Text, Wi-Fi credentials) on NFC-equipped devices |

Media selection uses the zero-permission **Android Photo Picker** (`PickVisualMedia`) instead of broad storage permissions.

---

## App Identifiers

- **App Name**: ToolCuts Raft
- **Application ID**: `com.aistudio.toolcutsraft.mzkqrx`
- **Namespace**: `com.example`
- **Current Version**: `1.3` (`versionCode = 4`)
