# Handy2 Looper user manual

<img src="images/looper-icon.png" width="48" alt="" align="absmiddle">

If you installed the [new controller](preview.md), drag the two handles to adjust stroke limits. Hold a saved loop to rename or clear it. Settings → Playback → Speed up loops for shorter strokes is on by default. At half range, 1× becomes 2×. Stop before changing it. The guide below covers the original controls.

## Before you start

In portrait, **Stop** is above the graph. In landscape, **Stop** is at the bottom of the button panel, nearest the graph. Touching any part of the graph can start movement immediately, including the lower-left corner where Stop used to be.

For your first test, secure the device, leave it unloaded and clear the full travel path. Keep the physical Stop control within reach. Use factory settings. You do not need to enable overclocking.

**Stop** requests a stop over Bluetooth. If the device keeps moving or you see **Stop NOT confirmed**, use the physical control immediately. Check that the device has stopped before troubleshooting.

**Opening help does not pause a loop.** In help, Stop stays on your chosen side at the bottom. Tap × or use Android Back to return to the controls. Stop before leaving the phone unattended. A saved loop can continue playing in the background.

## Using either thumb

Turn on **Left-handed** in Settings to move the graph marker and vertical scrollbars to the left and reverse the playback buttons. The default is right-handed. New samples appear beside your thumb. Older samples move right in left-handed mode and left in right-handed mode. Both the turquoise targets and orange measurements follow this direction. In landscape, your thumb side holds Loop speed, Auto, the recording hint and the graph. The other half holds Settings, slots and playback buttons. Left-handed mode swaps the halves. In portrait, two rows of saved slots, the taller playback row and the thumb graph stay together at the bottom. Loop speed and Auto stay together above the slot hint while Settings scrolls separately. Inset arrows show which way to drag each handle, including the scrollbar.

Motor readings use the temperature unit in your regional settings when available. Otherwise, a US region uses °F and other regions use °C. The stop threshold stays at 60 °C (140 °F). Changing sides or rotating during a drag discards that recording. Keep your thumb off the graph until you are ready for movement. Drag up or down on the graph to guide the device, then lift your thumb to repeat the motion.

## Connect your device

We tested the Handy2 Pro with firmware 4.4.0. The standard Handy2 is unverified. The first-generation Handy is unsupported. Use a phone with Android 8 or later and Bluetooth Low Energy.

1. Wait for startup travel to finish. Close other controllers. Turn on Bluetooth and put the Handy2 in FW4 BLE or Wi-Fi + BLE mode. Legacy BLE will not work.
2. Tap **Connect**. Grant the requested Bluetooth and notification permissions. On Android 8–11, scanning may also require location permission and Location switched on.
3. Select your device. Wait for **Ready**. Connecting prepares the controller without starting playback. On later launches the app tries to reconnect to the last device. After a control fault, reconnect manually.

## Offline simulator

Start with Bluetooth disconnected. Open Settings and choose **Try simulator**. Pick Slow ramp, Hold or Turn, or draw on the graph. Use Freeze and +20 ms to inspect playback, adjust feedback delay or simulate link loss and a 60 °C (140 °F) fault. Exit sim discards the temporary slots and settings. Reopen it for a fresh session. The simulator never connects to a device. Its orange line is delayed synthetic feedback. The simulator pauses when you leave it. Live device playback can continue in the background.

## Playback controls

The playback row stays in place while you scroll. From the right thumb side you reach Stop, Play, Finish, Edging and Shuffle. Left-handed mode reverses the row. When Ready, Play starts the blue slot from the beginning. This is the last played saved loop, or the first available slot if that loop is missing. With no saved loops, draw one first. If the blue slot shows …, wait for smoothing and then press Play.

**Shuffle** can start playback immediately. It picks a prepared loop at random. During playback it chooses the next loop at each cycle boundary. With one available loop, it repeats that loop. The button turns blue while Shuffle is on. Tap it again to keep repeating the current loop. Use Stop to pause motion.

**Play** next to Stop resumes a paused loop near its previous position. If you paused with Shuffle on, it can resume shuffling too. To start a particular loop, tap its numbered slot instead.

**Stop** on your chosen side requests a stop and pauses a saved loop. Stopping during a live touch discards that unfinished recording. Verify that the device has stopped. Reconnecting clears the paused position and leaves the saved slots intact.

Unavailable buttons are dimmed. Edging and Finish require active loop playback.

**Edging** starts one random delay while a loop plays. Choose 5–15, 15–45 (default) or 30–90 seconds and a target of 25% (default), 50% or 75% under Advanced before tapping. While Waiting, tap Cancel to keep the current speed. Otherwise the slider shows the speed easing down over two seconds, then holding steady. Shuffle can still change loops. A higher target never speeds up a slower loop. Tap Restore to return to the previous speed, or move the speed slider to take over.

**Finish** immediately cancels Edging and Shuffle. Over four seconds it slows toward 0.25× and narrows travel around the current commanded position, then requests Stop. Starting another loop requires your input. You decide when to tap Finish. There is no automatic detection.

Edging and Finish turn off Auto for this session and leave saved preferences and loops intact. Stop, disconnect and faults cancel pending actions. **Use Stop for an immediate stop request.** Release all controls after Stop. Use a fresh tap to start again. Shuffle can start motion immediately when paused. Bluetooth buffering, minimum speed and device limits affect the physical response. If motion continues, use the device Stop button.

## Record your first loop

1. Check that the stroke path is clear. Start with **Auto** off and a short, gentle movement.
2. Touch the graph and drag vertically. The device follows your finger. A disk marks a saved loop, a pulsing red dot marks the recording destination and a green triangle marks playback. Hold a saved slot for 1.6 seconds to delete it. The trash icon flashes faster as deletion approaches. Release while the trash icon is visible to cancel. The final 10 seconds count down on the graph. At 60 seconds the app keeps the take and requests Stop. Lift your finger and check that motion has stopped before pressing Play.
3. Lift your finger to loop the motion. If a slot is free, the app saves it to the first free number. A brief hold while the app prepares smoothing is normal.
4. Tap **Stop** to pause. Tap **Play** to resume near the paused position. Stopping during a live touch discards that unfinished recording.

## Manage recordings

**Numbered slots** start playback when tapped. Green marks the playing slot and amber marks a paused slot. An ellipsis means the loop is still being prepared. Touching the graph starts a new recording in place of current playback.

**Hold a slot to clear it.** This deletes the stored loop. Clearing the playing slot does not stop motion. Stop first if needed.

**All ten slots full?** The take stays in memory. Stop first, then hold a slot you are willing to delete. Tap + to save the temporary take there. Save it before disconnecting or leaving. A new recording is blocked while a temporary take needs saving. Saved loops stay on this phone across restarts.

## Change speed and travel

**Loop speed** adjusts recorded playback from 0.25× to 2.00×. It does not change the stored recording or live touch speed. Changes take effect after motion already queued on the device.

**Auto** gradually increases speed to 2.00× over 5–12 minutes. Dragging the speed slider pauses the increase. Releasing it starts a new ramp. Auto increases speed only during loop playback. On connection with Auto enabled, playback speed starts at the saved manual speed or 1×, whichever is lower. Check the speed before starting or resuming. Turn Auto off for a fixed speed.

**☰ → Maximum stroke range** scales motion into part of the travel. At 50%, check **T/B** for the upper half or uncheck it for the lower half. The outer frame always shows 100% of travel. The center guide follows the inner frame. Before the first target, the handle marks that midpoint. Switching T/B during playback eases the range offset over two seconds of generated targets. The graph shows the requested range immediately. Traces are cropped at the frame, so motion can extend beyond what you see. Queued movement can continue outside it. T/B is locked during recording and Finish. Changing it while stopped does not start motion. Physical behavior is unverified. Stop first and keep clear of the full travel. Below 100%, a blue inner frame marks the selected range at the top or bottom. Touches in the dimmed area still control motion and map to the nearest endpoint. The range is a software setting. Queued movement may still travel outside it.

## Read the graph and header

**The vertical slider** follows the latest target on your chosen side. Its turquoise track fills from the bottom. Drag anywhere on the graph. Use the orange trace to see sensor readings.

**Small turquoise dots** mark acknowledged Bluetooth targets. They may be ahead of the physical slider. Grey dots extend the last target during pauses. The graph shows about 2.4 seconds of scheduled motion.

**Orange** shows measured positions when enabled. Gaps mean readings were unavailable. Do not rely on the graph to decide whether the device has stopped.

**Battery and temperature** appear beside the status. The temperature is the motor reading, not the surface temperature. The app requests Stop at 60 °C (140 °F) or when required temperature readings are missing or stale. A lost connection can prevent delivery.

## Settings

Tap **☰** to open or close settings. The button turns blue while open. Tap **Advanced** for more controls. Its button also turns blue when expanded. Swipe vertically inside the settings list or drag the scrollbar on your chosen side. In portrait, the graph keeps about 40% of the space below the header and warning bar. Dragging on the graph controls motion.

New installations start at 1.00× speed, full travel, top selected and Auto off. The app saves your stroke range, top or bottom choice, manual loop speed, Auto and Advanced settings on this phone. Auto starts a new ramp when playback resumes. Restoring settings does not start playback.

## Advanced settings

New installations use 100% smoothing, 0.70% point reduction and an 80 ms Bluetooth maximum interval. Minimum loop speed, Script speed, Jitter filter and Measured position start off. The app saves Script speed and Jitter filter only after the device confirms the change and reapplies them on supported firmware.

Open **☰ → Advanced**. Look below the firmware information for **App version** and the build number. Include both when reporting a bug. Change one setting at a time so you can compare the same loop. These adjustments leave saved samples intact.

**Smoothing strength** blends the original motion at 0% with the prepared smooth curve at 100%. Reduce it if a deliberate detail disappears.

**Point reduction** removes nearly straight or flat samples after smoothing. At 0% all samples are kept. Increase it gradually to simplify a loop, or lower it to preserve small changes.

**Minimum loop speed** redistributes time within a sweep to reduce slow sections while preserving holds and total duration. It is a target, not a guaranteed motor speed.

**Bluetooth max interval** limits the time between targets on straight sections. Large intervals can increase response delay. This control does not set the sensor sampling rate.

**Script speed** uses the timing between targets. **Jitter filter** can suppress nearby slow targets. These session options require compatible FW4.4 or newer FW4 firmware. Change them while paused. They can affect live touch too.

**Measured position** toggles the orange trace. Extra readings can increase latency. Motor temperature monitoring continues with the trace off.

## Leaving the app

A saved loop can continue with the screen off. The ongoing notification includes Stop if notifications are allowed. Leaving during a live touch cancels the recording. To finish, tap Stop, check that motion has ceased, then tap Disconnect.

Recordings, settings and the last Bluetooth device address stay in private app storage. The manual works offline. Clearing app data or uninstalling can erase the saved library.

## Troubleshooting

**Invalid slider position at startup?** Wait for the device to finish its startup travel. Once it is stationary, disconnect and reconnect. If the warning persists, stop using the app and check the device.

**Device missing?** Check BLE mode and phone permissions. Disconnect other controllers, move closer and try Connect again.

**Motion feels uneven?** Compare a saved loop at 1.00× with Auto off. Try a lower point reduction setting and compare the orange trace with the targets. Very slow travel can be uneven even on a straight ramp. Keep factory protections enabled.

**Fault or warning?** Read the banner below the header. Scroll the message if it spans more than two lines. Confirm the device is stationary, resolve the cause and let it cool if necessary. After a fault, disconnect and reconnect manually. A later successful Stop does not clear a fault. Do not continue if a fault recurs.

## Safety and responsibility

This experimental app is for adults. Unexpected motion or loss of control can cause injury or damage. Follow the manufacturer's instructions. Use at your own risk. To the fullest extent allowed by law, the authors and maintainers accept no liability for injury or damage and do not provide hardware repair or replacement.

HardOnTech is an independent open-source project. It is not affiliated with, endorsed by, or sponsored by any device manufacturer. All trademarks and product names belong to their respective owners.
