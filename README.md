# NetPulseAndroid

Android packet capture client built on `VpnService`. Runs a local SparkJava API server on `127.0.0.1:8080` and renders a bundled PWA dashboard via `WebView`.

No root required. No external backend dependency for core packet inspection.

## Stack

| Layer | Technology |
|-------|-----------|
| Language | Java 21 |
| Build | Gradle 8.12 (wrapper) |
| SDK | compileSdk 35, targetSdk 35, minSdk 31 (Android 12L) |
| Packet capture | `VpnService` + `ParcelFileDescriptor` |
| Local API | SparkJava 2.9.4 |
| Serialization | Gson 2.10.1 |
| UI | WebView + bundled HTML/CSS/JS (Tailwind, Chart.js) |
| AI assistant | Gemini 2.0 Flash (via `HttpURLConnection`) |

## Architecture

```
┌─────────────────────────────────────────────────────────────┐
│ NetPulse (single activity, portrait-only)                   │
│                                                              │
│  MainActivity                                               │
│   ├─ WebView (localhost:8080)                               │
│   │    └─ PWA dashboard (Tailwind + Chart.js)               │
│   ├─ ApiServerService (FGS)                                 │
│   │    ├─ Serves bundled assets from /assets                │
│   │    ├─ JSON API (/api/status, /api/statistics, ...)      │
│   │    └─ CarlosAI proxy (/api/carlos/chat)                 │
│   └─ NetPulseVpnService (FGS)                               │
│        ├─ VpnService.Builder → TUN fd                       │
│        ├─ IPv4 header parser (TCP/UDP, well-known ports)    │
│        └─ PacketStore (LinkedBlockingDeque + ipStats)       │
└─────────────────────────────────────────────────────────────┘
```

### Data flow

1. `NetPulseVpnService` establishes a TUN interface, reads raw IP datagrams on a daemon thread.
2. `parsePacket()` extracts source/dest IP, ports, protocol. No TCP reassembly — strictly L3/L4 header inspection.
3. Packets are written to `PacketStore` (bounded deque, 1000 entries, drop-oldest).
4. `PacketStore` notifies `ApiServerService` via broadcast at a throttled interval (500ms).
5. `WebView` polls `/api/statistics` and `/api/packets` and renders charts + packet table.

### Why SparkJava?

The app is a self-contained single-module Android application. Retrofit/OkHttp would add unnecessary HTTP client overhead when we just need a localhost server. Spark is a single JAR with zero configuration — it fits a `SpecialUse` foreground service use case where we want minimal surface area.

## Build

```bash
# Debug
./gradlew assembleDebug

# Release (requires keystore)
./gradlew assembleRelease
```

ABI splits are enabled (`arm64-v8a`, `armeabi-v7a`). Release builds use R8 minification with ProGuard keep rules for SparkJava and Gson.

## Distribution

Download signed release APKs from GitHub Releases:

- **arm64-v8a**: `https://github.com/kinarocarlos-hub/NetworkPacketAnalyzer/releases/download/android-v1.0/app-arm64-v8a-release.apk`
- **armeabi-v7a**: `https://github.com/kinarocarlos-hub/NetworkPacketAnalyzer/releases/download/android-v1.0/app-armeabi-v7a-release.apk`

## Permissions

| Permission | Reason |
|------------|--------|
| `INTERNET` | Gemini API calls, local WebView server |
| `FOREGROUND_SERVICE` | Base foreground service |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Required for VPN FGS on Android 14+ |
| `POST_NOTIFICATIONS` | Packet event status bar updates |
| `RECEIVE_BOOT_COMPLETED` | Declared, not currently consumed |

VPN service uses `BIND_VPN_SERVICE` permission and `specialUse` subtype (`packet_capture`). API server uses `specialUse` subtype (`local_api`).

## Key implementation details

### VpnService packet loop

```java
// NetPulseVpnService.java
ByteBuffer buf = ByteBuffer.allocate(32767);
try (FileInputStream in = new FileInputStream(vpnInterface.getFileDescriptor())) {
    while (running) {
        buf.clear();
        int len = in.read(buf.array());
        if (len <= 0) continue;
        buf.limit(len);
        parsePacket(buf, len);
    }
}
```

The 32KB buffer is safely oversized for a 1500-byte MTU. Reused across loop iterations to avoid allocation pressure.

### IPv4 header parsing

```java
int version = (buf.get(0) >> 4) & 0xF;
if (version != 4) { store.other.incrementAndGet(); return; }
int ihl = (buf.get(0) & 0xF) * 4;
int protocol = buf.get(9) & 0xFF;
```

Only IPv4 is handled. IPv6, ARP, and other L2/L3 protocols increment `otherPackets`. No packet reassembly is performed.

### CORS and local API exposure

`Access-Control-Allow-Origin: *` is set on `/api/*` routes. The server binds to `127.0.0.1:8080` and is not exported to the system. While the WebView enforces same-origin, other apps on the device can still reach the local port. This is acceptable for a personal tool but not a multi-user security boundary.

### Broadcast throttling

```java
// PacketStore.java
private static final long BROADCAST_INTERVAL_MS = 500;
long now = System.currentTimeMillis();
if (now - lastBroadcast.get() < BROADCAST_INTERVAL_MS) return;
if (!lastBroadcast.compareAndSet(now - BROADCAST_INTERVAL_MS, now)) return;
```

Without throttling, per-packet `sendBroadcast()` calls cause ANR and notification spam under high traffic.

## Technical debt and known limitations

- **No TCP stream reassembly.** Packets are treated as independent datagrams. Connection-level state is not tracked.
- **Fake auth endpoints.** `/api/auth/*` returns success for any input. Credentials are stored as Base64 in `localStorage`. Local API has no authentication.
- **Gemini API key exposure.** The key is inlined into `BuildConfig` and visible in the APK. It can be extracted with `apktool` or `strings`.
- **Static `Context` reference.** `AppContext` holds a static reference to the application `Context`. Not a leak in practice because it uses `getApplicationContext()`, but it is an unnecessary global.
- **Broadcasts not registered in manifest.** `PACKET_ADDED`, `START_VPN`, `STOP_VPN` are implicit broadcasts. Android 8.0+ limits implicit broadcasts to allowlisted actions.
- **Single notification ID collision.** `NotificationHelper` uses `NOTIF_ID = 1` for status notifications; VPN service uses `NOTIF_ID = 1`. Depending on channel, one can overwrite the other.

## Testing

No automated tests are included. The project relies on manual device verification. Tested on:
- Android 12L (API 31) and above
- arm64-v8a and armeabi-v7a ABIs

## License

See the repository for license information.
