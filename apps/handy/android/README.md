# Handy Phone Direct (experimental Android app)

Native Android 8+ touch control over **FW4 Bluetooth HSP**, without the Handy
cloud, a phone browser, or the existing desktop controller. The original
`../handy-phone/` app is unchanged.

## Build

Requires JDK 17, Gradle 8.7, and a licensed Android SDK with
`platforms;android-35` and `build-tools;35.0.0`.

```powershell
.\test.ps1 -JavaHome "C:\Tools\jdk-17"
.\build-apk.ps1 -JavaHome "C:\Tools\jdk-17" -SdkPath "C:\Tools\android-sdk" -GradlePath "C:\Tools\gradle-8.7\bin\gradle.bat"
```

The build runs Android lint and writes `dist\handy-phone-direct.apk`.
It is debug-signed for personal sideloading. Keep the same local Android debug
keystore for updates; Android will not install an update signed by another key.
Build output, local SDK configuration, and Gradle caches are gitignored.

## Install and use

Use [Handy Phone Installer](../handy-phone-installer/README.md) on the PC to show
an installation QR code. Android still requires its normal installation and
permission confirmations; no certificate installation is needed.

1. Stop the existing desktop/cloud controller and close other Bluetooth clients.
2. Put the device in **FW4 BLE or Wi-Fi+BLE**, not Legacy BLE.
3. Open Handy Phone Direct; grant Nearby devices and notification permissions.
   Android 8–11 also require location permission (and may require Location to be
   enabled) for BLE scanning.
4. **Connect Bluetooth**, select the device, choose a conservative stroke range
   (default 20–80%), then **Arm**. Connecting and arming do not start playback.
5. Touch records; lifting joins and loops the latest recording. A new touch
   replaces it without stopping/restarting the device stream.
6. **Stop disarms** and clears the recording. **Disconnect** attempts Stop first.

The stroke surface stays at the bottom. Its graph shows the app's scheduled
positions, **not measured physical motion**. Startup reads the device's reported
position. Transitions are speed/acceleration-limited; ordinary feasible live
tracking becomes direct after settling. Recordings are limited to 60 seconds.

## Background and safety

Playback runs in a native connected-device foreground service, not WebView
timers. It holds a renewable, timeout-bounded partial wake lock while armed.
Released loops continue when you switch apps; leaving during an active touch
stops it. The ongoing notification provides **Stop**. Reloading the UI never
automatically arms or reconnects; Android service restarts do not resume motion.

Android/vendor power management, force-stop, process termination, radio loss,
and device firmware can still interrupt the service or connection. If Stop
cannot be acknowledged, the app says **Stop NOT confirmed** and blocks arming
until a successful Stop/reconnection. Always keep the device button accessible.
Do not treat a notification or Bluetooth write as proof of physical stopping.
The app uses the FW4.0.13+ mode-independent Stop when connecting and stopping,
so the device need not already be in HSP mode. On connection errors, the status
includes the original cause as well as any unconfirmed-Stop warning.

HSP output uses a 20 ms grid and an adaptive 240–600 ms queue. BLE requests are
serialized and matched to device acknowledgements, within the negotiated MTU.
The queue accounts for the slowest of the last ten writes plus a jitter margin;
this increases reliability at the cost of some response latency. A queue
underrun or stale touch pauses/disarms rather than replaying delayed movement.
These are engineering settings, **not measured latency or stopping guarantees**.
No firmware tuning, calibration, or experimental FW4.4-only commands are sent.

## Protocol references and validation

The minimal protobuf wire implementation follows the manufacturer's
[public FW4 RPC schema](https://gitlab.com/sweettechas/public/handy-public-rpc/-/tree/main/public/proto).
The BLE service/TX/RX identifiers are also demonstrated by the
[FW4 HSP Android example](https://github.com/Pokerface704/Simple-theHandy-BLE-v4-HSP-Debugger).
The implementation here is independent; it does not embed third-party app code.

Core tests cover RPC messages/errors, bounded transitions, looping beyond the
touch timeout, Stop clearing, and stale touch detection. The APK builds and
passes Android lint. **Physical Bluetooth interoperability, actual latency,
and background playback on your phone have not yet been validated.**
First test without contact and with a conservative range.
