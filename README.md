# QR Cast 2.0

Scan. Connect. Cast. QR Cast pairs an Android screen capture with a browser receiver using WebRTC. The signaling service exchanges pairing and connection messages; it does not carry video.

## Try QR Cast

- **Open the live receiver:** [https://qr-cast.onrender.com/](https://qr-cast.onrender.com/)
- **Download the Android debug APK:** [QR-Cast-debug.apk](outputs/QR-Cast-debug.apk)

The APK link points to the artifact stored in this repository’s `outputs/` folder. Because this repository is private, only signed-in collaborators can download it from GitHub.

Render may put the free service to sleep when it is idle. If the receiver does not load, wait a little and try again. If it is still unavailable, message the project owner to wake or restart the server.

## Project layout

- `android/` — Kotlin Android application (QR scanner, MediaProjection foreground service, WebRTC sender)
- `server/` — Node.js WebSocket signaling and static web host
- `web/` — browser receiver

## Run locally

Requirements: Node.js 20+, Android Studio or Gradle 8.9+, Android SDK 35, and a physical Android device for screen capture. From `server/`, run `npm install` then `npm start`. Open `http://localhost:8080` on the computer. Build and install `android/app` from Android Studio. The phone must reach the computer on the same LAN for this local setup; use a publicly reachable HTTPS/WSS deployment for different networks. The QR contains the receiver origin, so use a hostname or IP reachable by the phone rather than `localhost` on a physical device.

## Android build

Open `android/` in Android Studio and build the `app` release variant. Minimum supported Android is 8.0 (API 26); target is API 35. For a command line build, use Gradle 8.9: `gradle :app:assembleDebug`. The generated debug APK is under `android/app/build/outputs/apk/debug/`. A release APK needs a developer-owned signing key configured in Gradle; do not put signing credentials in this repository.

## Internet deployment and TURN

The receiver and signaling service are deployed at [qr-cast.onrender.com](https://qr-cast.onrender.com/). The Node service serves the web files and handles WebSocket upgrades at `/signal`. For another deployment, use a Node host with public HTTPS/WSS, set `PORT` as required, and set `WEB_ROOT` to the web directory if the host does not run from `server/`. `SESSION_TTL_MS` defaults to five minutes.

The receiver currently uses Google's public STUN service. STUN cannot connect every carrier or firewall. For dependable cross-network support, add a TURN service (for example a managed TURN provider or coturn) and provide its URL, username, and credential through a deployment-generated `web/turn-config.js` loaded before `app.js`:

```js
window.QRCAST_TURN_URLS = 'turn:turn.example.net:3478?transport=udp';
window.QRCAST_TURN_USERNAME = 'short-lived-username';
window.QRCAST_TURN_CREDENTIAL = 'short-lived-credential';
```

For a public service, generate time-limited TURN credentials server-side; never commit permanent TURN credentials. The Android build accepts matching values from `QRCAST_TURN_URL`, `QRCAST_TURN_USERNAME`, and `QRCAST_TURN_CREDENTIAL` environment variables, and embeds them in the APK. Use short-lived credentials and rebuild the APK when they rotate. TURN bandwidth is billed by most providers. Protect the production site with HTTPS and signaling with WSS.

## Privacy and limitations

Android's system consent dialog is required for every capture. The persistent foreground notification provides a stop control. Protected content may appear black or be excluded by Android. Video is not recorded or uploaded by QR Cast; WebRTC carries media peer-to-peer or through the configured TURN relay. Pairing codes expire after five minutes and are single-phone sessions. After casting stops, the receiver creates a fresh pairing session automatically. The current Android sender uses a reduced 720p / 15 fps profile capped at 900 kbps for stability testing; automatic network-stat-driven adaptation remains to be completed. Production readiness still requires a deployed HTTPS/WSS service, matching Android/browser TURN configuration with expiring credentials, device/network acceptance testing, and release signing.

## Verification

Run `npm start`, then check `http://localhost:8080/health`. Use an Android device to scan the browser code, approve capture, and verify the actual phone display appears. Test direct and TURN-relayed connections on separate networks before claiming broad internet compatibility. The debug APK is available in `outputs/QR-Cast-debug.apk`. It is a debug-signed build for testing, not a Play Store release.
