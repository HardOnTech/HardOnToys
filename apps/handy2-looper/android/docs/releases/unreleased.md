# Handy2 Looper

Android · Unreleased

## TL;DR

The vertical slider and turquoise target trace now follow the same scale.

## Features

The slider appears on your chosen side. Drag anywhere on the graph as before. Orange still shows feedback.

## Fixes

At reduced T/B ranges, the target line and dots stay inside the inner frame at both ends.

Recorded loops keep extra targets queued when you switch apps. This reduces the risk of a Bluetooth underrun during short delays. Speed changes can take about 200 ms longer to take effect when you return.

## Breaking changes

None.

## Included pull requests

- [#83](https://github.com/HardOnTech/HardOnToys/pull/83) adds the vertical slider and corrects graph alignment.
- [#85](https://github.com/HardOnTech/HardOnToys/pull/85) keeps recorded loops buffered when Android hides the app.
