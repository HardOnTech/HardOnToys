# <img src="android/docs/images/looper-icon.png" width="48" alt="" align="absmiddle"> Handy2 Looper

**Supported platforms** · [Android](android/README.md) and [Web](web/README.md) · Experimental

Draw vertically with either thumb and lift to loop. Tap a waveform to play. Hold for Rename and Clear. When offline, pencil icons mark editable loops and a tap opens the menu. Both apps store up to ten loops locally, in separate libraries.

Choose **Take a quick tour** on the empty offline controller or **Skip** to dismiss the invitation. Open **Help → Take the controller tour** to replay it. The nine illustrations use sample gestures without connecting to a device. Opening Help during playback leaves motion running.

Shorter strokes play faster by default, up to 2×. Stop and disconnect before adjusting the range or changing this option in Settings → Playback.

Read the [safety guide](docs/SAFETY.md) and [device requirements](docs/device-requirements.md) before connecting. Keep the physical Stop accessible. The full graph can start movement. Opening help leaves playback running.

## Compare platforms

**Play** and **Resume** gradually bring the loop up to speed. Tap **Stop** to slow down and hold your place. Set **Settings → Advanced → Loop easing** from Off to 500 ms in 50 ms steps. The default is 250 ms. Bluetooth buffering can delay physical movement or stopping.

| Feature | [Android](android/README.md) | [Web](web/README.md) |
| --- | --- | --- |
| Preview | <img src="android/docs/images/controller.png" width="208" alt="Android playback with Stop and two range handles"> | <img src="web/docs/images/playing.png" width="208" alt="Web simulator with the target path and Play and Stop controls"> |
| Getting started | [APK and updates](android/README.md#install-on-your-android-phone) · [First loop](android/README.md#your-first-loop) | [Build and open](web/README.md#build-and-test) · [Browser guide](web/README.md#first-loop) |
| One-handed use | Either hand, fixed slots above playback | Either hand, fixed slots above playback |
| Recording and playback | Drag, lift, slots, Shuffle, Play and Stop | Same controls, plus mouse input and Escape to stop |
| Motion settings | Speed, Auto, range, smoothing, reduction, minimum speed and Bluetooth interval | Same controls. Browser timing can differ. |
| Feedback | Battery, motor temperature, target dots and optional measured positions | Same readings on compatible hardware. Simulator feedback is synthetic. |
| Slowdown controls | [Edging and Finish](android/docs/user-manual.md#playback-controls) | [Edging and Finish](web/README.md#playback-controls) |
| Simulation | [Offline simulator](android/docs/user-manual.md#offline-simulator) | [Offline examples, stepping and fault tests](web/README.md#try-the-simulator) |
| Leaving the app | Background playback can continue. Stop is available in the notification. | Keep the tab visible. Hiding it requests Stop. |
| Help | **?** opens offline help. See the [full manual](android/docs/user-manual.md) | **?** opens the built-in browser guide |
| Preview notes | [Android 1.3.0-beta.1](android/docs/releases/1.3.0-beta.1.md) | [Web 0.2.0-beta.1](web/docs/releases/0.2.0-beta.1.md) |

## Compatibility and availability

The reference device is a Handy2 Pro with firmware 4.4.0. The original Handy is unsupported. Use one controller at a time. Stop, confirm standstill and disconnect before switching apps.

- **Android app** requires Android 8 or later and Bluetooth Low Energy. [Download the Android APK](https://github.com/HardOnTech/HardOnToys/releases/download/handy2-looper-android-v1.3.0-beta.1/handy2-looper-1.3.0-beta.1.apk) · Experimental 1.3.0-beta.1. Read the installation guide before updating a development build.
- **Web on Android** worked in manual tests with Chrome and Edge. The operator also confirmed installation in Edge. [Mobile verification](https://github.com/HardOnTech/HardOnToys/issues/20) continues.
- **Web on Windows** can run the simulator. Edge and Chrome initially paired without receiving notifications. A later Windows Edge capability read succeeded. Full Windows playback remains unverified. See [#33](https://github.com/HardOnTech/HardOnToys/issues/33).
- **Web · Experimental** · [Open Web preview](https://hardontech.github.io/HardOnToys/handy2-looper/) · [Download standalone HTML](https://github.com/HardOnTech/HardOnToys/releases/download/handy2-looper-web-v0.2.0-beta.1/handy2-looper-0.2.0-beta.1.html) · [Checksums and release notes](https://github.com/HardOnTech/HardOnToys/releases/tag/handy2-looper-web-v0.2.0-beta.1). Try the simulator before connecting. Physical verification remains open.

## Further reading

[Android gallery](android/README.md#screenshots) · [Browser guide](web/README.md) · [Motion Lab research and graphs](docs/motion-lab.md) · [Privacy](../../SECURITY.md) · [GPL-3.0-only](../../LICENSE)

Handy2 Looper is an independent project with no manufacturer affiliation or endorsement.
