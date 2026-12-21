# Changelog

## [1.2.1] - 2026-12-21 — Quality & security audit
### Added
- JVM unit tests (Randomizer Luhn/MAC/UA, ConsistencyGuard, SpoofConfig JSON)
- Improved CI: tests + lint on main/PR/tags, APK + lint-report artifacts
- Shared screen title/subtitle helpers for consistent fragment headers
### Security
- Widget randomize action sender-verified (no longer triggerable by foreign apps)
- QUERY_ALL_PACKAGES documented with narrow lint suppression
- Removed dead foregroundServiceType config from FloatingButtonService
### Fixed
- Retry-safe hook registration; profile resolved before package marked ready
- Widevine unique ID hooked on both byte-array and string overloads
- Realistic 4-part Chrome WebView UA build number
- DiffUtil-based adapter updates (no full-list flicker)
### Changed
- Application ID renamed to io.github.likith007.opendevicemask
  (fresh install required for existing users)

## [Unreleased]
### Security
- Widget internal randomize action removed from exported intent-filter;
  receiver now verifies the sender (own process or signature-level
  `io.github.likith007.opendevicemask.permission.CONTROL_WIDGET` holders) so foreign apps
  can no longer trigger randomization
- QUERY_ALL_PACKAGES documented and narrowly suppressed (essential for the
  Apps scope manager; app is not distributed via Google Play)
- FloatingButtonService: removed unused foregroundServiceType/specialUse
  declaration (service never calls startForeground)

### Fixed
- Hook registration failures are now retryable (failed signatures removed
  from the hooked set instead of being marked as permanently hooked)
- ModuleMain/LegacyMain resolve the profile before marking a package as
  handled, so transient config/prefs failures no longer permanently skip
  spoofing for that process
- Widevine device unique ID now hooked on both the byte-array and string
  overloads of MediaDrm.getProperty*

### Changed
- WebView User-Agent uses a realistic 4-part Chrome build number
  (X.0.0.0 was itself a detection fingerprint)
- CI now runs unit tests and lint on pushes to main, PRs and tags, and
  uploads debug + release APKs and the lint report

### Added
- JVM unit tests for Randomizer (Luhn IMEI/EID, MAC, Android ID, DRM ID,
  UA), ConsistencyGuard (issue flagging) and SpoofConfig (JSON round-trip,
  malformed input)

## [1.2.0] - 2026-12-20 — Royal Edition
### Added
- 10 Royal & Signature themes + Pure Black OLED toggle
- Canvas ConsistencyGaugeView, SpringAnimation press physics, Combo Templates, Identity History
- LruCache app icons, scope-gap banner, 4x1 MaskWidgetProvider
- GitHub Actions CI workflow (.github/workflows/android.yml)
### Fixed
- HapticFeedbackConstants.CONFIRM API 26-29 guard and ConfigStore.syncOnServiceBind overload

## [1.1.0] - 2026-12-20
- 78 device presets, 24 country presets, SECURITY_PATCH/device_name/NetworkInterface/MediaDrm hooks, R8 keep rules

## [1.0.0] - 2026-12-20
- Initial release
