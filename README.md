# NishTools

[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
![Language: Java](https://img.shields.io/badge/Language-Java-orange.svg)
![Platform: Android 13+](https://img.shields.io/badge/Platform-Android%2013%2B-green.svg)

A system app for thermal profiles, charging control, game touch tuning and live hardware monitoring.
It runs as a privileged app and does not need root access.

## Features

| Section | What it offers |
|---|---|
| **Monitor** | Live CPU and GPU load, frequency and temperature, with history graphs |
| **Battery** | Live current, temperature and level, charging speed selector, custom current/charge limits, and an enable/disable switch for "Since unplugged" tracking |
| **Thermal** | Auto, Balanced, Performance, Battery, No limits, Gaming and custom profiles, plus per-app scenes |
| **Touch** | Touch game mode, sampling rate and sensitivity tuning for each game |
| **Modules** | Native AlwaysStrong (TEESimulator-RS, PIF, keybox, target apps, patch level) and Manufacturer Matcher controls over the rootless `/dev/socket/nish_webui` bridge |

Also included:

- Control Center tiles for charging speed and thermal profile
- A notification with battery drain, screen time and deep sleep since the last charge
- A USB debugging switch
- Light and dark themes

## Requirements

- Android 13 or later. Developed and tested on ColorOS 17.
- Installation as a privileged system app
- [Nish-thermalized](https://github.com/nischay12089/Nish-thermalized) for thermal profiles, per-app scenes and
  charging control
- The Xiaomi touch HAL (`vendor.xiaomi.hw.touchfeature`) for game touch
- A ROM init script that handles `persist.sys.nischaydebug` for the USB debugging switch
- A framework patched with the spoofing engines of Project Infinity X for the Spoof tab. Without it the values are
  saved but nothing reads them.

## Building

Requirements:

- Windows with PowerShell
- Android Studio, which provides the Java tools
- Android SDK Platform 36.1 and Build Tools 36.0.0

The build signs the APK with `pifmanager.jks`, which is not part of the repository. To create your own key, run
this in the project folder:

```powershell
keytool -genkeypair -keystore pifmanager.jks -alias nishtools -keyalg RSA -keysize 2048 -validity 10000 -storepass android -dname "CN=NishTools"
```

Then build:

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

The APK and its permission files are written to `out\system`.

`tools\check_spoof.ps1` checks the Spoof tab's formats and rules on an attached phone. Run it after a build.

## Installation

Copy the build output to the system partition, then reboot:

| File | Destination |
|---|---|
| `NishTools.apk` | `/system/priv-app/NishTools/` |
| `privapp-permissions-nishtools.xml` | `/system/etc/permissions/` |
| `sysconfig-nishtools.xml` | `/system/etc/sysconfig/` |

> **Warning**
> Always install the permission file together with the APK. Without it, some ROMs do not boot.

If the Spoof tab says it isn't allowed to change a setting, grant it the permission once:

```powershell
adb shell pm grant com.android.nishtools android.permission.WRITE_SECURE_SETTINGS
```

Restarting the apps a spoofing change affects only works from the copy in `/system/priv-app`.

The app also needs the SELinux rules from `deploy/thermal_clients_sepolicy.cil` in Nish-thermalized.

`tools/make_module_zip.py` can package the app, the daemon and the rules as a KernelSU or Magisk module, or as a
set of files for manual installation with `--manual`. It expects this repository in a folder named `app`:

```powershell
python tools\make_module_zip.py NishTools.zip <folder containing app> <Nish-thermalized folder>
```

## Project structure

| Path | Contents |
|---|---|
| `src` | Application source |
| `res` | Icons, themes and strings |
| `assets` | Default scene configuration |
| `tests` | Checks for the Spoof tab, run on a phone |
| `tools` | Packaging, icon and check scripts |

## Disclaimer

This app changes thermal and charging behaviour. Use it at your own risk; the author is not responsible for
damage to your device. The project is not affiliated with Google, OPPO or Xiaomi.

## Credits

Game touch is based on [NotGameTurbo](https://github.com/AdarshGrewal/android_packages_apps_NotGameTurbo) by
Adarsh Grewal.

The Spoof tab follows the Spoofing settings of Project Infinity X: its screens, wording, formats and rules.

## License

Released under the [MIT License](LICENSE).

`GameService.java` and `TouchFeature.java` are derived from NotGameTurbo and remain under the
[Apache License 2.0](LICENSES/Apache-2.0.txt).
