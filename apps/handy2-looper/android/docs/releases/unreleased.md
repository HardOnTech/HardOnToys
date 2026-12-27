# Handy2 Looper

Android · Unreleased

## TL;DR

Tap Stop to slow a loop to a stop. Resume picks up where you left off.

## Features

**Play** and **Resume** gradually bring the loop up to speed. Tap **Stop** to slow down and hold your place. Set **Settings → Advanced → Loop easing** from Off to 500 ms in 50 ms steps. The default is 250 ms. Bluetooth buffering can delay physical movement or stopping.

The graph has more room for motion. Stroke values remain available to screen readers. Offline editing still works by holding a saved loop.

## Fixes

Recorded loops keep extra movement queued when Android hides the controller. This reduces the risk of a Bluetooth underrun during brief delays. Speed changes can take about 200 ms longer to reach the device after returning. See [#85](https://github.com/HardOnTech/HardOnToys/pull/85).

## Breaking changes

None. Existing recordings are unchanged.
