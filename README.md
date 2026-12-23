# OpenDeviceMask

**An Android Xposed/LSPosed module for per-app device identity profiles.**

OpenDeviceMask lets you configure device, build, network and carrier values for selected Android apps. It is written in Kotlin and uses native Android UI components.

> **Important:** Installing the APK does not activate spoofing. An Xposed-compatible framework must be installed, the module enabled, and target apps added to its scope.

## Download

Get the signed APK and release notes from [GitHub Releases](https://github.com/likith007/OpenDeviceMask/releases).

**Current release:** v1.2.2 · **versionCode:** 5 · **package:** `io.github.likith007.opendevicemask`

### Upgrade from v1.2.1

v1.2.2 is signed with a different certificate and cannot update a v1.2.1 installation. Export your configuration first, uninstall the old app, install v1.2.2, then import the JSON backup. Uninstalling removes the old app's local data.

## Requirements

- Android 8.0 (API 26) or newer.
- An Xposed-compatible framework, such as LSPosed, for app-process hooks.
- Root access is required by the framework. The optional force-stop shortcut also uses root.
- The project contains integration paths for modern libxposed API 101 and legacy Xposed API 82. Runtime compatibility depends on the framework and Android version; see [Device testing](docs/DEVICE_TEST.md).

## Quick setup

1. Install OpenDeviceMask.
2. Enable the module in your Xposed-compatible framework manager.
3. Add the apps you want to affect to the framework's module scope.
4. Open OpenDeviceMask, select those same apps in the **Apps** tab, and configure a profile.
5. Save the configuration, force-stop the target apps, and launch them again.

Hooks are installed when a target process starts. Check the per-package log if a target does not receive the configured values.

## Features

- Global and per-app identity profiles.
- Device, build, locale, time-zone, network and carrier fields.
- Field-level enable, pin and randomize controls.
- Device and country presets.
- Locally generated identifier values.
- Profile consistency checks.
- JSON configuration export and import.
- Identity history, home-screen widget and Quick Settings tile.
- Floating shortcut and OLED-friendly theme.

## Configuration backup

Use the app's export function to save a JSON copy before reinstalling or changing devices. The exported file contains configured identity values; keep it private.

Imports are validated before the active configuration is changed. Invalid files are rejected without replacing the current configuration.

## Privacy and permissions

- The app does not request the Android `INTERNET` permission and does not include analytics or tracking SDKs.
- App-list discovery uses `QUERY_ALL_PACKAGES` so the Apps tab can show installed packages, including apps without launcher icons.
- Android backup and device-transfer backup are disabled for app data.
- The widget's internal randomize receiver is non-exported.

The package-list permission may require additional policy review if the app is distributed through Google Play. See the manifest and Android's package-visibility policy before choosing a distribution channel.

## Limitations

- A profile consistency score checks whether configured fields agree with one another. It does **not** prove that hooks are active.
- Successful registration of one or more hook groups does not mean every selected field is covered.
- Some apps use native code, unhooked APIs or hardware-backed attestation that this module cannot override.
- Generated identifiers are synthetic and are not manufacturer-issued credentials.
- Legacy API 82 preference delivery and modern API 101 framework integration require real-device verification. Automated builds do not prove runtime behavior.

See [Device testing](docs/DEVICE_TEST.md) for the verification checklist and current test status.

## Build from source

Requirements: JDK 17 and the Android SDK configured for the project.

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease --no-daemon
```

For official releases, use the repository's GitHub Actions release workflow and its configured signing secrets. Never commit keystores, signing passwords or private keys. See [release.yml](.github/workflows/release.yml).

## Project documentation

- [Changelog](CHANGELOG.md) — user-facing changes by version.
- [Device testing](docs/DEVICE_TEST.md) — manual runtime verification.
- [License](LICENSE) — Apache License 2.0.

## License

OpenDeviceMask is licensed under the [Apache License, Version 2.0](LICENSE).
