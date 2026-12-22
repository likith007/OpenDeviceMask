# OpenDeviceMask

Open-source Android Xposed/LSPosed device-identity spoofing module (v1.2.1 Royal Edition) built with Kotlin and Material 3 Expressive views.

## 📦 Latest Release & Download

**Primary installation APK:**
- [Download final-repaired.apk](https://github.com/likith007/OpenDeviceMask/releases/download/v1.2.1/final-repaired.apk)
  - SHA-256: `ad7287b4981982e14b4928fce1f7d3498c985f2d45bc0fdc34ba16c35c387191`

**Historical artifact — DO NOT INSTALL:**
- `OpenDeviceMask-v1.2.1-release-signed.apk`
  - SHA-256: `53e80c5ebb567dc0ea436c40b7879749e06f55abc0c928f589225602f5265f24`
  - Contains incorrect Xposed entrypoint metadata; retained only for historical reference.

[View all GitHub Releases](https://github.com/likith007/OpenDeviceMask/releases/latest)

**Installation:** Download the corrected APK, install on Android device, enable in LSPosed, apply required scope/configuration, reboot if required.

## Highlights
- 78 device presets across 15 brands (including 12 POCO models)
- 24 country and carrier presets (India, US, and more)
- 10 Royal & Signature gradient themes + Pure Black OLED toggle
- Consistency Guard (Luhn IMEI/EID, MAC/Android ID/DRM ID checks, Auto-Sync, Canvas gauge, last-5 history)
- libxposed API 101 + legacy fallback hook engine (zero INTERNET permission)
- JSON SAF backup/restore, FLAG_SECURE shield, compact density, floating pill, Quick Settings tile, 4x1 widget

## Architecture
- Core: ConfigStore, ConsistencyGuard, HookChain, Randomizer
- Models: DeviceProfiles, CountryProfiles, SpoofConfig
- Xposed: ModuleMain, LegacyMain, HookEngine
- UI: MainActivity, ThemeHelper, MaskWidgetProvider, QuickMaskTileService

## Build
Configure a gitignored keystore.properties (never commit .jks/keystores), then run:
./gradlew clean assembleRelease --no-daemon

## License
MIT (see LICENSE)
