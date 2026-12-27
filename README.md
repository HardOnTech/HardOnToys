# HardOnToys

Independent, open-source apps for adults who use connected devices. Each app includes its own setup instructions, safety guide and tests. Handy2 Looper also offers an illustrated tour from Help.

## Available apps

### <img src="apps/handy2-looper/android/docs/images/looper-icon.png" width="48" alt="" align="absmiddle"> [Handy2 Looper](apps/handy2-looper/README.md)

**Supported platforms** · [Android](apps/handy2-looper/android/README.md) and [Web](apps/handy2-looper/web/README.md) · Experimental

Draw with your thumb and lift to repeat. Hold a waveform to rename or clear it, even offline. Save up to ten loops, shuffle between them or adjust speed, stroke range and smoothing. Adjust how quickly loops start and pause. Use either hand in portrait or landscape. Both versions connect directly to Handy2 over Bluetooth without a relay or cloud account.

| Android | Web |
| :---: | :---: |
| <img src="apps/handy2-looper/android/docs/images/controller.png" width="220" alt="Android playback with Stop and two range handles"> | <img src="apps/handy2-looper/web/docs/images/playing.png" width="220" alt="Web simulator with the target path and Play and Stop controls"> |
| [Install on Android](apps/handy2-looper/android/README.md#install-on-your-android-phone) · [User manual](apps/handy2-looper/android/docs/user-manual.md) | [Browser guide](apps/handy2-looper/web/README.md) · [Try the simulator](apps/handy2-looper/web/README.md#try-the-simulator) |

Both screenshots use synthetic data. [Compare features and browser compatibility](apps/handy2-looper/README.md#compare-platforms).

**Getting started without a development setup**

[Open Web preview](https://hardontech.github.io/HardOnToys/handy2-looper/) · [Download standalone HTML](https://github.com/HardOnTech/HardOnToys/releases/download/handy2-looper-web-v0.2.0-beta.1/handy2-looper-0.2.0-beta.1.html) · [Checksums and release notes](https://github.com/HardOnTech/HardOnToys/releases/tag/handy2-looper-web-v0.2.0-beta.1)

**Experimental Web preview for adults.** Start with **☰ → Try simulator**. Physical Stop, range transitions and some browser combinations still need supervised testing.

- **Android** — [Download the Android APK](https://github.com/HardOnTech/HardOnToys/releases/download/handy2-looper-android-v1.3.0-beta.1/handy2-looper-1.3.0-beta.1.apk) (experimental 1.3.0-beta.1, Android 8+). [Installation and updates](apps/handy2-looper/android/README.md#install-on-your-android-phone). Keep existing development installs if Android reports a signature conflict to avoid losing saved loops. The native app includes a notification Stop control.
- **Web** — Open [Handy2 Looper](https://hardontech.github.io/HardOnToys/handy2-looper/) in Edge or Chrome on Android. In Edge, use **☰ → Install app** when offered. Try the simulator without connecting hardware. [Windows Bluetooth is under investigation](https://github.com/HardOnTech/HardOnToys/issues/33).

**Shorter strokes now play faster by default**, up to 2×. Change this in Settings → Playback while stopped. **Before connecting**, read the [safety guide and disclaimer](apps/handy2-looper/docs/SAFETY.md) and [device requirements](apps/handy2-looper/docs/device-requirements.md). Touching the graph, selecting a loop or tapping Shuffle can start movement immediately. Locate Stop and keep the physical control within reach. Use at your own risk.

## Folder structure

```text
apps/
└── handy2-looper/
    ├── README.md          Platform comparison and setup links
    ├── docs/              Shared safety, device requirements and Motion Lab research
    ├── controller/        Shared controller layout and gestures
    ├── android/           Kotlin app and Android Studio project
    │   ├── src/           App source and resources
    │   ├── tests/         JVM tests
    │   └── docs/          Offline manual, screenshots and release notes
    └── web/               TypeScript app and standalone HTML build
        ├── src/           Browser UI, Bluetooth and simulator
        ├── worker/        Offline cache and updates
        ├── tests/         Motion, browser and installation tests
        └── docs/          Screenshots and release notes
```

## Developer quick start

Use Bash on Linux or macOS and Git Bash on Windows. Follow the [Android build guide](apps/handy2-looper/android/README.md#build-and-test) for JDK 17 and Android SDK 35, or the [web build guide](apps/handy2-looper/web/README.md#build-and-test) for Node.js and npm.

```bash
# From the repository root, choose the platform you want to build.
(cd apps/handy2-looper/android && ./build-apk.sh)
(cd apps/handy2-looper/web && npm ci && npm test)
```

Builds write to each platform’s own `dist/` directory. [Motion Lab research and graphs](apps/handy2-looper/docs/motion-lab.md) explain the smoothing and timing work behind the controller.

## Contributing

Join [GitHub Discussions](https://github.com/HardOnTech/HardOnToys/discussions) to follow releases or help shape the apps.

- Follow [Announcements](https://github.com/HardOnTech/HardOnToys/discussions/categories/announcements) for release notes and feedback on each version.
- Share a feature request in [Ideas](https://github.com/HardOnTech/HardOnToys/discussions/categories/ideas) or add your use case to an existing thread.
- Ask how to get involved in [General](https://github.com/HardOnTech/HardOnToys/discussions/categories/general) or [browse open issues](https://github.com/HardOnTech/HardOnToys/issues).

All changes go through pull requests. Documentation, tests and simulator feedback are welcome without hardware.

[Report a bug](https://github.com/HardOnTech/HardOnToys/issues/new?template=bug.md) · [Contributor guide](CONTRIBUTING.md) · [Privacy and security](SECURITY.md)

## License and independence

HardOnToys is licensed under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). Third-party components retain their respective licenses.

HardOnTech is an independent open-source project. It is not affiliated with, endorsed by, or sponsored by any device manufacturer. All trademarks and product names belong to their respective owners.
