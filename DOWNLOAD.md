# Download NetPulseAndroid

## Latest Release: v1.0

Published: 2026-07-02

### Direct Download Links

Select your device architecture and download the appropriate APK:

#### arm64-v8a (modern phones, 64-bit)
**[Download app-arm64-v8a-release.apk](https://github.com/kinarocarlos-hub/NetworkPacketAnalyzer/releases/download/android-v1.0/app-arm64-v8a-release.apk)** (3.4 MB)

*Recommended for most modern Android phones (2017+).*

#### armeabi-v7a (older/32-bit phones)
**[Download app-armeabi-v7a-release.apk](https://github.com/kinarocarlos-hub/NetworkPacketAnalyzer/releases/download/android-v1.0/app-armeabi-v7a-release.apk)** (3.4 MB)

*For 32-bit ARM devices or older phones.*

#### Release Page (All Assets)
**[View All Assets](https://github.com/kinarocarlos-hub/NetworkPacketAnalyzer/releases/tag/android-v1.0)**

### Verifying the Release

Verify the signature with the bundled certificate hash (SHA-256):

```
SHA-256: <to be published after first audit>
```

### Quick Start

1. Download the APK matching your device architecture
2. Enable "Install unknown apps" for your browser/file manager (Settings > Apps > Special app access > Install unknown apps)
3. Open the downloaded APK to install
4. Grant VPN and notification permissions when prompted
5. Open NetPulse and start packet capture

### System Requirements

- **Android**: 12L (API 31) or later
- **Architecture**: arm64-v8a or armeabi-v7a
- **Storage**: ~20 MB free space
- **Permissions**: VPN, notification, Internet

### Features

- Real-time packet capture via `VpnService`
- HttpUrlConnection to local API on `localhost:8080`
- Dashboard powered by bundled Tailwind + Chart.js PWA
- Local AI assistant "Carlos" (Gemini API key required as `gemini.api.key` in `local.properties`)
- PWA support with service worker and manifest

### Troubleshooting

**VPN permission denied?**
The app requires VPN permission to capture packets. Tap "Start Capture" and accept the VPN permission prompt.

**Backend not available?**
This Android app requires the optional `NetworkPacketAnalyzer` backend for some features. Download it from:
https://github.com/kinarocarlos-hub/NetworkPacketAnalyzer/releases/tag/v1.0.0

**APK won't install (blocked)?**
Enable "Install unknown apps" for your file manager/browser, or sideload via `adb install`.

### Feedback & Issues

Found a bug or have a suggestion? Open an issue on GitHub:
https://github.com/kinarocarlos-hub/NetworkPacketAnalyzer/issues

### License & Attribution

See the repository for license information.

---

**Share this page**: https://github.com/kinarocarlos-hub/NetworkPacketAnalyzer/releases/tag/android-v1.0
