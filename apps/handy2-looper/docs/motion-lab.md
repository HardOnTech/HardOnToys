# Slow motion on Handy2 Looper

**Finding:** A straight command can still produce an early stop. In all six captures the regulator cut drive before the scheduled reversal or end of the run. The lowest repeatable smooth speed remains unknown.

[Device requirements](device-requirements.md) · [Safety and disclaimer](SAFETY.md) · [Android controls](../README.md) · [Tracking issue](https://github.com/HardOnTech/HardOnToys/issues/1)

## Read the graph before changing a setting

| Signal | What it tells you | What it cannot establish |
| --- | --- | --- |
| Recorded points | Where and when the user moved a finger | How the motor responded |
| Blue dots in Android | Acknowledged targets at whole percentages of travel, including queued targets | Whether the slider reached them |
| Small grey dots | The last target extended during a pause | A new Bluetooth command |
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

## Review the evidence offline

The [six captures](https://github.com/HardOnTech/linqpad/tree/3963fe8612fe99aa64b2add1ddddb79c435782c7/apps/handy-phone/desktop/public/diagnostics) and [decoder](https://github.com/HardOnTech/linqpad/blob/3963fe8612fe99aa64b2add1ddddb79c435782c7/apps/handy-phone/desktop/regulator.ts) require access to the original repository. The decoder verifies the last record against the firmware snapshot, subtracts the approach time and finds the two phase 7 events.

To inspect the plots, open the original checkout at that revision, use Node 22.16+ in `apps/handy-phone/desktop`, run `npm ci` and `npm run dev`, then open `/diagnostics.html` on the local server. No Bluetooth connection is needed.

For future comparisons, record firmware, controller, profile, travel, load, direction, temperature and target speed. Repeat each condition and report speed variation mid-stroke separately from endpoint dwell. Keep the hardware protections enabled.
