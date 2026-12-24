# HardOnToys

Independent apps for controlling connected devices. Each app has its own source, tests, build instructions and safety guide.

HardOnTech is an independent open-source project. It is not affiliated with, endorsed by, or sponsored by any device manufacturer. All trademarks and product names belong to their respective owners.

## Want Handy2 Looper on your Android phone?

**There’s no app download yet.** Handy2 Looper is still in testing. It isn’t on Google Play, and the ZIP files on GitHub contain source code that Android can’t install.

[Follow the first release](https://github.com/HardOnTech/HardOnToys/issues/4) or bookmark [Downloads](https://github.com/HardOnTech/HardOnToys/releases). Once the Android installer is available, you’ll be able to install it on your phone without a computer.

**Already have a test build?** [Connect and try your first loop](apps/handy2-looper/README.md#your-first-loop). You can skip the developer instructions.

## Available apps

### <img src="apps/handy2-looper/docs/images/looper-icon.png" width="38" alt="" align="absmiddle"> [Handy2 Looper](apps/handy2-looper/README.md) · Android · Experimental

<img align="right" width="210" src="apps/handy2-looper/docs/images/handy2-looper.png" alt="Handy2 Looper playing loop 9 with the motion curve and sample points visible on the graph">

Handy2 Looper is designed for one-handed control with your **right thumb**. Drag up or down on the lower graph to guide the device, then lift your thumb to loop the motion. There is currently no left-handed layout. Handy2 Looper connects directly to the Handy2 over Bluetooth without a relay or cloud account.

- Save up to ten patterns on the phone. Replay a slot or let **Shuffle** pick the next loop at random.
- Adjust playback speed and stroke range. Open **☰ → Advanced** to tune smoothing and point reduction. Settings are saved locally and scroll above the fixed thumb area.
- Compare scheduled targets with measured positions on the graph. Check battery, motor temperature and playback state in the header.

Find **Stop** at the right of the fixed row above the graph. The entire graph responds to touch. **Shuffle** can start playback immediately. Tap **?** for the offline user manual. [See the controls and settings](apps/handy2-looper/README.md#screenshots).

**Use at your own risk.** Read the [safety guide and disclaimer](apps/handy2-looper/docs/SAFETY.md) before connecting. Normal playback does not require overclocking.

[User manual](apps/handy2-looper/docs/user-manual.md) · [Device requirements](apps/handy2-looper/docs/device-requirements.md) · [Build and install](apps/handy2-looper/README.md#build-and-test) · [Motion Lab findings](apps/handy2-looper/docs/motion-lab.md) · [Tracking issue](https://github.com/HardOnTech/HardOnToys/issues/1)

<br clear="right">

## Contributing

Have a feature idea, a device you would like to see supported or a bug to report? [Browse the issues](https://github.com/HardOnTech/HardOnToys/issues) or [start a new topic](https://github.com/HardOnTech/HardOnToys/issues/new/choose). You can contribute docs, tests and feedback without owning hardware.

Read the [contributor guide](CONTRIBUTING.md) before submitting changes. Once the repository is public, all changes go through a pull request.

## Folder structure

```text
apps/
└── handy2-looper/             Android Studio and Gradle project root
    ├── README.md              Setup, installation and controls
    ├── src/main/              Kotlin source, Android manifest and resources
    ├── tests/kotlin/          JVM regression tests
    ├── docs/                  Device requirements, safety and research
    │   └── images/            App screenshots and Motion Lab graphs
    ├── gradle/wrapper/        Pinned Gradle distribution configuration
    ├── build.gradle.kts       Android build and dependencies
    ├── settings.gradle.kts    Project and repository configuration
    ├── gradlew                Gradle wrapper launcher
    ├── gradlew.bat            Windows Gradle launcher
    ├── test.sh                Run the tests
    └── build-apk.sh           Test, lint and build the debug APK
```

Add each new app under `apps/<app-name>/`. Introduce a top-level `shared/` directory when two or more apps use the same code.

## Developer quick start

**Bash is required on Windows, Linux and macOS.** On Windows, run these commands in [Git Bash](https://gitforwindows.org/). Follow the app's [setup guide](apps/handy2-looper/README.md#build-and-test) for JDK 17 and Android SDK 35.

```bash
cd apps/handy2-looper
./test.sh
./build-apk.sh
```

The APK is written to `dist/handy2-looper.apk` inside the app directory.

[Privacy, permissions and security reporting](SECURITY.md)

## License

HardOnToys is licensed under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`).
Third-party components retain their respective licenses.
