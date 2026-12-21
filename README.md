# OpenDeviceMask

Open-source Android Xposed/LSPosed device-identity spoofing module (v1.2.1 Royal Edition) built with Kotlin and Material 3 Expressive views.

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
