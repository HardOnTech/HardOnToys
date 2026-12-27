# Looper Preview 0.3 for Android

This experimental APK updates Looper Preview 0.2 alongside the regular controller. It has separate storage. Your existing Handy2 Looper recordings stay in the regular app.

## Try it offline

Choose **Connect → Try offline simulator**. Drag on the graph and lift to loop. Tap a saved loop to play it. Hold it for 0.6 seconds as the glow builds, then release and choose **Rename** or **Clear**. Confirm before clearing. Stop the active loop before clearing it. The pencil opens the full loop editor. Stop before leaving the simulator. Simulator recordings and names are temporary.

The turquoise slider follows your thumb. Drag either turquoise handle on the opposite edge to move the upper or lower limit. The minimum span is 50%. Left-handed mode mirrors both edges.

**Settings → Playback → Speed up loops for shorter strokes** is on by default to keep movement speed more consistent. Stop before changing it. For shorter strokes the preview divides the selected speed by the stroke fraction, up to 2×. At 1×, a 75% span plays at 1.33× and a 50% span at 2×. The arrow shows the adjusted loop rate, not measured device velocity. Auto and slowdown change the base rate. Motion limits can still restrict physical speed. Recording time is unchanged. The live setting persists and the simulator starts each session with it on.

![Playing a loop with both range handles on the left](preview/playing.png)
![Settings with the graph still visible](preview/settings.png)
![Left-handed layout in landscape](preview/left.png)

These are browser renders using synthetic readings. Phone layout and hardware checks remain open in [#25](https://github.com/HardOnTech/HardOnToys/issues/25).

## Supervised Bluetooth check

Read the [Android guide](user-manual.md) first. Disconnect the regular controller and keep the device unobstructed with its physical stop within reach. Choose Connect, grant the requested permissions and select the intended device. Preparation and touching the graph can cause immediate movement. Check Stop before testing playback or changing limits. A new range takes effect through the motion service. Allow time for queued motion and easing.

## Update Handy2 Looper in place

For a local upgrade from the regular debug app, use the same signing key and the commands below. This build uses the Handy2 Looper name, icon and package (app.handy.phone.direct). It reads the existing recording file in place, keeps the original slot numbers and uses the previous stroke limits and handedness on first launch. It does not import the separate preview library.

Stop and disconnect first. Back up recordings before upgrading. Never uninstall the regular app to resolve a signing conflict. Check the original slots after installing and review the new speed default before connecting.

```powershell
.\gradlew.bat --project-cache-dir .gradle/upgrade -PlooperUpgrade assembleDebug testDebugUnitTest lintDebug
adb install --no-incremental -r build/upgrade/outputs/apk/debug/Handy2Looper-debug.apk
```

## Build the side-by-side preview locally

From the Android directory with the usual Android toolchain, run the following in PowerShell.

```powershell
.\gradlew.bat --project-cache-dir .gradle/preview -PlooperPreview assembleDebug testDebugUnitTest lintDebug
adb install --no-incremental -r build/preview/outputs/apk/debug/Handy2Looper-debug.apk
```

Use the same debug signing key as the previous preview. Verify the package is app.handy.looper.preview before installing. The dedicated project cache separates incremental dex builds. Omit both preview options for the ordinary app.
