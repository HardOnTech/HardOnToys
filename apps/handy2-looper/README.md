# <img src="android/docs/images/looper-icon.png" width="48" alt="" align="absmiddle"> Handy2 Looper

[Android side-by-side preview](android/docs/preview.md) includes named loops and two draggable range limits. The regular web controller retains the T/B controls while [Web Bluetooth integration](https://github.com/HardOnTech/HardOnToys/issues/89) is pending.


**Supported platforms** · [Android](android/README.md) and [Web](web/README.md) · Experimental

Drag vertically with either thumb, then lift to loop. Tap a numbered slot to replay it or turn on Shuffle to change loops. **Play** resumes a paused loop. When Ready, Play starts the blue slot from the beginning. This is the last played saved loop, or the first available slot if that loop is missing. With no saved loops, draw one first. The app remembers up to ten recordings locally. A disk marks a saved loop, a pulsing red dot marks the recording destination and a green triangle marks playback. Hold a saved slot for 1.6 seconds to delete it. The trash icon flashes faster as deletion approaches. Release while the trash icon is visible to cancel. The final 10 seconds count down on the graph. At 60 seconds the app keeps the take and requests Stop. Lift your finger and check that motion has stopped before pressing Play. Android and browser storage are separate.

Read the [safety guide](docs/SAFETY.md) and [device requirements](docs/device-requirements.md) before connecting. Keep the physical Stop accessible. The full graph can start movement. Opening help leaves playback running.

## Compare platforms

| Feature | [Android](android/README.md) | [Web](web/README.md) |
| --- | --- | --- |
| Preview | <img src="android/docs/images/handy2-looper.png" width="208" alt="Android playback with a synthetic loop"> | <img src="web/docs/images/playing.png" width="208" alt="Web simulation with a synthetic loop"> |
| Getting started | [APK and updates](android/README.md#install-on-your-android-phone) · [First loop](android/README.md#your-first-loop) | [Build and open](web/README.md#build-and-test) · [Browser guide](web/README.md#first-loop) |
| One-handed use | Either hand, fixed slots above playback | Either hand, fixed slots above playback |
| Recording and playback | Drag, lift, slots, Shuffle, Play and Stop | Same controls, plus mouse input and Escape to stop |
| Motion settings | Speed, Auto, range, smoothing, reduction, minimum speed and Bluetooth interval | Same controls. Browser timing can differ. |
| Feedback | Battery, motor temperature, target dots and optional measured positions | Same readings on compatible hardware. Simulator feedback is synthetic. |
| Slowdown controls | [Edging and Finish](android/docs/user-manual.md#playback-controls) | [Edging and Finish](web/README.md#playback-controls) |
| Simulation | [Offline simulator](android/docs/user-manual.md#offline-simulator) | [Offline examples, stepping and fault tests](web/README.md#try-the-simulator) |
| Leaving the app | Background playback can continue. Stop is available in the notification. | Keep the tab visible. Hiding it requests Stop. |
| Help | **?** opens the [bundled manual](android/docs/user-manual.md) | **?** opens the built-in browser guide |
| Preview notes | [Android 1.2.0-beta.2](android/docs/releases/1.2.0-beta.2.md) | [Web 0.1.0-beta.3](web/docs/releases/0.1.0-beta.3.md) |

## Compatibility and availability

The reference device is a Handy2 Pro with firmware 4.4.0. The original Handy is unsupported. Use one controller at a time. Stop, confirm standstill and disconnect before switching apps.

- **Android app** requires Android 8 or later and Bluetooth Low Energy. [Download the Android APK](https://github.com/HardOnTech/HardOnToys/releases/download/handy2-looper-android-v1.2.0-beta.2/handy2-looper-1.2.0-beta.2.apk) · Experimental 1.2.0-beta.2. Read the installation guide before updating a development build.
- **Web on Android** worked in manual tests with Chrome and Edge. The operator also confirmed installation in Edge. [Mobile verification](https://github.com/HardOnTech/HardOnToys/issues/20) continues.
- **Web on Windows** can run the simulator. Edge and Chrome initially paired without receiving notifications. A later Windows Edge capability read succeeded. Full Windows playback remains unverified. See [#33](https://github.com/HardOnTech/HardOnToys/issues/33).
- **Web · Experimental** · [Open Web preview](https://hardontech.github.io/HardOnToys/handy2-looper/) · [Download standalone HTML](https://github.com/HardOnTech/HardOnToys/releases/download/handy2-looper-web-v0.1.0-beta.3/handy2-looper-0.1.0-beta.3.html) · [Checksums and release notes](https://github.com/HardOnTech/HardOnToys/releases/tag/handy2-looper-web-v0.1.0-beta.3). Try the simulator before connecting. Physical verification remains open.

## Further reading

[Android gallery](android/README.md#screenshots) · [Browser guide](web/README.md) · [Motion Lab research and graphs](docs/motion-lab.md) · [Privacy](../../SECURITY.md) · [GPL-3.0-only](../../LICENSE)

Handy2 Looper is an independent project with no manufacturer affiliation or endorsement.
