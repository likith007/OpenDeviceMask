# Changelog

Notable user-facing changes are recorded here. Technical verification status is documented in [Device testing](docs/DEVICE_TEST.md).

## Unreleased

### Fixed
- Do not report a target package as successfully applied when an attempt registers zero hook groups.
- Add regression coverage for zero-hook apply results.

### Documentation
- Simplify the README and make setup, requirements, privacy and limitations easier to find.
- Clarify which framework paths still require physical-device verification.

### Legal
- Change the project license from MIT to Apache License 2.0. See [LICENSE](LICENSE).

## [1.2.2] — 2026-12-23

### Fixed
- Restore the packaged libxposed service dependency required for the modern framework integration path.
- Keep release APK resources correctly packaged and aligned for installation on supported Android versions.
- Verify Xposed entrypoint metadata against the packaged classes.
- Improve configuration validation, last-known-good recovery and save-result reporting.
- Make widget randomization use a non-exported receiver.
- Improve app-list refresh behavior and hook failure handling.

### Changed
- Require configured signing secrets and verify the release APK before publishing.
- Add APK metadata and packaging checks to the build workflows.
- Document the v1.2.1 signing-certificate upgrade incompatibility.

### Verification
- Automated tests and build checks are available in GitHub Actions.
- Runtime behavior in LSPosed-compatible frameworks remains device-dependent and is not considered verified until the checklist in [docs/DEVICE_TEST.md](docs/DEVICE_TEST.md) is completed.

## [1.2.1] — 2026-12-21

### Added
- Initial JVM unit-test coverage for identifier generation and profile consistency.
- GitHub Actions build and lint workflow.
- Additional device presets and identity fields.

### Changed
- Renamed the application ID to `io.github.likith007.opendevicemask`. Existing installations using the previous application ID require a fresh install.

## [1.2.0] — 2026-12-20

### Added
- Royal theme collection and Pure Black OLED option.
- Identity history, combination templates and home-screen widget.
- Improved app-list rendering and scope guidance.

## [1.1.0] — 2026-12-20

### Added
- Device and country presets.
- Additional build, network, carrier and media-DRM identity fields.

## [1.0.0] — 2026-12-20

- Initial release.
