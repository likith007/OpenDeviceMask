# OpenDeviceMask

Open-source Android **Xposed/LSPosed module** that presents a chosen device identity (model, build fields, carrier, identifiers) to selected apps. Version **1.2.2**, written in Kotlin with Material 3 Android Views.

> **Installing the APK alone does not spoof anything.** The app only edits and stores a configuration. Spoofing happens inside target app processes and requires an activated Xposed-compatible framework (see below).

## Release status (v1.2.2)

Source for v1.2.2 (versionCode **5**, package `io.github.likith007.opendevicemask`) is prepared and verified by JVM tests, lint, and unsigned release builds. **No official v1.2.2 APK has been published yet.**

**Signing blocker:** publishing the official release requires the original upstream signing key (`/root/OpenDeviceMask-keystore/openmask-release.jks`, alias `openmask`, certificate SHA-256 `56:AC:65:B5:A6:F4:2E:EF:09:E0:7C:EE:24:9F:50:33:58:49:49:DE:2C:5D:BD:35:96:95:93:95:AD:06:5D:13`). That keystore is not available in the build environment. No replacement key was generated and no unsigned or wrongly-signed APK was published. Hardened fail-closed release/CI workflows are prepared locally but are not yet applied on the remote branch (the current OAuth token lacks `workflow` scope); the existing remote release workflow still contains an unsigned fallback and must not be used.

### Do not install the v1.2.1 assets

Both existing v1.2.1 release assets are defective and are retained only for history:

- `final-repaired.apk` (SHA-256 `ad7287b4981982e14b4928fce1f7d3498c985f2d45bc0fdc34ba16c35c387191`): rebuilt outside Gradle with **`resources.arsc` compressed**. Android 11+ rejects this at install time (`App not installed`) for targetSdk 36.
- `OpenDeviceMask-v1.2.1-release-signed.apk` (SHA-256 `53e80c5ebb567dc0ea436c40b7879749e06f55abc0c928f589225602f5265f24`): correctly packaged and signed, but its Xposed entrypoint metadata still referenced the old `io.github.openmask` package while its DEX contained the renamed classes.

[View all GitHub Releases](https://github.com/likith007/OpenDeviceMask/releases) — v1.2.2 will appear here only after a properly signed build passes the release gates.

## Requirements

- Android 8.0+ (API 26) to install and use the app. Built with compileSdk/targetSdk 36.
- **For spoofing:** a rooted device with an LSPosed-compatible framework (LSPosed, Vector or similar). The module supports the modern libxposed API 101 and falls back to the legacy Xposed API 82. Compatibility with a specific framework version has **not** been verified by the maintainers; test on your device.
- Root is also needed only for the optional "force-stop target apps" shortcut.

## Setup

1. Install the APK normally (no root needed for this step).
2. In your framework manager, enable the module **OpenDeviceMask**.
3. Add each app you want to affect to the module's **scope** in the framework manager.
4. Open OpenDeviceMask, select the same apps in the **Apps** tab, choose or randomize an identity, and press **Save**.
5. Force-stop and relaunch each target app. Hooks are installed when the app process starts.

The **Apps** tab lists every installed package, which is why the app declares `QUERY_ALL_PACKAGES`. See *Security and privacy*.

## Features

- Device and country/carrier presets with per-field enable, pin and randomize controls.
- Global profile plus custom profiles mapped to individual apps.
- Randomized identifiers generated with `SecureRandom` (IMEI with Luhn check digit, locally administered MAC, Android ID, DRM ID, IMSI, serial, EID).
- Profile consistency checks (see *Limitations*).
- JSON backup and restore with validation, identity history, and optional screen-capture protection.
- Home-screen widget (randomize identity), Quick Settings tile, floating shortcut.
- Themes including a Pure Black OLED option.

## Import and export

Exports are plain JSON. On import the file is validated before anything is changed: it must contain a `globalProfile`, stay under 512 KB, use valid package names and correctly formatted identifiers, and have unique profile ids. A rejected file leaves your current configuration untouched. Mappings to profiles that do not exist are dropped and reported. Exported files contain your identity values; store them privately.

If the stored configuration is ever unreadable, the app falls back to the last confirmed save (stored in device-protected preferences) instead of silently resetting to defaults. Failed saves are reported to the user and do not overwrite the saved configuration.

## Security and privacy

- No INTERNET permission, no analytics or tracking SDKs.
- Backup and device transfer are disabled (`allowBackup=false`, `fullBackupContent` and `dataExtractionRules` exclude all domains); the configuration never leaves the device through Android backup.
- The widget's randomize action is handled by a **non-exported** `WidgetRandomizeReceiver` reached only through the widget's explicit `PendingIntent`, so other apps cannot trigger it.
- `QUERY_ALL_PACKAGES` is required because the scope picker must list all installed apps, including system apps without launcher icons; a limited `<queries>` declaration cannot express this. Lint is silenced for that one permission with a documented suppression. **That is not Google Play approval**: Play distribution additionally requires a package-visibility declaration and policy review.
- The modern libxposed service library is packaged so the framework can deliver its binder through `XposedProvider` and sync configuration via `RemotePreferences`. The legacy API 82 fallback reads a world-readable preferences file; anything that can read that legacy file can read your spoofed values.

## Limitations

- **The consistency percentage is not proof of spoofing.** It only checks that profile fields agree with each other (for example fingerprint vs brand). It does not verify that hooks installed or that a target app sees the values.
- Hook installation and runtime behavior inside target apps are **not verified by the automated tests**; they need a rooted device. See [`docs/DEVICE_TEST.md`](docs/DEVICE_TEST.md). No emulator or physical-device run was possible in the environment that prepared v1.2.2 — those checks are **NOT TESTED**.
- Legacy API 82 config delivery depends on `XSharedPreferences`/world-readable preferences and was not runtime-tested; modern API 101 uses the packaged service bridge.
- Some apps read identifiers through unhooked paths, native code, or hardware-backed attestation (for example Play Integrity); this module cannot change those.
- Generated identifiers are synthetic. They are not manufacturer-issued and may be rejected by services that validate them.
- The EID check uses a Luhn-style check; real eSIM EIDs may use a different check-digit scheme (not verified against the GSMA specification).

## Build

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease --no-daemon
```

Official signing reads a gitignored `keystore.properties` (`storeFile`, `keyAlias`, `storePassword`, `keyPassword`) or the equivalent `SIGNING_KEYSTORE_PATH`, `SIGNING_KEY_ALIAS`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_PASSWORD` environment variables. Never commit `.jks`/`.keystore` files or passwords. Verify any produced APK with:

```bash
python3 scripts/verify_apk.py app/build/outputs/apk/release/app-release.apk \
  --package io.github.likith007.opendevicemask --version-code 5 --version-name 1.2.2 \
  --require-cert 56ac65b5a6f42eef09e07cee249f5033584949de2c5dbd3596959395ad065d13
```

The script verifies package/version metadata, uncompressed aligned `resources.arsc`, Xposed entrypoint files/classes, the libxposed service provider, the non-exported widget receiver, and (when required) the signer certificate.

## License

MIT (see LICENSE)
