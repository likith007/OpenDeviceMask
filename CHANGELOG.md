# Changelog

## [1.2.2] - 2026-12-23 — source prepared; official signed release blocked
### Release status
- Version bumped to **1.2.2** (versionCode **5**), package remains `io.github.likith007.opendevicemask`.
- Official signed release was **not published**: the original upstream keystore
  (`/root/OpenDeviceMask-keystore/openmask-release.jks`, alias `openmask`,
  cert SHA-256 `56:AC:65:B5:A6:F4:2E:EF:09:E0:7C:EE:24:9F:50:33:58:49:49:DE:2C:5D:BD:35:96:95:93:95:AD:06:5D:13`)
  is unavailable in the build environment. No replacement key was generated;
  no unsigned or wrongly-signed APK was published.
- Added JVM unit tests (52 tests total now including release metadata guards),
  ran `testDebugUnitTest`, `lintDebug`, `assembleDebug`, `assembleRelease`
  locally, and the existing Android CI workflow passed on PR #1. Physical-device/
  emulator runtime verification is **NOT TESTED** (unavailable in environment).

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
  registrations are removed from the hooked set, and `ModuleMain`/`LegacyMain` mark a
  package ready only after a clean install. Config read failures are distinguished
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
- Hardened Release workflow prepared locally: runs from repo root, requires tag + all
  signing secrets, decodes keystore outside the repo, uses env-based signing, verifies
  the APK with the original certificate SHA-256 and metadata/packaging checks, and
  **fails closed** (never publishes unsigned fallback builds).
- Hardened Android CI workflow prepared locally: runs unit tests, lint, debug +
  unsigned release builds, verifies both APKs with `scripts/verify_apk.py`, and
  uploads APKs/reports.
  Both workflow files are preserved on local branch `local/v1.2.2-with-workflows`
  (commit `cc6c19e`) but are not yet on the remote branch because the current OAuth
  token lacks `workflow` scope. The existing remote release workflow still has an
  unsigned fallback and must not be used until the hardened workflow is pushed.
- README rewritten for v1.2.2 with accurate release status, v1.2.1 asset warnings,
  setup, security, limitations, and build/verification instructions.
- Added `docs/DEVICE_TEST.md` checklist (all runtime checks marked NOT TESTED).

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
