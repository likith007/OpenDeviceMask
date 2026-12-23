# Changelog

## [Unreleased]

### Legal
- Change the project license from MIT to Apache License 2.0, as approved by the project owner. The complete license text is in `LICENSE`.

### Fixed
- Do not mark a target package as ready when an apply attempt registered zero hook groups and reported no thrown exceptions.
- Add a regression test for the zero-hook registration case.

### Documentation
- Clarify that partial hook coverage is possible even when at least one hook group registers.
- Explicitly document that legacy API 82 preference delivery and device-protected-storage compatibility remain unverified.
- Clarify that ZIP alignment verification is performed only when `zipalign` is available.

## [1.2.2] - 2026-12-23

### Release
- Version **1.2.2** (versionCode **5**) for
  `io.github.likith007.opendevicemask`.
- Official signed APKs are built from the `v1.2.2` tag by the fail-closed GitHub
  Actions release workflow. The workflow requires the configured signing secrets,
  runs unit tests and lint, builds the release APK, verifies package/version,
  packaging/Xposed metadata and the expected certificate, then publishes the APK.
- Release signing certificate SHA-256:
  `f748df9d40a642ae78011a61ad94908e91589ca7c108a3d669ffa476d675e909`.
- **Upgrade warning:** this certificate differs from v1.2.1. An APK signed with the
  v1.2.2 key cannot update a v1.2.1 installation. Export configuration, uninstall the
  old app, install v1.2.2, and import the JSON backup. Uninstalling removes local
  app data.
- Automated JVM tests and static/build checks do not prove runtime hook behavior.
  Physical-device and emulator checks remain **NOT TESTED**; see
  [`docs/DEVICE_TEST.md`](docs/DEVICE_TEST.md).

### Fixed
- **Modern libxposed config delivery restored**: `io.github.libxposed:service:101.0.0`
  is packaged again (`implementation`), restoring `XposedProvider`/`XposedServiceHelper`
  and `RemotePreferences` sync; packaging it as `compileOnly` in 1.2.1 removed the
  provider from the merged manifest and DEX, so framework config sync could not work.
- **Installability**: Gradle release build keeps `resources.arsc` stored uncompressed
  and 4-byte aligned (Android 11+ requirement). Previous v1.2.1 `final-repaired.apk`
  had compressed `resources.arsc` and failed with "App not installed".
- Xposed entrypoint metadata (`assets/xposed_init`, `META-INF/xposed/java_init.list`)
  verified against actual DEX classes; R8 rules keep model/enum names and entrypoints.
- Hook failures stay retryable: `HookEngine.applyAll` returns `ApplyResult`, failed
  registrations are removed from the hooked set, and `ModuleMain`/`LegacyMain` mark
  a package ready only after a clean install. Config read failures are distinguished
  from non-target packages via `ProfileLookup`.
- Hook exceptions are isolated: a bug in our provider falls back to the original app
  call instead of crashing the target, and original-method exceptions are preserved.
- Widget-specific hook class loading now uses the target process class loader.
- Import validation (`ConfigValidator`), last-known-good config recovery, and honest
  save results: failed saves/imports no longer overwrite saved state or report success.
- Widget randomize uses a non-exported `WidgetRandomizeReceiver` with the action
  removed from exported filters; the previous sender check was ineffective.
- Apps list DiffUtil now rebinds rows when config/framework scope changes.
- Backup exclusion rules added (`fullBackupContent` + Android 12+ `dataExtractionRules`).
- Gradle wrapper network settings restored (timeout/retries) for reliable wrapper fetch.
- R8 `-dontwarn` for libxposed service and `implementation` dependency resolve the
  previous `minifyReleaseWithR8` missing-class failure.

### Changed
- Release workflow is maintained at
  [`.github/workflows/release.yml`](.github/workflows/release.yml): tag-only release
  builds require all signing secrets, decode the keystore outside the repository,
  verify the signed APK against the expected certificate and metadata, and fail
  closed instead of publishing an unsigned fallback.
- Android CI at [`.github/workflows/android.yml`](.github/workflows/android.yml)
  runs unit tests and lint, builds debug and unsigned release APKs, verifies their
  package/version and packaging metadata, and uploads APKs and reports.
- README documents the v1.2.2 release, v1.2.1 asset warnings, setup, security,
  limitations, and build/verification instructions.
- Added [`docs/DEVICE_TEST.md`](docs/DEVICE_TEST.md) checklist (runtime checks
  remain NOT TESTED).

## [1.2.1] - 2026-12-21 — Quality & security audit
### Added
- JVM unit tests (Randomizer Luhn/MAC/UA, ConsistencyGuard, SpoofConfig JSON)
- Improved CI: tests + lint on main/PR/tags, APK + lint-report artifacts
- Shared screen title/subtitle helpers for consistent fragment headers
### Security
- Widget internal randomize action removed from exported intent-filter;
  receiver sender check was intended to block foreign apps (flawed; replaced by a
  non-exported receiver in 1.2.2)
- QUERY_ALL_PACKAGES documented with narrow lint suppression
- Removed dead foregroundServiceType config from FloatingButtonService
### Fixed
- Retry-safe hook registration; profile resolved before package marked ready
- Widevine unique ID hooked on both byte-array and string overloads
- Realistic 4-part Chrome WebView UA build number
- DiffUtil-based adapter updates (regressed config/scope rebinding; fixed in 1.2.2)
### Changed
- Application ID renamed to io.github.likith007.opendevicemask
  (fresh install required for existing users)
- Note: new application ID = fresh install for existing users; old
  io.github.openmask installs must be uninstalled first
- Note: packaging libxposed service as `compileOnly` in this cycle broke modern
  RemotePreferences delivery; fixed in 1.2.2.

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
