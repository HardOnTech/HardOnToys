# <img src="docs/images/looper-icon.png" width="48" alt="" align="absmiddle"> Handy2 Looper

Android · **1.3.0-beta.1** · Experimental · Android 8 or later. [User manual](docs/user-manual.md) · [Safety](../docs/SAFETY.md) · [Web](../web/README.md)

**Updating from the previous release?** Existing loops retain their slots. The two handles replace the T/B controls. **Speed up loops for shorter strokes** defaults to on. At half range, 1× now plays at 2×. Review Settings → Playback before reconnecting.

## Install on your Android phone

You’ll need Android 8 or later, Bluetooth Low Energy and a Handy2. We tested the Handy2 Pro with firmware 4.4.0. The original Handy is unsupported. You can leave the factory settings in place.

[Download the Android APK](https://github.com/HardOnTech/HardOnToys/releases/download/handy2-looper-android-v1.3.0-beta.1/handy2-looper-1.3.0-beta.1.apk) · [Preview notes](docs/releases/1.3.0-beta.1.md). This experimental build has outstanding physical checks. Start in the offline simulator.

1. Open [HardOnToys Releases](https://github.com/HardOnTech/HardOnToys/releases) in your phone’s browser. Choose the newest **Handy2 Looper** entry. **Pre-release** means a test version. Read its known issues first.
2. Expand **Assets** and tap the file ending in **.apk**. Skip the source code and checksum files.
3. Open **Downloads** on your phone, tap the APK and choose **Install**. If prompted, check that the file came from this repository before allowing installation from your browser or file manager. [Turn that permission off again](https://support.google.com/pixelphone/answer/7391672?hl=en) afterward. Keep Play Protect enabled.
4. Tap **Open** and follow the steps below before touching the graph.

**Updating?** Download the newer APK and choose **Update**. If Android reports a conflict, stop. A locally built copy may have a different signature. Uninstalling can erase your saved loops and settings.

### Your first loop

Choose **Take a quick tour** on the empty offline controller or **Skip** to dismiss the invitation. Open **Help → Take the controller tour** to replay it. The nine illustrations use sample gestures without connecting to a device. Opening Help during playback leaves motion running.

<img src="docs/images/tour.png" width="270" alt="Illustrated controller tour with Back and Next controls">

1. Open **Connect → Try offline simulator**. Drag on the graph, lift to loop, then tap Stop. Hold the waveform to rename or clear it. Exit sim discards simulator data.
2. Before connecting, read the [device requirements](../docs/device-requirements.md). Secure the unloaded Handy2, clear its path, keep physical Stop nearby and close other controllers.
3. Choose FW4 BLE on the device. Tap **Connect → Scan for Handy2**. Allow Nearby devices and notifications when prompted. Earlier Android versions may require location permission for scanning. Choose your device and wait for Ready.
4. Touch or saved playback can start movement immediately. Use **Stop**, confirm standstill, then choose **Device → Disconnect**. Playback can continue in the background. Use the notification Stop control if available.

## Screenshots

These views use synthetic data in the shared controller. Phone and firmware behaviour still need [supervised verification](https://github.com/HardOnTech/HardOnToys/issues/25).

<img src="docs/images/controller.png" width="290" alt="Playback at 50% stroke with a 2× adjusted rate"> <img src="docs/images/playback-settings.png" width="290" alt="Settings showing the shorter stroke option">

## Offline simulator

Use **Settings → Simulator tools** for example loops, feedback delay, Freeze, Step and simulated faults. See the [offline simulator guide](docs/user-manual.md#offline-simulator).

## Playback controls

**Play** and **Resume** gradually bring the loop up to speed. Tap **Stop** to slow down and hold your place. Set **Settings → Advanced → Loop easing** from Off to 500 ms in 50 ms steps. The default is 250 ms. Bluetooth buffering can delay physical movement or stopping.

See [Playback](docs/user-manual.md#playback-controls), [editing recordings](docs/user-manual.md#manage-recordings) and [speed and travel](docs/user-manual.md#change-speed-and-travel).

## Build and test

Open this directory in Android Studio or use the commands below from `apps/handy2-looper/android`.

| Requirement | Setup |
| --- | --- |
| Bash on all platforms | Linux and macOS can use Bash in a terminal. On Windows install [Git for Windows](https://gitforwindows.org/) and open **Git Bash**. |
| JDK 17 | Set `JAVA_HOME` to the JDK directory. Check `java -version`. |
| Android SDK | Install platform 35, build tools 35.0.0 and platform tools. Accept the SDK licences. Set `ANDROID_HOME` to the SDK directory or configure `sdk.dir` in a local `local.properties`. |
| Gradle | The wrapper pins Gradle 8.7. The first run downloads Gradle and build dependencies. |

On Windows, use Windows paths with forward slashes in Git Bash, for example `export ANDROID_HOME="C:/Users/your-name/AppData/Local/Android/Sdk"`. On Linux and macOS use native absolute paths. Add the SDK's `platform-tools` directory to your PATH to use `adb`.

```bash
./test.sh
./build-apk.sh
```

Gradle bundles [the manual](docs/user-manual.md) with the APK. The **?** panel provides concise offline help in the shared controller.

The test script runs the local JVM tests without a phone. The build script runs the tests, Android lint and a debug APK build. Find the APK in `dist/handy2-looper.apk`. Both scripts use Bash and the bundled wrapper. The app code is under `src/main/kotlin` and the JUnit tests under `tests/kotlin`.

## Install and use

These USB installation steps are for developers. For a phone-only installation, see [Install on your Android phone](#install-on-your-android-phone).

Enable USB debugging, authorize your computer and check the connected device before installing.

```bash
adb devices
adb install -r dist/handy2-looper.apk
```

Keep the sibling controller folder when building. The regular debug build updates a matching development installation. For an isolated simulator build, use `./gradlew --project-cache-dir .gradle/preview -PlooperPreview assembleDebug`. The two packages do not share data. After installing web development dependencies, run `node tests/loop-menu.cjs` to test the shared gestures.

## Bluetooth fault

Use physical Stop if the app loses contact. Confirm standstill, resolve the warning and reconnect manually. [Troubleshooting](docs/user-manual.md#troubleshooting).

## Background and safety

Android queues extra movement during recorded playback when you switch apps. This helps cover brief scheduling delays and temperature checks. On return, speed changes can take about 200 ms longer to reach the device. The notification Stop control bypasses loop easing. Confirm standstill and use the physical Stop if needed.

Stop and disconnect before leaving the device. A live drag is cancelled when leaving the app, but loop playback may continue. [Safety guide](../docs/SAFETY.md).

## Protocol references and validation

The minimal protobuf wire implementation follows the manufacturer's
[public FW4 RPC schema](https://gitlab.com/sweettechas/public/handy-public-rpc/-/tree/main/public/proto).
The BLE service/TX/RX identifiers are also demonstrated by the
[FW4 HSP Android example](https://github.com/Pokerface704/Simple-theHandy-BLE-v4-HSP-Debugger).
The implementation here is independent; it does not embed third-party app code.

Core tests cover RPC messages/errors, bounded transitions, looping beyond the
touch timeout, Stop clearing, and stale touch detection. The 1.2.0-beta.1 development build passed 24 JVM tests. On the test phone, an in-place upgrade preserved all ten recordings. On the test phone at 0.25× with Auto off, Shuffle switched from slot 2 to slot 9. Stop in the playback row and Stop in offline help each returned the app to Paused. These checks verified the app state. A later idle disconnect displayed Fault and required a manual reconnect to Ready. Background Stop, physical standstill and timing still need verification under [#7](https://github.com/HardOnTech/HardOnToys/issues/7).

## License

Handy2 Looper is licensed under the [GNU General Public License, version 3 only](../../../LICENSE) (`GPL-3.0-only`).
Third-party components retain their respective licenses.
