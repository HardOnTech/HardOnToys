# <img src="../android/docs/images/looper-icon.png" width="48" alt="" align="absmiddle"> Safety and disclaimer

**Experimental software for adults. Use at your own risk.** A connected device can move unexpectedly, travel farther than anticipated, overheat or continue moving after a connection fails. These failures can cause injury or property damage.

HardOnTech is an independent open-source project. It is not affiliated with, endorsed by, or sponsored by any device manufacturer. All trademarks and product names belong to their respective owners.

## Locate Stop before starting

**Stop** deliberately continues playback as the loop slows. The 500 ms maximum applies to the speed ramp. Queued movement, the connection and the motor can add delay. **Stop now** skips the ramp. Stop during recording still discards the drag immediately. Use the physical Stop if the app fails to respond.

**Stop, confirm standstill and disconnect before dragging the two range handles.** A user reported sudden movement when changing the anchor at reduced range. The software now eases the offset across 100 generated targets. This does not limit total motor speed or cancel earlier queued targets. Physical verification is pending. See [#64](https://github.com/HardOnTech/HardOnToys/issues/64).

In portrait, **Stop** is above the graph. In landscape, **Stop** is at the bottom of the button panel, nearest the graph. The Stop button stays available while reading Help. The entire graph is touch-sensitive, including the former Stop location. A numbered slot or **Shuffle** can start playback immediately. Turning Shuffle off does not pause motion.

**Speed up loops for shorter strokes** is on by default. At half range a 1× setting plays at 2×. Review the adjusted speed, Auto and both limits before use. Auto increases speed only during loop playback. On connection with Auto enabled, playback speed starts at the saved manual speed or 1×, whichever is lower. Turn off Auto and stroke compensation for fixed timing. Opening settings or help does not stop a loop.

## Before running a device

- Follow the manufacturer's instructions and operating limits. Keep factory protections enabled. Research settings in this repository describe past experiments and are not operating recommendations.
- Check that the device is secure, unloaded and clear across its full travel before a first test. Keep the physical Stop control within reach. Do not rely on an app or a wireless connection as the only way to stop motion.
- Disconnect other controllers. Never leave a running device unattended. Stop immediately if movement is unexpected, the device becomes unusually hot or there is discomfort. Use the physical control if the app cannot confirm Stop.

## Startup

Let the device finish its startup travel before connecting. During preparation, Android retries an invalid position up to ten times at 150 ms intervals. It checks the motor temperature on every reading. If the position remains invalid, preparation fails. Check the device before reconnecting.

## Android and web differences

- **Android** can keep playing in the background. **Finish** takes four seconds to taper and request Stop. Use **Stop** to interrupt immediately. Edging can leave Shuffle enabled.
- **Web** needs a visible tab. Leaving it requests Stop, but tab suspension can interrupt delivery. Stop, confirm standstill and disconnect before switching tabs, installing or updating. The simulator uses synthetic feedback and never proves physical standstill.
- Always disconnect one controller before opening another. Follow the [platform guides](../README.md#compare-platforms) for browser and firmware limitations.

## Limits of the Android safeguards

Handy2 Looper requests Stop at a reported motor temperature of 60 °C (140 °F) or if required temperature data is missing or stale during playback. A Bluetooth failure can prevent the request from reaching the device. The displayed value is motor telemetry. It does not measure skin or contact surface temperature.

The app's threshold is independent of the firmware cut-out. It applies only while this app controls playback. Other controllers have their own behaviour. Do not resume after a fault until the device has stopped and the cause has been resolved. Disconnect and reconnect manually after a fault. A later successful Stop does not clear the fault during that session.

## Firmware settings and repairs

Read [Handy's official overclocking disclaimer](https://intercom.help/ohdoki/en/articles/12084133-how-to-overclock-your-handy-2). Handy warns that enabling this feature voids the warranty and increases the risk of failure. [Our device notes](device-requirements.md) describe historical research settings. Any changes are at your own risk. This project does not provide repair, replacement or reimbursement for damaged equipment. Contact the manufacturer for hardware support.

## Disclaimer of warranty and liability

The software and documentation are provided as is, without warranties of any kind, express or implied. You are responsible for deciding whether and how to use them and for supervising connected equipment.

**To the fullest extent permitted by applicable law, the authors, contributors and maintainers accept no responsibility or liability for personal injury, damage to devices or other property, data loss or other losses arising from use of the software, documentation or experimental settings.** Nothing in this disclaimer excludes or limits liability or rights that applicable law does not allow to be excluded or limited.
