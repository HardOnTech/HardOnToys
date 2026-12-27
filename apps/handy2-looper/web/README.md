# <img src="../android/docs/images/looper-icon.png" width="48" alt="" align="absmiddle"> Handy2 Looper

Web · Experimental preview 0.1.0-beta.3 · Adults only

[Open Web preview](https://hardontech.github.io/HardOnToys/handy2-looper/) · [Download standalone HTML](https://github.com/HardOnTech/HardOnToys/releases/download/handy2-looper-web-v0.1.0-beta.3/handy2-looper-0.1.0-beta.3.html) · [Checksums and release notes](https://github.com/HardOnTech/HardOnToys/releases/tag/handy2-looper-web-v0.1.0-beta.3)

Manual testing on Android Chrome and Edge confirmed playback. The operator also reported smooth live recording after [#37](https://github.com/HardOnTech/HardOnToys/pull/37) in the development preview. On Windows, Edge received a capability reply on retest after both browsers initially paired without receiving notifications ([#33](https://github.com/HardOnTech/HardOnToys/issues/33)). Use the simulator there. Do not rely on browser timers or the graph to confirm a physical stop. Read the [safety guide](../docs/SAFETY.md) and [device requirements](../docs/device-requirements.md). Physical verification remains open in [#20](https://github.com/HardOnTech/HardOnToys/issues/20) and [#25](https://github.com/HardOnTech/HardOnToys/issues/25).

## First loop

Open the [hosted preview](https://hardontech.github.io/HardOnToys/handy2-looper/) in a regular browser tab and start with **☰ → Try simulator**. You can experiment with the graph and playback without pairing anything.

1. For hardware, exit the simulator, disconnect other controllers and let startup travel finish. Use BLE mode. Secure the device unloaded and clear the entire travel path. Keep the physical Stop within reach.
2. Tap **Connect**, choose your Handy2 and wait for **Ready**. Check motor temperature, range and speed. Auto increases speed only during loop playback. On connection with Auto enabled, playback speed starts at the saved manual speed or 1×, whichever is lower. Leave **Auto** off for a fixed speed.
3. Drag vertically on the graph. Movement can start on contact. Lift to repeat. The first free slot stores the loop. A disk marks a saved loop, a pulsing red dot marks the recording destination and a green triangle marks playback. Hold a saved slot for 1.6 seconds to delete it. The trash icon flashes faster as deletion approaches. Release while the trash icon is visible to cancel. The final 10 seconds count down on the graph. At 60 seconds the app keeps the take and requests Stop. Lift your finger and check that motion has stopped before pressing Play. If all ten slots are full, the take stays in memory. Stop first, then hold a slot you are willing to delete. Tap + to save the temporary take there. Save it before disconnecting or leaving. A new recording is blocked while a temporary take needs saving.
4. Tap **Stop** to pause or discard a live drag. Check physical standstill. If movement continues, use the device Stop immediately. **Play** resumes a paused loop. When Ready, Play starts the blue slot from the beginning. This is the last played saved loop, or the first available slot if that loop is missing. With no saved loops, draw one first.
5. Hold a slot to clear it. **Shuffle** can start a loop immediately. Turning it off leaves playback running. **?** opens offline help and leaves Stop accessible.

Stop and disconnect before hiding the page or switching apps. The browser requests Stop when hidden, but a suspended page can interrupt Bluetooth delivery.

<img src="docs/images/recording.png" width="270" alt="Recording into slot 1 with ten seconds remaining">
<img src="docs/images/ready.png" width="270" alt="Ready with the saved slot highlighted in blue for Play">
<img src="docs/images/playing.png" width="270" alt="Web simulator with a repeating loop, turquoise targets and delayed orange feedback">

### Maximum stroke range

The outer frame always shows 100% of travel. The center guide follows the selected range. Before the first target, the handle marks that midpoint. Switching Anchor at top during playback eases the range offset over two seconds of generated targets. The graph shows the requested range immediately. Traces are cropped at the frame, so motion can extend beyond what you see. Queued movement can continue outside it. Anchor at top is locked during recording and Finish. Changing it while stopped does not start motion. Physical behavior is unverified. Stop first and keep clear of the full travel. Below 100%, a blue inner frame marks the selected range at the top or bottom. Touches in the dimmed area still control motion and map to the nearest endpoint.

<img src="docs/images/playing.png" width="240" alt="Top half selected in the simulator"> <img src="docs/images/ranges.png" width="240" alt="Bottom half selected in the simulator">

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

## Android comparison

[Compare the platforms](../README.md#compare-platforms). Both development builds include the offline simulator and slowdown controls. Physical comparison is tracked under [#20](https://github.com/HardOnTech/HardOnToys/issues/20) and [#25](https://github.com/HardOnTech/HardOnToys/issues/25).

| Android behavior | Web implementation |
| --- | --- |
| Either-thumb recording | Pointer capture, 20 ms samples, 60 second limit, bounded join and lift-to-loop |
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

The synthetic fixture in `tests/android.json` contains 20 ms samples and expected values from Android's LoopSmoother, MotionEngine.simplify at 0.70%, then LoopTiming.retime at 20%/s, 0.25× and 50% range. The tests compare smoothing to 1e-12 and exact retained timestamps. Mock tests exercise the normal connection flow, recording, thermal faults and Stop. On Windows Edge 160.0.4443.35 a guarded capability read succeeded on the first attempt after earlier failures. This did not exercise the retry on hardware. Actual Bluetooth throughput and physical stopping need operator verification.

[Preview notes](docs/releases/0.1.0-beta.3.md) · [Android app](../android/README.md) · [Motion Lab](../docs/motion-lab.md)

## Install on Android

Chrome on Android hides the in-app install control. Edge on Android also supports installation through its menu. Elsewhere, Looper shows the button only when the browser offers an installation prompt.

1. Open the hosted app in a regular Edge tab. Use HTTPS or the local development server on localhost. A downloaded HTML file cannot install itself.
2. Stop and disconnect. Open **☰ → Install app** and accept the browser prompt.
3. If there is no prompt, use **Add to phone** or **Install app** in the Edge menu. A shortcut may still open in a browser tab.
4. Launch Looper from the home screen and connect manually. Installation does not grant Bluetooth access. The hosted preview needs internet access for initial setup and updates. Offline launch depends on the cached app remaining on the phone.

<img src="docs/images/install-settings.png" width="300" alt="Install app at the top of Looper settings, above Try simulator">


Open online once to cache the interface. Stop and disconnect before closing all app windows for an update. Reopen online to update the cached version. Startup never restores a connection or starts playback. To remove the app, use your device’s app settings. Removing site data may also delete loops and preferences.

The header, browser tab and installed app use the Android launcher artwork. The 192 px icon is embedded in the standalone file. The hosted bundle needs index.html, sw.js, manifest.webmanifest and both PNG icons in the same project folder. Use a dedicated app subdirectory. The worker caches only the shell within its scope. Local validation uses `node tests/install.mjs` to test a nested localhost deployment with a synthetic install event, offline reload and a waiting update. The operator confirmed the install flow worked in Edge on Android. Offline relaunch on the phone still needs verification.

## Playback controls

Unavailable buttons are dimmed. During playback, **Edging** waits 5–15, 15–45 (default) or 30–90 seconds, then eases over two seconds to the lower of the current speed and your 25%, 50% or 75% target. Set these in Advanced. Tap Cancel during the delay or Restore afterwards. Moving the speed slider takes over. **Finish** cancels Edging and Shuffle, narrows the stroke and slows toward 0.25× over four seconds, then requests Stop. Both turn off Auto for this session. Use Stop for an immediate stop request. Verify physical standstill.

## Try the simulator

Disconnect first. Open Settings and select **Try simulator**. No Bluetooth device or permission is needed. A yellow graph label identifies simulation. Choose Slow ramp, Hold or Turn, or close settings and draw your own loops. The ten temporary slots start empty and support Shuffle. Exiting discards simulated recordings and restores the normal slots and settings.

The vertical slider follows the latest target. Its turquoise track fills from the bottom. Turquoise points show simulated target positions. Orange shows a delayed copy of the input when Measured position is on. Adjust the delay, freeze playback and advance the clock by 20 ms at a time. Link loss and 60 °C (140 °F) exercise the fault and Stop path. Exit and re-enter to reset a fault. To use hardware, exit, connect explicitly and start a new action. Simulation cannot verify motor behavior, physical safety or radio performance.

![Simulated motion with feedback controls](docs/images/simulator.png)

## Using either thumb

Turn on **Left-handed** in Settings to move the graph marker and vertical scrollbars to the left and reverse the playback buttons. The default is right-handed. New samples appear beside your thumb. Older samples move right in left-handed mode and left in right-handed mode. Both the turquoise targets and orange measurements follow this direction. In landscape, your thumb side holds Loop speed, Auto, the recording hint and the graph. The other half holds Settings, slots and playback buttons. Left-handed mode swaps the halves. In portrait, two rows of saved slots, the taller playback row and the thumb graph stay together at the bottom. Loop speed and Auto stay together above the slot hint while Settings scrolls separately. Inset arrows show which way to drag each handle, including the scrollbar.

Motor readings use the temperature unit in your regional settings when available. Otherwise, a US region uses °F and other regions use °C. The stop threshold stays at 60 °C (140 °F). Changing sides or rotating during a drag discards that recording. Choose outside simulation to save the preference.

![Left-handed landscape simulation](docs/images/left-landscape.png)

## Bluetooth connection troubleshooting

If beta.1 reports **Handy error 100004 on RPC 874**, close all Looper windows while disconnected and reopen the hosted app. Check **Settings → Advanced** for version 0.1.0-beta.3. For a downloaded copy, download the new HTML.

On compatible firmware, choose **Script speed** and **Jitter filter** while connected and stopped. The Web app remembers your choices locally and applies enabled options after HSP setup on each new recording or playback session. A rejected option prevents playback. Reconnect and uncheck it before trying again.

After pairing, RPC 713 reads the device capabilities. If the write completes without a reply, the browser shows **Retrying**, renews notifications and repeats that read once. A stalled write is not retried. Wait for **Ready**. If setup fails, disconnect other controllers and reconnect manually. Report the exact RPC message, OS and browser version without device identifiers.

A **no Bluetooth notifications** error means the browser received no data after subscribing. **No matching capability reply** means data arrived without the requested response. Both leave the controller offline. Windows Edge has exhibited the first failure with Handy2 firmware 4.4.0 ([#33](https://github.com/HardOnTech/HardOnToys/issues/33)).

## Live recording

During a drag, the browser interpolates timestamped finger positions for each 20 ms target in the Bluetooth queue. It includes intermediate pointer samples when available and holds the last known position between updates. The queue can introduce a delay. Lift to loop or use Stop to discard the drag. Physical response varies by device and browser.
