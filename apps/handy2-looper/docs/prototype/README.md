# Handy2 Looper

## Controller prototype

Open [index.html](index.html) locally in a browser. On GitHub, download the raw file first. Everything runs in the browser without a server or a device connection. The demo starts with a synthetic loop. Reload to reset the sample library.

- Tap a waveform to switch loops. Drag vertically on the graph and release to record into the first free slot. Tap the pencil to rename or clear a loop. Leave the name blank to restore its slot number. Names reset with the demo.
- Drag the blue handles opposite the thumb slider to move the upper and lower limits independently. The selected range updates immediately and stays at least 50% wide. Both handles mirror with handedness. With a keyboard, use the arrows for 1% steps, Shift and arrows for 5%, or Home and End for the limits.
- Use Stop to pause a loop or discard a drag. Use Resume to continue. Try the Demo menu to simulate a lost connection.
- Open Settings, toggle Measured position and compare the graph. Use Expand to compare a dedicated settings view, then Panel to return. Try both orientations and the Left-handed option.
- On desktop, switch between portrait, landscape and compact layouts without resetting the demo.

## Settings comparison

At 384 × 750 the [reported layout](../../web/docs/images/issue-71-settings-beta2.png) showed one settings row. The [panel](panel.png) keeps Measured position and handedness at the top. The graph handles replace the two range settings. It temporarily blocks drawing and hides the slots. The graph and Stop stay in place. The [dedicated view](full.png) shows both settings groups without scrolling, but hides the graph and moves Stop. Start with the panel and offer expansion for longer edits.

This [design study](https://github.com/HardOnTech/HardOnToys/issues/86) uses simulated timing and feedback. Advanced options illustrate layout only. It does not implement a motor controller or persist recordings. The screen captures are browser simulations for review. Check physical thumb reach, native navigation and accessibility separately before implementing [#71](https://github.com/HardOnTech/HardOnToys/issues/71).
