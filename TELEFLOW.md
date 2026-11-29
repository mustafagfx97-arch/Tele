# TeleFlow 0.1 — personal Android test

TeleFlow is an unofficial Telegram client, not a separate proxy application. The build recipe integrates the Telegram-WSP v13.2.2-wsp.5 source overlay with its pinned official Telegram and TgWsProxy core sources. Credits: DrKLO/Telegram, Regstar2/telegram-wsp, and the upstream proxy contributors. Original licenses and notices apply. This is an experimental personal ARM64 debug build, not a security-audited release.

## Build
1. If desired, make this repository private before building: Actions artifacts in a public repository may be accessible to others. Never commit API credentials.
2. Obtain your own API ID and API hash from https://my.telegram.org/apps. Set GitHub repository Actions secrets TELEGRAM_API_ID and TELEGRAM_API_HASH. Never share login verification codes or account passwords. As with other Telegram clients, the API ID/hash are compiled into the APK and may be extractable.
3. Actions → Build TeleFlow ARM64 → Run workflow (main).
4. On success, download artifact TeleFlow-0.1-ARM64, extract it and install the APK. Verify SHA256 if possible.

The recipe changes the launcher name to TeleFlow, changes the prototype app ID suffix to .teleflow, preserves the upstream embedded proxy and automatic routing defaults, and disables upstream automatic and manual update checks by default. The inherited proxy UI may still contain upstream branding and release links. The original TeleBridge workflow is unchanged.

## Test
Stop TeleBridge and any other local proxy listening on port 1443 before opening TeleFlow. No separate VPN or proxy is required for the integrated routing. Launch, sign in, and test messages, media, reconnects, screen-off notifications and Wi-Fi/mobile transitions. If needed, look in Telegram Settings → Data and Storage → Proxy Settings for the embedded proxy settings. If all routes are blocked, the app may still fail to connect. Cloudflare routes and other fallback providers may see connection metadata. The upstream project has not been independently audited here.

Debug signing is temporary and may differ across build runs; a reinstall may be required. The build has not yet been run or tested on an Iraqi network. This project does not establish measured battery savings, push notification reliability, or guaranteed censorship bypass. Do not use it for sensitive chats until you have assessed the trust and security risks.

## Source
The artifact includes the exact WSP source overlay revision, original licenses, and this build workflow. The pinned upstream and core commits are specified in the WSP configuration and checked by the workflow. Keep corresponding source available if distributing a modified binary and comply with Telegram API terms.
