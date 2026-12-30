<div align="center">

# Konjed Ray

A beautiful Xray VPN client for Android.

**[Download](https://github.com/konjeddev/konjedray/releases/latest)** · [Telegram](https://t.me/vpnizen)

![Konjed Ray in six of its themes](docs/screenshots.png)

</div>

## Protocols

| | Supported |
| --- | --- |
| **Protocols** | VLESS, VMess, Trojan, Shadowsocks (including 2022), Hysteria2, WireGuard, MASQUE, SOCKS, HTTP |
| **Transports** | RAW/TCP, WebSocket, HTTPUpgrade, gRPC, XHTTP, mKCP, XDrive (VLESS only) |
| **Security** | TLS, REALITY, none |

## Features

**Servers**
- Import from the clipboard, a QR code, share links or full JSON configs
- Subscriptions with automatic updates, usage and expiry
- Built-in field and JSON editors, QR and link sharing
- Chains of 2 to 5 servers

**Testing**
- Response time for all servers: pull the list down
- Server test: download and upload speed, latency and jitter
- Choice of test URL (Cloudflare by default)

**Connection**
- Choose which apps use the VPN
- Custom DNS with leak protection
- Routing rules and sniffing settings
- Kill switch if a server's config is refused
- Share the VPN over hotspot or Wi-Fi
- Quick Settings tile and core logs

**Look**
- 14 color themes with matching app icons
- Live traffic graph and usage totals
- Konjed, an animated cockatiel 🐦
- English, فارسی, Русский, 中文

## Which file do I download?

Every release has two APKs:

| File | For |
| --- | --- |
| `…-arm64-v8a.apk` | Almost every phone from the last ~8 years. Pick this if you're not sure. |
| `…-armeabi-v7a.apk` | Older or low-end phones with a 32-bit processor. |

Needs Android 8.0 or newer.

## How it's built

GitHub Actions publishes stable releases from `main` and prereleases from `beta` using `.github/workflows/build.yml`.

1. `scripts/build-native.sh` builds the core: [Xray-core](https://github.com/XTLS/Xray-core) (via the Go wrapper in `libkray/` and gomobile) and [hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel) for the VPN tunnel.
2. Gradle builds and signs one APK per processor type.
3. Both APKs are published as a release.

The signing key is never stored in the repo. GitHub Actions reads it from the repository's secrets: `KEYSTORE_BASE64` (the keystore file, base64), `KEYSTORE_PASSWORD`, and optionally `KEY_ALIAS` and `KEY_PASSWORD`.

To build it yourself, you need JDK 21, Go 1.27, the Android SDK and NDK 30.0.16248370:

```sh
export ANDROID_HOME=… ANDROID_NDK_HOME=$ANDROID_HOME/ndk/30.0.16248370
bash scripts/build-native.sh
./gradlew :app:assembleRelease   # signing: put konjedray.jks + keystore.properties in the project folder
```

<div align="center">

Made with ❤️ using Claude

</div>
