# Handy2 Looper user manual

## Before you start

Choose **Take a quick tour** on the empty offline controller or **Skip** to dismiss the invitation. Open **Help → Take the controller tour** to replay it. The nine illustrations use sample gestures without connecting to a device. Opening Help during playback leaves motion running.

<img src="images/tour.png" width="270" alt="Illustrated controller tour with Back and Next controls">

Experimental software for adults. Secure an unloaded Handy2, clear its full travel and keep the physical Stop button within reach. Use one controller at a time. Never leave it running unattended. Touching the graph, playing a loop or choosing Shuffle can start movement immediately. Check speed and range before connecting, especially after updating.

## Connect your device

Use FW4 BLE or Wi-Fi + BLE mode. Close other controllers. Tap **Connect → Scan for Handy2**, grant the requested permissions, select the intended device and wait for **Ready**. Never assume a disconnected or hidden app has stopped the hardware.

## Using either thumb

Open the sliders icon in the header. Turn on **Left-handed** to mirror the thumb slider, both stroke handles and playback row. Close Settings before drawing. Rotate between portrait and landscape while stopped. An interrupted drag is discarded.

## Offline simulator

Choose **Connect → Try offline simulator**. No Bluetooth is used. Draw your own loop or open **Settings → Simulator tools** and choose Sweep, Hold or Turn. Freeze and Step inspect the virtual clock. Change feedback delay, simulate overheating or simulate disconnection here only. **Exit sim** discards temporary simulator recordings and names.

## Playback controls

**Play** and **Resume** gradually bring the loop up to speed. Tap **Stop** to slow down and hold your place. Set **Settings → Advanced → Loop easing** from Off to 500 ms in 50 ms steps. The default is 250 ms. Bluetooth buffering can delay physical movement or stopping.

- **Play** starts the selected or first saved loop. **Resume** continues paused playback. Tap a different waveform to switch loops.
- **Stop** discards a drag or pauses playback. Check the physical device. A lost connection can prevent a Stop command from arriving.
- **Shuffle** switches recordings at loop boundaries. Turning it off leaves playback running.
- **Edging** waits for the selected delay, then slows playback toward the selected target. **Restore** returns to the previous speed. **Finish** eases motion to a stop. Neither replaces Stop.
- **Auto** ramps the base speed during playback. Turn it off for a fixed base rate.

## Record your first loop

Try this in the simulator first. Drag vertically on the graph or thumb slider. Lift to repeat. The first empty slot receives the take. The final ten seconds count down. At 60 seconds the app keeps the take and requests Stop. With all ten slots occupied, the new take is temporary. Stop, clear a slot and tap **+** before leaving. Save the temporary loop before drawing another.

## Manage recordings

Saved loops show their waveform and optional name. **Offline**, a pencil on each saved card means you can tap or hold it to edit. Playback requires a connection or the simulator. **Connected**, a tap can start movement immediately. To edit, hold for about 0.6 seconds as a turquoise glow builds and release when the menu appears.

Choose **Rename**, enter up to 24 characters and save. Leave the field blank for the slot number. Choose **Clear** and then **Confirm clear** to delete a recording permanently. Stop a playing loop before clearing it. The pencil next to the title opens the full editor.

## Change speed and travel

Stop and disconnect before changing limits. Drag the upper and lower turquoise handles opposite the thumb slider. They define the requested range and stay at least 50 percentage points apart. The frame updates immediately. Queued movement and easing can still take the device outside it.

**Settings → Playback → Speed up loops for shorter strokes** is on by default. This changes loop timing to keep movement speed more consistent when travel is shorter. At 1×, 75% travel plays at 1.33× and 50% at 2×. The arrow shows the adjusted rate, capped at 2×. Auto and slowdowns adjust the base rate. Disable this option to preserve loop timing regardless of span. Recording duration is unchanged.

## Read the graph and header

Turquoise dots are targets. Orange dots are feedback when **Measured position** is enabled. Simulator feedback is synthetic. Neither trace confirms standstill or actual speed. Check the connection state, battery and motor temperature. If a reading is unavailable, the controller cannot confirm conditions from that reading.

## Settings

Use **Expand** for more room and **Panel** to restore the graph. Playback includes compensation, Edging delay and target, and minimum speed. Leave minimum speed off to keep the original timing within a sweep. New installations start at 1×, full travel and Auto off.

## Advanced settings

<img src="images/loop-easing.png" width="270" alt="Loop easing set to 250 ms in Advanced">

Smoothing blends raw and filtered motion. Point reduction removes nearly straight samples. Bluetooth interval limits gaps between transmitted points. Defaults are 100% smoothing, 0.70% point reduction and 80 ms. Start there and change one setting at a time. Script speed and Jitter filter depend on device support. Adjust them only while stopped. Keep firmware safety features enabled.

## Leaving the app

Android queues extra movement during recorded playback when you switch apps. This helps cover brief scheduling delays and temperature checks. On return, speed changes can take about 200 ms longer to reach the device. The notification Stop control bypasses loop easing. Confirm standstill and use the physical Stop if needed.

A saved loop can continue with the screen off. The ongoing notification includes Stop if notifications are allowed. Leaving during a live touch cancels the recording. To finish, tap Stop, check that motion has ceased, then tap Device → Disconnect.

Recordings, settings and the last Bluetooth device address stay in private app storage. The manual works offline. Clearing app data or uninstalling can erase the saved library.

## Troubleshooting

**Invalid slider position at startup?** Wait for the device to finish its startup travel. Once it is stationary, disconnect and reconnect. If the warning persists, stop using the app and check the device.

**Device missing?** Check BLE mode and phone permissions. Disconnect other controllers, move closer and try Connect again.

**Motion feels uneven?** Compare a saved loop at 1.00× with Auto off. Try a lower point reduction setting and compare the orange trace with the targets. Very slow travel can be uneven even on a straight ramp. Keep factory protections enabled.

**Fault or warning?** Read the banner below the header. Scroll the message if it spans more than two lines. Confirm the device is stationary, resolve the cause and let it cool if necessary. After a fault, disconnect and reconnect manually. A later successful Stop does not clear a fault. Do not continue if a fault recurs.

## Safety and responsibility

This experimental app is for adults. Unexpected motion or loss of control can cause injury or damage. Follow the manufacturer's instructions. Use at your own risk. To the fullest extent allowed by law, the authors and maintainers accept no liability for injury or damage and do not provide hardware repair or replacement.

HardOnTech is an independent open-source project. It is not affiliated with, endorsed by, or sponsored by any device manufacturer. All trademarks and product names belong to their respective owners.
