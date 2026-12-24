# Handy2 Looper user manual

## Before you start

**Touching the graph can start movement immediately.** For your first test, secure the device, leave it unloaded and clear the full travel path. Keep the physical Stop control within reach. Use factory settings. You do not need to enable overclocking.

**Stop** requests a stop over Bluetooth. If the device keeps moving or you see **Stop NOT confirmed**, use the physical control immediately. Check that the device has stopped before troubleshooting.

**Opening help does not pause a loop.** Tap × or use Android Back to return to the controls. Stop before leaving the phone unattended. A saved loop can continue playing in the background.

## Using your right thumb

The layout is designed for one-handed control with your right thumb. Hold the phone in your right hand and keep your thumb off the lower graph until you are ready for movement. Drag up or down on the graph to guide the device, then lift your thumb to repeat the motion. There is currently no mirrored layout for left-handed use.

## Connect your device

This app is designed for the Handy2 generation. We tested the Handy2 Pro with firmware 4.4.0. Use a phone with Android 8 or later and Bluetooth Low Energy.

1. Close other controllers. Turn on Bluetooth and put the Handy2 in FW4 BLE or Wi-Fi + BLE mode. Legacy BLE will not work.
2. Tap **Connect**. Grant the requested Bluetooth and notification permissions. On Android 8–11, scanning may also require location permission and Location switched on.
3. Select your device. Wait for **Ready**. Connecting prepares the controller without starting playback. On later launches the app tries to reconnect to the last device. After a control fault, reconnect manually.

## Record your first loop

1. Check that the stroke path is clear. Start with **Auto** off and a short, gentle movement.
2. Touch the lower graph and drag vertically. The device follows your finger. A recording can last up to 60 seconds.
3. Lift your finger to loop the motion. If a slot is free, the app saves it to the first free number. A brief hold while the app prepares smoothing is normal.
4. Tap **Stop** to pause. Tap **Play** to resume near the paused position. Stopping during a live touch discards that unfinished recording.

The row above the graph keeps **Shuffle**, **Play** and **Stop** within reach as you scroll. **Stop** is the square button on the right. The entire graph below this row is touch-sensitive.

## Manage recordings

**Numbered slots** start playback when tapped. Green marks the playing slot and amber marks a paused slot. An ellipsis means the loop is still being prepared. Touching the graph starts a new recording in place of current playback.

**Hold a slot to clear it.** This deletes the stored loop. Clearing the playing slot does not stop motion. Stop first if needed.

**All ten slots full?** A new recording can play without being saved. Clear a slot before recording anything you want to keep. Saved loops stay on this phone across restarts. Clearing app data or uninstalling can erase them.

**Shuffle** randomly selects another prepared loop at each cycle boundary. With one available loop it repeats that loop. Tap Shuffle again to turn it off, or tap a numbered slot to choose a loop.

## Change speed and travel

**Loop speed** adjusts recorded playback from 0.25× to 2.00×. It does not change the stored recording or live touch speed. Changes take effect after motion already queued on the device.

**Auto** gradually increases speed to 2.00× over 5–12 minutes. Dragging the speed slider pauses the increase. Releasing it starts a new ramp. Auto can continue advancing while paused or in the background. Check the speed before resuming.

**☰ → Maximum stroke range** scales motion into part of the travel. At 50%, check **T/B** for the upper half or uncheck it for the lower half. Shading indicates the inactive area. The range is a software setting. Queued movement may still travel outside it.

## Read the graph and header

**Blue dots** mark acknowledged Bluetooth targets. They may be ahead of the physical slider. Grey dots extend the last target during pauses. The graph shows about 2.4 seconds of scheduled motion.

**Orange** shows measured positions when enabled. Gaps mean readings were unavailable. Do not rely on the graph to decide whether the device has stopped.

**Battery and temperature** appear beside the status. The temperature is the motor reading, not the surface temperature. The app requests Stop at 60 °C or when required temperature readings are missing or stale. A lost connection can prevent delivery.

## Settings

Tap **☰** to open or close settings. The button turns blue while open. Tap **Advanced** for more controls. Its button also turns blue when expanded. Swipe vertically inside the settings list or drag the scrollbar on the right. The lower graph stays the same size. Dragging on the graph controls motion.

The blue circle on the right of the graph marks the current graph position. It is not a sensor reading. Turn on **Measured position** to compare the orange trace.

The app remembers your stroke range, top or bottom choice, manual loop speed, Auto and Advanced settings on this phone. Auto starts a new ramp from the saved speed when the service restarts. Restoring settings does not start playback.

## Advanced settings

New installations use 100% smoothing, 0.70% point reduction and an 80 ms Bluetooth maximum interval. Minimum loop speed, Script speed, Jitter filter and Measured position start off. The app saves Script speed and Jitter filter only after the device confirms the change and reapplies them on supported firmware.

Open **☰ → Advanced**. Change one setting at a time so you can compare the same loop. These adjustments leave saved samples intact.

**Smoothing strength** blends the original motion at 0% with the prepared smooth curve at 100%. Reduce it if a deliberate detail disappears.

**Point reduction** removes nearly straight or flat samples after smoothing. At 0% all samples are kept. Increase it gradually to simplify a loop, or lower it to preserve small changes.

**Minimum loop speed** redistributes time within a sweep to reduce slow sections while preserving holds and total duration. It is a target, not a guaranteed motor speed.

**Bluetooth max interval** limits the time between targets on straight sections. Large intervals can increase response delay. This control does not set the sensor sampling rate.

**Script speed** uses the timing between targets. **Jitter filter** can suppress nearby slow targets. These session options require compatible FW4.4 or newer FW4 firmware. Change them while paused. They can affect live touch too.

**Measured position** toggles the orange trace. Extra readings can increase latency. Motor temperature monitoring continues with the trace off.

## Troubleshooting

**Invalid slider position at startup?** Wait for the device to finish its startup travel. Once it is stationary, disconnect and reconnect. If the warning persists, stop using the app and check the device.

**Device missing?** Check BLE mode and phone permissions. Disconnect other controllers, move closer and try Connect again.

**Motion feels uneven?** Compare a saved loop at 1.00× with Auto off. Try a lower point reduction setting and compare the orange trace with the targets. Very slow travel can be uneven even on a straight ramp. Keep factory protections enabled.

**Fault or warning?** Read the banner below the header. Scroll the message if it spans more than two lines. Confirm the device is stationary, resolve the cause and let it cool if necessary. Disconnect and reconnect before starting deliberately. Do not continue if a fault recurs.

**Finished?** Tap Stop, verify that motion has ceased and tap Disconnect.

## Safety and responsibility

This experimental app is for adults. Unexpected motion or loss of control can cause injury or damage. Follow the manufacturer's instructions. Use at your own risk. To the fullest extent allowed by law, the authors and maintainers accept no liability for injury or damage and do not provide hardware repair or replacement.

HardOnTech is an independent open-source project. It is not affiliated with, endorsed by, or sponsored by any device manufacturer. All trademarks and product names belong to their respective owners.
