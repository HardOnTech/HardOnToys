# HardOnToys

Applications for controlling connected devices. Each application lives under
`apps/<vendor>/<platform>` and owns its build configuration.

## Handy Phone Direct

[Android project and usage guide](apps/handy/android/README.md)

Open `apps/handy/android` in Android Studio. This is the Gradle project root.
The controller connects directly over Bluetooth to a Handy running FW4.

From PowerShell with JDK 17, Gradle 8.7 and Android SDK 35 configured:

```powershell
Set-Location apps/handy/android
./test.ps1
./build-apk.ps1
```

Keep personal recordings, local SDK configuration and signing keys out of Git.
