# Privacy and security

## Handy2 Looper

The Android app stores recorded motion in `loops.dat`, stroke range, manual speed, Auto, Advanced settings and the last Bluetooth device address in private app storage. Clearing app data or uninstalling removes these records, including saved loops. Android backup is disabled in the manifest. The app requests no Internet permission. The **?** manual is bundled with the app. It works offline and updates when you install a new build.

- Nearby devices allows Bluetooth scanning and connection. On Android 11 and earlier, Bluetooth discovery uses location permission.
- The connected-device foreground service and wake lock support playback with the screen off. Leaving the app or opening help can leave motion running. Notifications can show device status and a Stop action on the lock screen. Allow notifications to keep that action accessible.
- Stop playback, confirm the device is stationary and disconnect before leaving it unattended. See the [user manual](apps/handy2-looper/android/docs/user-manual.md).

### Web app

The [web controller](apps/handy2-looper/web/README.md) stores loops and preferences in browser storage for its origin. Other pages on that origin may access the data. Use a trusted host. A hosted installation caches the app shell for offline use. Clearing site data can remove both recordings and the cached app. Android and browser storage do not sync.

Bluetooth permission is managed by the browser. The simulator uses temporary data and does not connect to a device. Stop and disconnect before changing tabs or closing a window.

## Report a vulnerability

Use [GitHub private vulnerability reporting](https://github.com/HardOnTech/HardOnToys/security/advisories/new) when enabled. If unavailable, request a private contact channel in an issue without describing the vulnerability. Wait for a private channel before sending details.

Include the app version, operating system, browser version if applicable, expected behaviour and a minimal reproduction with synthetic data. Omit real recordings, device addresses, credentials and unredacted logs. Do not reproduce unsafe motion on hardware.
