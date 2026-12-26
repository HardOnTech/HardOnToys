# <img src="../android/docs/images/looper-icon.png" width="48" alt="" align="absmiddle"> Handy2 Looper device requirements

**Factory settings are sufficient for normal playback.** You do not need to unlock overclocking, change the thermal cut-out or flash custom firmware to use this app.

| Component | Requirement or evidence |
| --- | --- |
| Hardware | Handy2 generation. The original controller was tested with a Handy2 Pro running firmware 4.4.0. The standard Handy2 has not been validated here. The first-generation Handy is outside this project's support scope. |
| Firmware | The controller requires FW4 Bluetooth HSP and readable motor telemetry. Use FW4.4.0 as the reference version. Compatibility with earlier releases is unverified. Script speed and Jitter filter require FW4.4 or later within FW4. |
| Connection | Select BLE or Wi-Fi + BLE. Legacy BLE is incompatible. Close other Bluetooth controllers before connecting. |
| Native Android | Android 8.0 (API 26) or later with Bluetooth Low Energy. Grant the requested Bluetooth and notification permissions. Older Android versions may also require location permission for scanning. |

The [web app](../web/README.md) requires Web Bluetooth for hardware, a secure browser context and permission to connect. Edge and Chrome on Android worked in manual tests. Windows pairing can succeed without delivering Bluetooth notifications ([#33](https://github.com/HardOnTech/HardOnToys/issues/33)). The simulator requires no device.

The manufacturer markets the device as **The Handy 2**. Check the [model comparison](https://www.thehandy.com/store/the-handy-2-us/) before assuming a setting is available. Overclocking is a Pro feature. See the [app guide](../android/README.md) for setup.

## Check the connected device

Wait for startup travel to finish before connecting. In the Android app, open **☰ → Advanced** and scroll above the playback buttons to check the firmware version and reported motion profile. A missing profile does not establish which settings the device uses. Script speed and Jitter filter can be changed while paused on compatible firmware. The app remembers confirmed choices locally. It does not write motor limits.

## What we changed during Motion Lab research

> **At your own risk.** [Handy's official overclocking guide and disclaimer](https://intercom.help/ohdoki/en/articles/12084133-how-to-overclock-your-handy-2) warns of higher failure risk and says enabling overclocking voids the warranty. The warning may appear only once. Check any special purchase terms directly with Handy before relying on coverage.
>
> **Use at your own risk.** Unexpected motion or loss of control can cause injury or damage. To the fullest extent allowed by law, the authors and maintainers accept no liability for injury or damage and do not provide hardware repair, replacement or reimbursement. If a device fails, stop using it and contact the manufacturer. Read the [project disclaimer](SAFETY.md).

The stock slider minimum on our test unit was 32 mm/s. To investigate slower targets we connected the Pro in Handy Companion, opened **Settings → Advanced → Slider overclocking**, reviewed and accepted the manufacturer's warning, and enabled the custom controls. We changed **Speed range → Slow end**, reviewed the change, then reopened the panel to check what the firmware actually saved. Menu names vary by app release. These changes persist on the device independently of Looper.

| Parameter | Observed history on the test unit |
| --- | --- |
| Slider minimum | 32 mm/s initially, then 25 and 15 mm/s confirmed. The owner later reported 10 mm/s. The maximum remained 450 mm/s. |
| Minimum motor drive | 45 initially, then 40 in a recorded run and later 30 in experiments. These are regulator output units, not speeds. |
| Firmware thermal cut-out | 80 °C originally. The owner later reported lowering it to 70 °C (158 °F). Thermal shutdown was not disabled. |
| Looper temperature guard | Independently requests Stop at 60 °C (140 °F) or when required telemetry is stale or missing. A lost connection can prevent delivery. This guard does not run when another app controls the unit. |

These observations do not establish safe settings for another device. For a factory baseline, use Companion's slider reset and verify the resulting values before playback. The app does not restore or change these firmware limits. [Review the six recorded runs](motion-lab.md) for measured behaviour and the unresolved low-speed question.
