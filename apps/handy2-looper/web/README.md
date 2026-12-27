# <img src="../android/docs/images/looper-icon.png" width="48" alt="" align="absmiddle"> Handy2 Looper

Web · **0.2.0-beta.1** · Experimental for adults

[Open Handy2 Looper](https://hardontech.github.io/HardOnToys/handy2-looper/) · [Standalone HTML](https://github.com/HardOnTech/HardOnToys/releases/download/handy2-looper-web-v0.2.0-beta.1/handy2-looper-0.2.0-beta.1.html) · [Release notes](docs/releases/0.2.0-beta.1.md)

## First loop

Choose **Take a quick tour** on the empty offline controller or **Skip** to dismiss the invitation. Open **Help → Take the controller tour** to replay it. The nine illustrations use sample gestures without connecting to a device. Opening Help during playback leaves motion running.

<img src="docs/images/tour.png" width="270" alt="Illustrated controller tour with Back and Next controls">

Start in **Connect → Try offline simulator**. Drag on the graph, lift to loop, then tap Stop. Hold the waveform to edit. The pencil next to the title opens all saved loops.

Before using hardware, read [Safety](../docs/SAFETY.md) and [device requirements](../docs/device-requirements.md). Secure the unloaded device, clear its path, keep physical Stop within reach and close other controllers. Review both limits and speed. **Shorter strokes play faster by default.**

Use HTTPS and FW4 BLE. Choose **Connect → Scan for Handy2**, select the intended device in the browser chooser and wait for Ready. Touching the graph, tapping a saved loop or choosing Shuffle can start movement immediately. Use **Stop** or Escape. Check physical standstill and choose **Device → Disconnect**. Keep the page visible. Hiding it requests Stop but browser suspension can interrupt delivery.

<img src="docs/images/offline-edit.png" width="270" alt="Offline cards marked with pencil icons"> <img src="docs/images/loop-menu.png" width="270" alt="Rename and Clear for a saved loop"> <img src="docs/images/playing.png" width="270" alt="Synthetic playback with 60% travel">

![Left-handed simulator in landscape](docs/images/left-landscape.png)

## Install on Android

Use Chrome or Edge on Android. In Edge, use **Install app** in Settings if offered, or the browser menu. Chrome offers installation in the browser menu. Start online and allow the app to cache before testing offline. Installed and browser windows can share storage on the same origin. On an update, stop, disconnect and close all windows before reopening. Never clear site data to force an update.

## Try the simulator

## Using either thumb

Open the sliders icon in the header. Turn on **Left-handed** to mirror the thumb slider, both stroke handles and playback row. Close Settings before drawing. Rotate between portrait and landscape while stopped. An interrupted drag is discarded.

### Simulator tools

Choose **Connect → Try offline simulator**. No Bluetooth is used. Draw your own loop or open **Settings → Simulator tools** and choose Sweep, Hold or Turn. Freeze and Step inspect the virtual clock. Change feedback delay, simulate overheating or simulate disconnection here only. **Exit sim** discards temporary simulator recordings and names.

## Playback controls

**Play** and **Resume** gradually bring the loop up to speed. Tap **Stop** to slow down and hold your place. Set **Settings → Advanced → Loop easing** from Off to 500 ms in 50 ms steps. The default is 250 ms. Bluetooth buffering can delay physical movement or stopping.

- **Play** starts the selected or first saved loop. **Resume** continues paused playback. Tap a different waveform to switch loops.
- **Stop** discards a drag or pauses playback. Check the physical device. A lost connection can prevent a Stop command from arriving.
- **Shuffle** switches recordings at loop boundaries. Turning it off leaves playback running.
- **Edging** waits for the selected delay, then slows playback toward the selected target. **Restore** returns to the previous speed. **Finish** eases motion to a stop. Neither replaces Stop.
- **Auto** ramps the base speed during playback. Turn it off for a fixed base rate.

## Record your first loop

Try this in the simulator first. Drag vertically on the graph or thumb slider. Lift to repeat. The first empty slot receives the take. The final ten seconds count down. At 60 seconds the app keeps the take and requests Stop. With all ten slots occupied, the new take is temporary. Stop, clear a slot and tap **+** before leaving. Save the temporary loop before drawing another.

## Manage recordings

Saved loops show their waveform and optional name. **Offline**, a pencil on each saved card means you can tap or hold it to edit. Playback requires a connection or the simulator. **Connected**, a tap can start movement immediately. To edit, hold for about 0.6 seconds as a turquoise glow builds and release when the menu appears.

Choose **Rename**, enter up to 24 characters and save. Leave the field blank for the slot number. Choose **Clear** and then **Confirm clear** to delete a recording permanently. Stop a playing loop before clearing it. The pencil next to the title opens the full editor.

## Change speed and travel

Stop and disconnect before changing limits. Drag the upper and lower turquoise handles opposite the thumb slider. They define the requested range and stay at least 50 percentage points apart. The frame updates immediately. Queued movement and easing can still take the device outside it.

**Settings → Playback → Speed up loops for shorter strokes** is on by default. This changes loop timing to keep movement speed more consistent when travel is shorter. At 1×, 75% travel plays at 1.33× and 50% at 2×. The arrow shows the adjusted rate, capped at 2×. Auto and slowdowns adjust the base rate. Disable this option to preserve loop timing regardless of span. Recording duration is unchanged.

## Read the graph and header

Turquoise dots are targets. Orange dots are feedback when **Measured position** is enabled. Simulator feedback is synthetic. Neither trace confirms standstill or actual speed. Check the connection state, battery and motor temperature. If a reading is unavailable, the controller cannot confirm conditions from that reading.

## Settings

Use **Expand** for more room and **Panel** to restore the graph. Playback includes compensation, Edging delay and target, and minimum speed. Leave minimum speed off to keep the original timing within a sweep. New installations start at 1×, full travel and Auto off.

## Advanced settings

<img src="docs/images/loop-easing.png" width="270" alt="Loop easing set to 250 ms in Advanced">

Smoothing blends raw and filtered motion. Point reduction removes nearly straight samples. Bluetooth interval limits gaps between transmitted points. Defaults are 100% smoothing, 0.70% point reduction and 80 ms. Start there and change one setting at a time. Script speed and Jitter filter depend on device support. Adjust them only while stopped. Keep firmware safety features enabled.

## Storage and privacy

Names, recordings and preferences stay in the current browser profile and origin. Hosted updates use the existing storage key. Private browsing and downloaded files can have temporary or separate storage. Android and web do not sync. Other pages on the same origin may access this data.

## Bluetooth connection troubleshooting

Use a compatible mobile browser and the hosted HTTPS app. Check Bluetooth permissions and close other controllers. If you see a fault, use physical Stop and confirm standstill. Resolve the cause and reconnect manually. [Mobile checks](https://github.com/HardOnTech/HardOnToys/issues/20) and [Windows compatibility](https://github.com/HardOnTech/HardOnToys/issues/33) remain open.

## Build and test

See the [web release checklist](docs/releases/README.md) for versioning, source tags and publication.

Use Node.js 22.22 or compatible newer Node and npm. From this directory in Bash or Git Bash run

```bash
npm ci
npm test
node tests/browser.mjs
node tests/install.mjs
```

The browser test uses installed Edge by default. Set `CHANNEL=chrome` before either browser test to use Chrome. It injects a synthetic Bluetooth device before loading the standalone page. No physical device is required.

The build emits identical `dist/index.html` and `dist/handy2-looper-<version>.html` with inline styling and JavaScript. No server API, Bluetooth helper or access token is needed. Use a secure browser context (HTTPS or localhost). Local HTML support varies. Verify Web Bluetooth availability before trying to connect.

To run the hosted bundle locally, serve only the generated directory. From this folder, run `npx --no-install esbuild --servedir=dist --serve=127.0.0.1:5187` and open [the local preview](http://127.0.0.1:5187/). The server is visible only on this computer. Use a secure host for testing on another device.
