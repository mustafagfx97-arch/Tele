# TeleBridge Eco 0.2
Personal Android test build derived from the MIT-licensed crim50n/tg-ws-proxy-android v1.7.0. Original credits and license are retained in the source artifact.

The app uses a local Telegram proxy, not a device-wide VPN. English-only resources, automatic boot startup, no automatic upstream updates, quieter notifications, and reduced statistics refresh are the intended defaults. Connectivity and battery savings have not been measured; Android may suspend background services.

## Build
Open Actions → Build TeleBridge Eco APK → Run workflow. If the build succeeds, download the TeleBridge-Eco-0.2 artifact containing the debug APK, SHA256 checksum and corresponding modified source. Debug builds are for personal testing, not release distribution; signing keys may vary between runners.

## Test
Stop any other local proxy on port 1443. Open TeleBridge, connect and apply in Telegram. Test screen-off messages, Wi-Fi/mobile transitions and reboot. Compare Telegram + TeleBridge battery and data usage over comparable periods. No guarantee of bypassing network restrictions. Shared fallback services may see connection metadata. No security audit performed.

No credentials or user data are included in this public build kit.
