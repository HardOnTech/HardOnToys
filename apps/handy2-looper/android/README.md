# <img src="docs/images/looper-icon.png" width="48" alt="" align="absmiddle"> Handy2 Looper

The [new Android controller](docs/preview.md) supports a side-by-side preview or an in-place debug upgrade. It adds named loops, draggable limits and faster playback for shorter strokes by default. The regular web controller retains the T/B controls while [Web Bluetooth integration](https://github.com/HardOnTech/HardOnToys/issues/89) is pending.


HardOnTech is an independent open-source project. It is not affiliated with, endorsed by, or sponsored by any device manufacturer. All trademarks and product names belong to their respective owners.

Handy2 Looper is designed to make it easy to control the device with the thumb of the hand holding your phone. Turn on **Left-handed** in Settings to move the graph marker and vertical scrollbars to the left and reverse the playback buttons. The default is right-handed. New samples appear beside your thumb. Older samples move right in left-handed mode and left in right-handed mode. Both the turquoise targets and orange measurements follow this direction. In landscape, your thumb side holds Loop speed, Auto, the recording hint and the graph. The other half holds Settings, slots and playback buttons. Left-handed mode swaps the halves. In portrait, two rows of saved slots, the taller playback row and the thumb graph stay together at the bottom. Loop speed and Auto stay together above the slot hint while Settings scrolls separately. Inset arrows show which way to drag each handle, including the scrollbar.

Motor readings use the temperature unit in your regional settings when available. Otherwise, a US region uses °F and other regions use °C. The stop threshold stays at 60 °C (140 °F). Changing sides or rotating during a drag discards that recording. Move your thumb up and down on the graph to record a motion, then lift your thumb to loop it. Touching the graph can start movement immediately.

The Kotlin Android app stores up to ten loops locally. It communicates directly with the Handy2 over FW4 HSP.

**[Read the user manual](docs/user-manual.md)** or tap **?** at the top right of the app for the same guide offline. Opening help leaves playback running and keeps Stop available. Tap **×** or Android Back to return.

> **Use at your own risk.** Unexpected motion or loss of control can cause injury or damage. To the fullest extent allowed by law, the authors and maintainers accept no liability for injury or damage and do not provide hardware repair, replacement or reimbursement. Read the [safety disclaimer](../docs/SAFETY.md) and [Handy's overclocking warning](https://intercom.help/ohdoki/en/articles/12084133-how-to-overclock-your-handy-2) before experimenting.

[Device requirements and firmware settings](../docs/device-requirements.md) · [Motion Lab results](../docs/motion-lab.md) · [Compare Android and Web](../README.md#compare-platforms) · [Web guide](../web/README.md)

## Install on your Android phone

You’ll need Android 8 or later, Bluetooth Low Energy and a Handy2. We tested the Handy2 Pro with firmware 4.4.0. The original Handy is unsupported. You can leave the factory settings in place.

[Download the Android APK](https://github.com/HardOnTech/HardOnToys/releases/download/handy2-looper-android-v1.2.0-beta.2/handy2-looper-1.2.0-beta.2.apk) · [Preview notes](docs/releases/1.2.0-beta.2.md). This experimental build has outstanding physical checks. Start in the offline simulator.

1. Open [HardOnToys Releases](https://github.com/HardOnTech/HardOnToys/releases) in your phone’s browser. Choose the newest **Handy2 Looper** entry. **Pre-release** means a test version. Read its known issues first.
2. Expand **Assets** and tap the file ending in **.apk**. Skip the source code and checksum files.
3. Open **Downloads** on your phone, tap the APK and choose **Install**. If prompted, check that the file came from this repository before allowing installation from your browser or file manager. [Turn that permission off again](https://support.google.com/pixelphone/answer/7391672?hl=en) afterward. Keep Play Protect enabled.
4. Tap **Open** and follow the steps below before touching the graph.

**Updating?** Download the newer APK and choose **Update**. If Android reports a conflict, stop. A locally built copy may have a different signature. Uninstalling can erase your saved loops and settings.

### Your first loop

1. Read the [safety guide](../docs/SAFETY.md). Secure the device, leave it unloaded, clear the full travel path and keep its physical Stop control within reach.
2. Close other controller apps. Turn on Bluetooth on your phone. Wait for the Handy2 to finish starting up and select **BLE** or **Wi-Fi + BLE** on the device.
3. Open Handy2 Looper, tap **Connect**, allow the requested permissions and choose your Handy2. Wait for **Ready**.
4. In portrait, **Stop** is above the graph. In landscape, **Stop** is at the bottom of the button panel, nearest the graph. Leave **Auto** off. **Touching the graph can start movement immediately.** Drag your thumb up and down a short distance, then lift it to repeat the motion.
5. Tap **Stop** and check that motion has ceased. If it continues or the app says **Stop NOT confirmed**, use the physical Stop immediately. Tap **Disconnect** when finished.

Tap **?** for the [offline manual](docs/user-manual.md). Opening help leaves playback running.

## Screenshots

The [simulator](#offline-simulator) shows the current vertical slider. The connected phone images below predate the turquoise trace and are [awaiting a supervised refresh](https://github.com/HardOnTech/HardOnToys/issues/25).

These views use the 1.2.0-beta.1 Android UI on a Galaxy S25 Ultra with synthetic loops, readings and connection states. The offline preview had no Bluetooth permissions. The traces illustrate the controls. [Physical checks](https://github.com/HardOnTech/HardOnToys/issues/25) are tracked separately.

| Ready | Playing with Shuffle | Paused |
| --- | --- | --- |
| <img src="docs/images/looper-connected.png" width="270" alt="Ready with ten saved loops and Auto off"> | <img src="docs/images/handy2-looper.png" width="270" alt="Slot 4 in green with blue targets and orange feedback"> | <img src="docs/images/looper-paused.png" width="270" alt="Paused with slot 4 in amber and Play enabled"> |

| Settings | Advanced | Device and timing options |
| --- | --- | --- |
| <img src="docs/images/looper-settings.png" width="270" alt="Left-handed preference and maximum stroke range"> | <img src="docs/images/looper-advanced.png" width="270" alt="Smoothing, point reduction, minimum speed and Bluetooth interval"> | <img src="docs/images/looper-options.png" width="270" alt="Measured position enabled, Edging delay 15–45 seconds and target 25 percent"> |

| Edging timer | Slowed down | Finish |
| --- | --- | --- |
| <img src="docs/images/looper-edging.png" width="270" alt="Waiting with Cancel available"> | <img src="docs/images/looper-restore.png" width="270" alt="Slow at 0.25× with Restore available"> | <img src="docs/images/looper-finish.png" width="270" alt="Finishing with Easing displayed and Stop available"> |

| Help during playback | Help while paused | Connection loss |
| --- | --- | --- |
| <img src="docs/images/looper-help-playing.png" width="270" alt="Stop remains red and accessible in help"> | <img src="docs/images/looper-help.png" width="270" alt="Offline manual showing the Paused status"> | <img src="docs/images/bluetooth-fault.png" width="270" alt="Bluetooth fault with an unconfirmed Stop warning"> |

These Android captures predate the docked slots and speed controls, arrow handles and recording countdown. The landscape example below uses the current Web simulator. See the [web recording preview](../web/docs/images/recording.png) for the destination and timer. Updated phone captures are tracked in [#25](https://github.com/HardOnTech/HardOnToys/issues/25).

![Left-handed landscape layout shown in the Web simulator](../web/docs/images/left-landscape.png)

## Offline simulator

<img src="docs/images/looper-simulator.png" width="270" alt="Android simulator frozen on a synthetic Slow ramp with a turquoise target trace, orange delayed feedback and the +20 ms button">

Start with Bluetooth disconnected. Open Settings and choose **Try simulator**. Pick Slow ramp, Hold or Turn, or draw on the graph. The orange line shows delayed synthetic feedback. You can adjust the delay without connecting a device.

1. Choose **Slow ramp**, then **Freeze**. Tap **+20 ms** to advance the simulated clock while the status stays **Frozen**. **Continue** resumes the simulation.
2. Tap **Link loss** to try a fault. The status changes to **Link lost** and Play becomes unavailable. You can also simulate a 60 °C (140 °F) fault.
3. Choose **Exit sim** to discard the temporary slots and settings. Reopen the simulator for a fresh session.

The remaining hardware checks are tracked in [#25](https://github.com/HardOnTech/HardOnToys/issues/25).

## Playback controls

Unavailable buttons are dimmed. Edging and Finish require active loop playback.

**Edging** starts one random delay while a loop plays. Choose 5–15, 15–45 (default) or 30–90 seconds and a target of 25% (default), 50% or 75% under Advanced before tapping. While Waiting, tap Cancel to keep the current speed. Otherwise the slider shows the speed easing down over two seconds, then holding steady. Shuffle can still change loops. A higher target never speeds up a slower loop. Tap Restore to return to the previous speed, or move the speed slider to take over.

**Finish** immediately cancels Edging and Shuffle. Over four seconds it slows toward 0.25× and narrows travel around the current commanded position, then requests Stop. Starting another loop requires your input. You decide when to tap Finish. There is no automatic detection.

Both actions turn off Auto for this session and leave saved preferences and loops intact. Stop, disconnect and faults cancel pending actions. **Use Stop for an immediate stop request.** Bluetooth buffering, minimum speed and device limits affect the physical response. If motion continues, use the device Stop button.

The **Shuffle** button can start a prepared loop immediately. Turning Shuffle off leaves the current loop playing. Tap **Stop** to pause. Tap a numbered slot to play it directly. The active slot turns green. **Stop** pauses a saved loop and turns the slot amber. **Play** resumes it. When Ready, Play starts the blue slot from the beginning. This is the last played saved loop, or the first available slot if that loop is missing. With no saved loops, draw one first. The entire graph below the buttons is touch-sensitive, including the lower-left corner where older builds placed Stop.

During playback, turquoise dots show targets acknowledged by the device. The orange line connects sampled positions. Turn on **Measured position** under **Advanced** to compare the two. See [Bluetooth fault](#bluetooth-fault) if the phone cannot confirm a stop.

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

Gradle bundles [docs/user-manual.md](docs/user-manual.md) as the offline manual. After editing it, rebuild and reinstall the APK to update **?** on the phone. The repository and app share one source file.

The test script runs the local JVM tests without a phone. The build script runs the tests, Android lint and a debug APK build. Find the APK in `dist/handy2-looper.apk`. Both scripts use Bash and the bundled wrapper. The app code is under `src/main/kotlin` and the JUnit tests under `tests/kotlin`.

## Install and use

These USB installation steps are for developers. For a phone-only installation, see [Install on your Android phone](#install-on-your-android-phone).

Enable USB debugging, authorize your computer and check the connected device before installing.

```bash
adb devices
adb install -r dist/handy2-looper.apk
```

The application ID remains `app.handy.phone.direct`. Use the same signing key as the installed app to preserve recordings. If the signatures differ, stop and back up your data before considering an uninstall. Keep recordings, SDK paths and signing keys local.

1. Stop the existing desktop/cloud controller and close other Bluetooth clients.
2. Put the device in **FW4 BLE or Wi-Fi+BLE**, not Legacy BLE.
3. Open Handy2 Looper and grant Nearby devices and notification permissions.
   Android 8–11 also require location permission (and may require Location to be
   enabled) for BLE scanning.
4. **Connect** and select the device. After a successful connection,
   the app remembers it and attempts to reconnect on a later app launch.
   If Bluetooth or permissions are unavailable, enable them and connect manually. The device
   is prepared automatically. Connecting does not start motion.
5. Touch the stroke area below the controls to record; lift to loop. Each
   recording fills the lowest empty slot, up to 10. A new touch replaces playback
   without restarting the device stream. A disk marks a saved loop, a pulsing red dot marks the recording destination and a green triangle marks playback. Hold a saved slot for 1.6 seconds to delete it. The trash icon flashes faster as deletion approaches. Release while the trash icon is visible to cancel. The final 10 seconds count down on the graph. At 60 seconds the app keeps the take and requests Stop. Lift your finger and check that motion has stopped before pressing Play. If all ten slots are full, the take stays in memory. Stop first, then hold a slot you are willing to delete. Tap + to save the temporary take there. Save it before disconnecting or leaving. A new recording is blocked while a temporary take needs saving.
6. Tap a slot to play it; hold a slot to clear it. Turn **Shuffle** on to choose
   another saved loop after each cycle; the button is highlighted while on.
   Turn it off or tap a slot to stop random selection. Loop changes blend from
   the last scheduled motion. The loop-speed
   slider adjusts playback from 0.25x to 2.00x (default 1.00x), without changing
   live touch input or the stored recording. Changes take effect after the
   already queued Bluetooth motion. Check **Auto** to increase the speed
   linearly to 2.00x over a random 5–12 minutes. Dragging pauses the increase;
   releasing the slider starts a new random 5–12 minute ramp from that speed.
   Auto stays checked at 2.00x until turned off. Auto increases speed only during loop playback. On connection with Auto enabled, playback speed starts at the saved manual speed or 1×, whichever is lower.
7. The red square **Stop** button sends a device Stop and pauses the loop.
   The app prepares the device again without starting motion. **Play**
   resumes the loop near its paused phase; touching the stroke area or tapping a
   slot starts new playback. The fixed playback row has **Shuffle**, **Edging** and **Finish**,
   followed by **Play** and **Stop**. The whole graph is touch-sensitive. Saved slots persist
   across Stop, disconnect, and app restarts.
   **Disconnect** attempts Stop first. The header shows battery and thermometer
   icons with colour-coded values. Battery charge is amber at 10–20% and
   red below 10%. The motor reading is amber at 60 °C (140 °F) and red at 70 °C (158 °F).
   The service requests Stop at 60 °C (140 °F) or when motor temperature is missing
   or stale. After a thermal fault, let the motor cool and reconnect before
   resuming manually. This software check depends on Bluetooth and the
   device sensor. Keep the hardware Stop accessible.

The paused phase is estimated from the Bluetooth playback timeline, not
measured device feedback. A Stop sent while touching discards the unfinished
recording. Resume is only available for the current app session; reconnecting or
restarting the service never starts motion automatically.

Tap **☰** to expand settings. Both **☰** and **Advanced** turn blue while their sections are open. Swipe up in the controls or drag the scrollbar to reach the lower options.

The app saves the manual speed, Auto, stroke settings and Advanced controls as you change them. Auto starts a fresh ramp when playback begins. Playback never resumes automatically. New installs use 100% smoothing, 0.70% reduction and an 80 ms maximum interval. Minimum loop speed, Script speed, Jitter filter and Measured position start off.

The range defaults to 100%; at 50%, input and loop positions are scaled into
50–100% (top) or 0–50% (bottom). The **T/B** checkbox selects top when checked
and bottom when unchecked. Changing either setting while playing applies after
queued motion and transitions gradually. Until the transition completes, motion
may remain outside the newly selected range. It is an app-level setting, not a
hardware-enforced safety limit. Orange readings show sampled device positions.
The outer frame always shows 100% of travel. The center guide follows the selected range. Before the first target, the handle marks that midpoint. Switching T/B during playback eases the range offset over two seconds of generated targets. The graph shows the requested range immediately. Traces are cropped at the frame, so motion can extend beyond what you see. Queued movement can continue outside it. T/B is locked during recording and Finish. Changing it while stopped does not start motion. Physical behavior is unverified. Stop first and keep clear of the full travel. Below 100%, a blue inner frame marks the selected range at the top or bottom. Touches in the dimmed area still control motion and map to the nearest endpoint.
Range and top/bottom selection are saved on this phone. New installs use 100% and top.
Saved loops are unchanged.

Playback prepares a smoothed copy of each recording, including detection of
approximately flat holds. The original slot is not changed. The smoothing
slider adjusts strength from 0% (off, original) to 100% (the full prepared
copy). Changes apply to the current loop without restarting its
phase, after already queued Bluetooth motion and any current transition. The
setting is saved locally and starts at 100% on a new install.

Point reduction runs after smoothing. The slider allows up to 2% vertical
error in steps of 0.01% and remembers its value across restarts (default 0.70%).
At 0% every sample is retained. Playback interpolates between retained points
at the usual 20 ms cadence. Saved recordings and loop duration stay unchanged.

Minimum loop speed is an optional target of 0–20% of full travel per second.
It starts off at 0 and saves changes across restarts. Try 12% for slow loops.
After smoothing and reduction, the app shortens slow segments and gives
that time to faster segments in the same direction. It accounts for playback
speed and the selected stroke range. Turns, stationary holds and total duration
stay fixed. A sweep with insufficient faster motion may stay below the target.
This affects recorded playback only. Hardware limits and rounded Bluetooth
positions can still affect physical movement.

Preparation runs in the background; a slot marked `...` cannot be selected
until it is ready. With smoothing enabled above 0%, a newly recorded loop holds
near the last scheduled position while preparing, then blends into playback.
Setting smoothing to 0% starts the original without waiting;
the prepared copy becomes available in the background. Stop, a new touch, or
selecting another loop prevents an old preparation from restarting playback.
Shuffle selects only prepared slots. Loop-to-loop blends adapt to position
and velocity differences and take 400–1000 ms, subject to motion bounds.
Hold detection may flatten intentional slow movement; the preview has not yet
been verified against physical device motion. Smoothing does not affect live touch.

If all slots are full, a new recording plays without being saved. Clear a slot
to make room. With only one saved loop, random playback repeats it. Clearing
the active slot does not interrupt the loop already playing; clearing the last
slot also turns random selection off. Storage errors are displayed and block
further slot changes to avoid overwriting the existing library.

In portrait, the stroke surface keeps up to 40% of the space below the header and warning bar, with
Shuffle, Edging, Finish, Play and Stop in a fixed row below the two rows of saved slots. Opening settings leaves the graph in place.
Scroll Settings to reach more controls. The vertical slider follows the latest target on your chosen side. Its turquoise track fills from the bottom. The graph
shows the latest 2.4 seconds of scheduled motion. Each outlined turquoise dot
marks one acknowledged Bluetooth target at its transmitted whole-percent
position. Horizontal spacing follows target timestamps. The connecting line
is a visual guide. Smaller gray dots extend the last target during pauses.
Enable **Measured position** to compare orange slider readings with the blue
targets during recorded playback. Readings are timestamped using the estimated
device playback clock. The app samples after motion writes when the
queue permits. Temperature checks continue when the graph is off, during
touch input and during background playback. The overlay
uses the recorded playback queue even at short intervals, which can add
about 200 ms to the time before a control change takes effect. A missing
orange segment means there were no recent readings. It does not imply a stop.
If an invalid position suspends the overlay, tap its checkbox to retry.
Temperature or communication faults trigger a Stop request independently of the overlay.

Open the settings menu and expand **Advanced** to see the app version and build number, firmware information, smoothing strength, point reduction, minimum loop speed, Bluetooth maximum interval and device options. On connection the app
reads the active motion profile on supported firmware (RPC 2019). The label
includes unsaved tuning changes. The public protocol only exposes profile
reads, so the app does not switch profiles or write motor settings. On FW4.4 and later
in the FW4 family, change **Script speed** or **Jitter filter** while paused.
Script speed uses the speed implied by consecutive targets. Jitter filtering
can suppress slow, nearby targets. Both start off. The app saves changes confirmed by the device and restores them after
HSP preparation on supported firmware. Start with jitter filtering off
when comparing recorded loops. These controls affect the HSP session,
including touch input. Startup reads the device's reported
position. Transitions are speed/acceleration-limited; ordinary feasible live
tracking becomes direct after settling. Recordings are limited to 60 seconds.

## Bluetooth fault

**Stop NOT confirmed** means the phone could not verify that the motor stopped. If there is any motion, use the physical Stop control immediately. Confirm that the device is stationary before troubleshooting.

A failed connection can also trigger this warning before playback starts. Check that the device is powered on in FW4 BLE mode, close other controllers and tap **Connect**. The banner below the header reserves two lines so warnings do not move the playback buttons.

## Background and safety

Playback runs in a native connected-device foreground service, not WebView
timers. It holds a renewable, timeout-bounded partial wake lock during playback.
Released loops continue when you switch apps; leaving during an active touch
stops it. The ongoing notification provides **Stop**. Starting the app attempts
one connection to the last successfully connected device; disconnecting does not
reconnect until a later launch. Reconnection and Android service restarts never
resume motion automatically.

Android/vendor power management, force-stop, process termination, radio loss,
and device firmware can still interrupt the service or connection. If Stop
cannot be acknowledged, the app says **Stop NOT confirmed** and blocks playback
until you resolve the fault and reconnect manually. A later successful Stop does not clear the fault. Always keep the device button accessible.
Do not treat a notification or Bluetooth write as proof of physical stopping.
The app uses the FW4.0.13+ mode-independent Stop when connecting and stopping,
so the device need not already be in HSP mode. On connection errors, the status
includes the original cause as well as any unconfirmed-Stop warning.

The app computes motion every 20 ms. **Bluetooth max interval** controls
the gap between transmitted targets (20–2000 ms, default 80 ms, saved
across restarts). Choose 20 ms to send every sample. The filter merges
near-linear motion after stroke limiting and before rounding to whole
percentages. It preserves turns and hold boundaries with a 0.05% tolerance
before rounding. Smoothness depends on firmware interpolation.

The normal queue is 240–600 ms. Intervals above 160 ms extend the queue
only for slow, nearly straight recorded ramps. With longer intervals enabled,
recorded playback reserves 300–620 ms before the last scheduled target,
depending on the chosen interval. At 500 ms the app aims to queue the next
destination before the current segment starts. When the firmware reports a
playback clock, HandyDirect logs the minimum time left at each refill over
five-second windows. Straight ramps keep only their endpoints up to the selected
maximum. Crossing a whole percentage does not trigger a new target. An already queued ramp can delay speed changes, switching loops
or touch takeover by roughly two seconds at the highest setting. Live
touch, holds and transitions keep a maximum interval of 160 ms. Stop
still uses the separate device stop command.
BLE requests are
serialized and matched to device acknowledgements, within the negotiated MTU.
The queue accounts for the slowest of the last ten writes plus a jitter margin;
this increases reliability at the cost of some response latency. A queue
underrun or stale touch pauses rather than replaying delayed movement. After a
fault, press Play to prepare the device again; motion requires another action.
These are engineering settings, **not measured latency or stopping guarantees**.
The two FW4.4 options use session commands 874 and 873. They do not change
calibration or stored motor tuning.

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
