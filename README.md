# HardOnToys

Independent, open-source apps for adults who use connected devices. Each app includes its own setup instructions, safety guide and tests.

## Available apps

### <img src="apps/handy2-looper/android/docs/images/looper-icon.png" width="48" alt="" align="absmiddle"> [Handy2 Looper](apps/handy2-looper/README.md)

**Supported platforms** · [Android](apps/handy2-looper/android/README.md) and [Web](apps/handy2-looper/web/README.md) · Experimental


[Android side-by-side preview](apps/handy2-looper/android/docs/preview.md) includes named loops and two draggable range limits. The regular web controller retains the T/B controls while [Web Bluetooth integration](https://github.com/HardOnTech/HardOnToys/issues/89) is pending.

Draw a motion with your thumb and lift to repeat it. Save up to ten loops, shuffle between them or adjust speed, stroke range and smoothing. Use either hand in portrait or landscape. Both versions connect directly to Handy2 over Bluetooth without a relay or cloud account.

| Android | Web |
| :---: | :---: |
| <img src="apps/handy2-looper/android/docs/images/looper-simulator.png" width="220" alt="Android simulator with the vertical slider and turquoise target trace at 50% range"> | <img src="apps/handy2-looper/web/docs/images/playing.png" width="220" alt="Web simulator with turquoise targets and orange feedback at 50% range"> |
| [Install on Android](apps/handy2-looper/android/README.md#install-on-your-android-phone) · [User manual](apps/handy2-looper/android/docs/user-manual.md) | [Browser guide](apps/handy2-looper/web/README.md) · [Try the simulator](apps/handy2-looper/web/README.md#try-the-simulator) |

Both screenshots use synthetic data. [Compare features and browser compatibility](apps/handy2-looper/README.md#compare-platforms).

**Getting started without a development setup**

[Open Web preview](https://hardontech.github.io/HardOnToys/handy2-looper/) · [Download standalone HTML](https://github.com/HardOnTech/HardOnToys/releases/download/handy2-looper-web-v0.1.0-beta.3/handy2-looper-0.1.0-beta.3.html) · [Checksums and release notes](https://github.com/HardOnTech/HardOnToys/releases/tag/handy2-looper-web-v0.1.0-beta.3)

**Experimental Web preview for adults.** Start with **☰ → Try simulator**. Physical Stop, range transitions and some browser combinations still need supervised testing.

- **Android** — [Download the Android APK](https://github.com/HardOnTech/HardOnToys/releases/download/handy2-looper-android-v1.2.0-beta.2/handy2-looper-1.2.0-beta.2.apk) (experimental 1.2.0-beta.2, Android 8+). [Installation and updates](apps/handy2-looper/android/README.md#install-on-your-android-phone). Keep existing development installs if Android reports a signature conflict to avoid losing saved loops. The native app includes a notification Stop control.
- **Web** — Open [Handy2 Looper](https://hardontech.github.io/HardOnToys/handy2-looper/) in Edge or Chrome on Android. In Edge, use **☰ → Install app** when offered. Try the simulator without connecting hardware. [Windows Bluetooth is under investigation](https://github.com/HardOnTech/HardOnToys/issues/33).

**Before connecting**, read the [safety guide and disclaimer](apps/handy2-looper/docs/SAFETY.md) and [device requirements](apps/handy2-looper/docs/device-requirements.md). Touching the graph, selecting a loop or tapping Shuffle can start movement immediately. Locate Stop and keep the physical control within reach. Use at your own risk.

## Folder structure

```text
apps/
└── handy2-looper/
    ├── README.md          Platform comparison and setup links
    ├── docs/              Shared safety, device requirements and Motion Lab research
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

[Share an idea or report a bug](https://github.com/HardOnTech/HardOnToys/issues/new/choose) · [Browse issues](https://github.com/HardOnTech/HardOnToys/issues) · [Contributor guide](CONTRIBUTING.md) · [Privacy and security](SECURITY.md)

All changes go through pull requests. Documentation, tests and simulator feedback are welcome without hardware.

## License and independence

HardOnToys is licensed under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). Third-party components retain their respective licenses.

HardOnTech is an independent open-source project. It is not affiliated with, endorsed by, or sponsored by any device manufacturer. All trademarks and product names belong to their respective owners.
