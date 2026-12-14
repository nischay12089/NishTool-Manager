# PifManager

Manager app for the rootless NishTools ROM payload, installed as `/system/priv-app/PifManager/PifManager.apk`.

## Thermal tab

Works with the Nish-thermalizer daemon. No root: the app runs as `priv_app`.

- **Thermal profile.** Choose one of:
  - Auto (follows the system power mode)
  - Balanced, Performance or Battery saver (these change the power mode, so per-scene variants still apply)
  - No limits (sconfig 6) or Gaming (sconfig 18)
  - any sconfig that has a profile file

  A fixed profile applies while the screen is on and is dropped while it is off.
- **Per-app scenes.** Pin an app to a built-in scene or a fixed sconfig. Pins go into scene.json ahead of the
  built-in rules. The file is written to `/data/user_de/0/com.android.pifmanager/files/scene.json`, which
  `mi_thermald` reads directly. It runs as an `mlstrustedsubject` and may already read `privapp_data_file`.
- **Game touch.** A port of NotGameTurbo, driving the Xiaomi `vendor.xiaomi.hw.touchfeature.ITouchFeature/default`
  HAL with these modes: game mode, super report rate, panel rotation, the five tuning sliders and the expert
  preset. It turns on by itself for every built-in game and for any app you add. `GameService` checks the
  foreground app every 2 s. `BootReceiver` starts it at boot, and `sysconfig-pifmanager.xml` (power-save allowlist) keeps it running. PifManager is deliberately not `persistent`: persistent apps cannot be updated with `adb install`.

Device requirements:
- `privapp-permissions-pifmanager.xml` in `/system/etc/permissions/`, which grants `PACKAGE_USAGE_STATS`, and `sysconfig-pifmanager.xml` in `/system/etc/sysconfig/`.
- The `priv_app` touchfeature rules in the vendor policy (Nish-thermalizer `deploy/thermal_clients_sepolicy.cil`).
- `assets/scene.json` is a copy of Nish-thermalizer `deploy/scene.json`. The app falls back to it when it
  can't read `/vendor/etc/scene.json`, so keep the two in sync.

## Build

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

This needs `pifmanager.jks`, which is not in git, in this folder, because `system_server` checks the APK's
signing certificate. The output goes to `out/system/`.
