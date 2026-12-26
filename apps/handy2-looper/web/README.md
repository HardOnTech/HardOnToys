# Handy2 Looper

Web · Experimental TypeScript implementation

**Hardware verification is pending.** Do not rely on browser timers or the graph to confirm a physical stop. Read the [safety guide](../docs/SAFETY.md) and [device requirements](../docs/device-requirements.md). The first public download is on hold for [verification](https://github.com/HardOnTech/HardOnToys/issues/20) and [release approval](https://github.com/HardOnTech/HardOnToys/issues/21).

## Build and test

Use Node.js 22.22 or compatible newer Node and npm. From this directory in Bash or Git Bash run

```bash
npm ci
npm test
node tests/browser.mjs
```

The browser test uses installed Edge by default. Use `CHANNEL=chrome node tests/browser.mjs` with Chrome. It injects a synthetic Bluetooth device before loading the standalone page. No physical device is required.

The build emits identical `dist/index.html` and `dist/handy2-looper-<version>.html` with inline styling and JavaScript. No server API, Bluetooth helper or access token is needed. Use a secure browser context (HTTPS or localhost). Local HTML support varies. Verify Web Bluetooth availability before trying to connect.

## Android comparison

| Android behavior | Web implementation |
| --- | --- |
| Right-thumb recording | Pointer capture, 20 ms samples, 60 second limit, bounded join and lift-to-loop |
| Slots and playback | Ten locally saved loops, first free slot, hold to delete, Shuffle, Play and Stop to pause |
| Settings | Fixed graph, scrolling controls, Auto from 0.25–2×, top or bottom stroke range and remembered settings |
| Processing | Periodic smoothing, strength blend, point reduction, minimum speed timing and straight-run Bluetooth targets |
| FW4 controls | Battery, motor temperature, firmware, acknowledged targets, measured positions, Script speed and Jitter filter on compatible firmware |
| Stop and faults | Stop in help, Escape, hidden-page Stop, manual reconnect and temperature interlock |
| Background operation | Foreground only. Stop before switching apps. Closing a tab or losing Bluetooth can prevent delivery. Never assume motion has ceased. |

Browser scheduling and the approach to a new loop differ from Android. Measured response time and hardware equivalence remain unverified. A requested maximum interval is an upper bound on target spacing, not a sensor frequency.

## Storage and privacy

Loops and preferences are local to the browser profile and origin. Pages on a shared origin can access that storage. Avoid untrusted scripts on the same origin. Clearing site data removes recordings. Private browsing and local files may have temporary, separate or unavailable storage. There is no sync with Android.

## Testing notes

The synthetic fixture in `tests/android.json` contains 20 ms samples and expected values from Android's LoopSmoother, MotionEngine.simplify at 0.70%, then LoopTiming.retime at 20%/s, 0.25× and 50% range. The tests compare smoothing to 1e-12 and exact retained timestamps. Edge on Windows was tested with mock FW4 responses only. Actual Bluetooth throughput and physical stopping need operator verification.

[Preview notes](docs/releases/0.1.0-beta.1.md) · [Android app](../android/README.md) · [Motion Lab](../docs/motion-lab.md)

## Install on Android

Chrome on Android hides the in-app install control. Edge on Android also supports installation through its menu. Elsewhere, Looper shows the button only when the browser offers an installation prompt.

1. Open the hosted app in a regular Edge tab. Use HTTPS or the local development server on localhost. A downloaded HTML file cannot install itself.
2. Stop and disconnect. Open **☰ → Install app** and accept the browser prompt.
3. If there is no prompt, use **Add to phone** or **Install app** in the Edge menu. A shortcut may still open in a browser tab.
4. Launch Looper from the home screen and connect manually. Installation does not grant Bluetooth access. The development preview needs its USB connection for initial setup and updates. Offline launch depends on the cached app remaining on the phone.

<img src="docs/images/install-settings.png" width="300" alt="Install app at the top of Looper settings, above Try simulator">


Open online once to cache the interface. Stop and disconnect before closing all app windows for an update. Reopen online to update the cached version. Startup never restores a connection or starts playback. To remove the app, use your device’s app settings. Removing site data may also delete loops and preferences.

The hosted bundle needs index.html, sw.js, manifest.webmanifest and both PNG icons in the same project folder. Use a dedicated app subdirectory. The worker caches only the shell within its scope. Local validation uses `node tests/install.mjs` to test a nested localhost deployment with a synthetic install event, offline reload and a waiting update. The operator confirmed the install flow worked in Edge on Android. Offline relaunch on the phone still needs verification.

## Try the simulator

Open Settings and select **Try simulator**. No Bluetooth device or permission is needed. A yellow graph label identifies simulation. Choose Slow ramp, Hold or Turn, or close settings and draw your own loops. The ten temporary slots start empty and support Shuffle. Exiting discards simulated recordings and restores the normal slots and settings.

Blue points show simulated target positions. Orange shows a delayed copy of the input when Measured position is on. Adjust the delay, freeze playback and advance the clock by 20 ms at a time. Link loss and 60 °C exercise the fault and Stop path. Exit and re-enter to reset a fault. To use hardware, exit, connect explicitly and start a new action. Simulation cannot verify motor behavior, physical safety or radio performance.

![Simulated motion with feedback controls](docs/images/simulator.png)

## Using either thumb

Turn on **Left-handed** in Settings to move Stop and the graph marker to the left. The default is right-handed. Rotate to put playback and the graph on your chosen side, with settings and saved loops opposite. Changing sides or rotating during a drag discards that recording. Choose outside simulation to save the preference.

![Left-handed landscape simulation](docs/images/left-landscape.png)

## Live recording

During a drag, the browser interpolates timestamped finger positions for each 20 ms target in the Bluetooth queue. It includes intermediate pointer samples when available and holds the last known position between updates. The queue can introduce a delay. Lift to loop or use Stop to discard the drag. Physical response varies by device and browser.
