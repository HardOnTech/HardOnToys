# <img src="../android/docs/images/looper-icon.png" width="48" alt="" align="absmiddle"> Slow motion on Handy2 Looper

**Finding:** A straight command can still produce an early stop. In all six captures the regulator cut drive before the scheduled reversal or end of the run. The lowest repeatable smooth speed remains unknown.

[Device requirements](device-requirements.md) · [Six recorded graphs](#recorded-graphs) · [Safety and disclaimer](SAFETY.md) · [Android controls](../android/README.md) · [Web controls](../web/README.md) · [Comparison study](https://github.com/HardOnTech/HardOnToys/issues/6)

## Compare the app graphs with the captures

The Android and web controllers show scheduled targets and optional measured feedback. The web simulator draws delayed synthetic feedback. Exclude simulations from device comparisons. Record whether each run used live touch or a saved loop. In the mobile browser preview, the operator reported jagged live motion with smooth replay before [the interpolation change](https://github.com/HardOnTech/HardOnToys/pull/37) and good results afterward. This was a qualitative check, with no dwell measurement.

Open **☰ → Advanced** and enable **Measured position** to see the orange trace. It starts off on new installs. For comparisons, record the saved speed, stroke range, smoothing, point reduction, minimum loop speed and Bluetooth interval. Turn off Auto and Shuffle so the speed and selected loop stay consistent. The six graphs below are historical Motion Lab captures. The Android defaults in the [user manual](../android/docs/user-manual.md#advanced-settings) describe the current app.

## Read the graph before changing a setting

| Signal | What it tells you | What it cannot establish |
| --- | --- | --- |
| Recorded points | Where and when the user moved a finger | How the motor responded |
| Turquoise dots during hardware playback | Acknowledged targets at whole percentages of travel, including queued targets | Whether the slider reached them |
| Blue up/down handle at the selected edge | Current graph position | A measured slider position |
| Small grey dots on Android | The last target extended during a pause | A new Bluetooth command |
| Orange trace | Sampled slider positions on an estimated device clock | Continuous movement between readings |

Over the measured 118.66 mm range, one percentage point spans about 1.19 mm. A shallow slope can therefore look like steps. A missing orange segment means no recent measurement. Use physical feedback and the regulator trace before attributing a pause to interpolation.

Smoothing changes the curve. Point reduction then removes redundant samples while preserving timing within the configured tolerances. The Android maximum Bluetooth interval bounds the spacing of targets. Increasing it does not increase the position sensor update rate. Longer queues can delay the effect of changes.

## What we measured

The test device was a Handy 2 Pro. Motion Lab sent one linear up-and-down cycle per capture with no endpoint holds. The measured endpoints were 3.00 and 121.66 mm. For frequency *f* in Hz, each leg lasts approximately 500 / *f* milliseconds. Requested speed equals travel divided by leg duration in seconds.

The slider minimum is a speed in mm/s. The drive floor is a separate regulator output in internal units. The target column is the regulator target sampled at the first end guard. Each timing column shows milliseconds remaining when the firmware cut drive (phase 7).

| Capture | Slider min | Drive floor | Requested mm/s | Target mm/s | To top reversal (ms) | To cycle end (ms) |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| reg-0.1 | 32 | 45 | 23.73 | 32.00 | 1598 | 1765 |
| reg-0.13 | 32 | 45 | 30.85 | 32.00 | 385 | 603 |
| reg-0.15 | 32 | 45 | 35.60 | 35.51 | 37 | 234 |
| limit25-0.1 | 25 | 45 | 23.73 | 25.00 | 1327 | 1559 |
| limit25-0.10535 | 25 | 45 | 25.00 | 25.00 | 1039 | 1259 |
| motor40-0.10535 | 25 | 40 | 25.00 | 25.00 | 588 | 237 |

**Early cutoff and stationary time are different measurements.** The slider can coast after drive is cut. The final leg ended the test, so the bottom figure measures time to cycle end.

## What changed when we tested firmware overrides

The factory configuration clamped both slower requests to 32 mm/s. Testing a lower target required overriding the slider minimum through Handy Companion. No custom firmware was flashed. The Android app does not set these limits.

At the same requested 25 mm/s, the run with a drive floor of 40 cut drive later in both directions than the run at 45. Each configuration ran only once. Direction, load, temperature and controller state could affect the result. These numbers are observations from one unit, not recommended settings.

In later experiments Companion on FW 4.4.0 accepted a 15 mm/s minimum and warned of sparse position updates below roughly 20 mm/s. Its 0% test displayed 84 mm and 0 mm/s throughout. We could not verify sustained travel at 15 mm/s. The later 10 mm/s setting and drive floor of 30 have no matching captures in this series. The [firmware jitter filter notes](https://gitlab.com/sweettechas/public/handy-public-rpc/-/blob/e15b4cdbd373abaefe35bdd196c0a68b3567ca11/public/proto/messages.proto#L869-885) describe a filtering threshold, which cannot establish the motor's physical minimum.

## Recorded graphs

These are static exports from the Motion Lab stroke analysis view. Each chart spans one cycle. The horizontal axis is time in seconds and the upper plot shows position as a percentage of travel. **Blue** follows the requested ramp. **Orange** connects Bluetooth position samples timestamped at the midpoint of each read. **Green shading** starts at the firmware end guard. The separate **purple** trace shows the regulator's target speed, with values in the table above.

### Factory settings at three speeds

At 0.10 Hz the slider arrived early and stayed near each endpoint. At 0.13 Hz the flat portions were shorter. At 0.15 Hz the target tracked the request much more closely, although the end guard still cut drive before the scheduled endpoints.

![0.10 Hz at factory settings. Drive cut 1598 ms before reversal and 1765 ms before cycle end.](images/reg-0.1.png)

![0.13 Hz at factory settings. Drive cut 385 ms before reversal and 603 ms before cycle end.](images/reg-0.13.png)

![0.15 Hz at factory settings. Drive cut 37 ms before reversal and 234 ms before cycle end.](images/reg-0.15.png)

### Lower slider minimum at 0.10 Hz

Compare this trace with the first graph. Lowering the slider minimum from 32 to 25 mm/s reduced the early cutoff by 271 ms on the way up and 206 ms on the way down. There was still a long wait at each end.

![0.10 Hz with a 25 mm/s slider minimum. Drive cut 1327 ms before reversal and 1559 ms before cycle end.](images/limit25-0.1.png)

### Same requested speed, different drive floors

Both runs requested 25 mm/s over 118.66 mm with a 25 mm/s slider minimum. At drive floor 40, the end guard cut drive 451 ms later going up and 1022 ms later going down than in the run at 45. The two directions responded differently. We need repeated trials to estimate how much of that difference is reproducible.

![Drive floor 45 at 0.10535 Hz. Drive cut 1039 ms before reversal and 1259 ms before cycle end.](images/limit25-0.10535.png)

![Drive floor 40 at 0.10535 Hz. Drive cut 588 ms before reversal and 237 ms before cycle end.](images/motor40-0.10535.png)

## How to interpret the captures

The original Motion Lab data and interactive decoder are in a separate private project. The six graphs above include all the runs in the table. The decoder verified each final record against a firmware snapshot, excluded the initial approach and located both phase 7 events on the recorder's playback clock. Bluetooth timing is approximate. A single measured sample cannot establish exactly when the motor stopped.

For future comparisons, record firmware, controller, profile, travel, load, direction, temperature and target speed. Repeat each condition and report speed variation mid-stroke separately from endpoint dwell. Keep the hardware protections enabled.
