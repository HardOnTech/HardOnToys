# HardOnToys

> **Experimental software. Use at your own risk.** Connected devices can move unexpectedly or fail to stop. To the fullest extent permitted by law, the authors, contributors and maintainers accept no liability for injury or damage. Read the [safety guidance and full disclaimer](SAFETY.md) before use.

[Motion Lab research](docs/research/handy/motion-lab.md) · [Scope and open tests](https://github.com/HardOnTech/HardOnToys/issues/1)

Applications for controlling connected devices. Each application lives under
`apps/<vendor>/<platform>` and owns its build configuration.

## Handy Phone Direct

[Android project and usage guide](apps/handy/android/README.md)

Record a motion by touch, save it to a loop slot and compare scheduled targets with measured positions. The Advanced panel groups smoothing, point reduction, timing and firmware session controls.

Open `apps/handy/android` in Android Studio. This is the Gradle project root.
The controller connects directly over Bluetooth to a Handy running FW4.

From PowerShell with JDK 17, Gradle 8.7 and Android SDK 35 configured:

```powershell
Set-Location apps/handy/android
./test.ps1
./build-apk.ps1
```

Keep personal recordings, local SDK configuration and signing keys out of Git.
