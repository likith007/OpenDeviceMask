# Device / emulator verification checklist

**Current status for v1.2.2: NOT TESTED.** Automated build/signature checks do not
replace runtime verification. The checks below still need to be performed on a rooted
device with an installed LSPosed-compatible framework (modern libxposed API 101 and
legacy API 82 where applicable).

| Check | Status |
|---|---|
| Install APK over/after uninstall (`adb install -r`) without "App not installed" | NOT TESTED |
| App launches; tabs, themes, and save dock render without crash | NOT TESTED |
| Save config and confirm "sent to Xposed RemotePreferences" message | NOT TESTED |
| LSPosed/Vector module scope shows OpenDeviceMask and selected target apps | NOT TESTED |
| Modern API 101: `XposedProvider` receives binder; `ModuleMain` loads in target | NOT TESTED |
| Legacy API 82: `LegacyMain` loads; `XSharedPreferences` reads config | NOT TESTED |
| Legacy API 82: confirm XSharedPreferences can read the device-protected config store on Android 8–16 | NOT TESTED |
| Target app sees spoofed Build/model/fingerprint/identifier values | NOT TESTED |
| A zero-hook apply result does not mark a package ready (JVM regression test) | AUTOMATED TEST; CI RUN REQUIRED |
| Widget randomize button changes values; foreign app broadcast is rejected | NOT TESTED |
| Quick Settings tile and floating pill behavior | NOT TESTED |
| JSON export/import validation and rejected-import behavior | NOT TESTED |
| Force-stop target app via root shortcut | NOT TESTED |

## Manual smoke test outline

1. Download the signed v1.2.2 APK from the
   [GitHub Releases page](https://github.com/likith007/OpenDeviceMask/releases).
   Verify its package/version and signer certificate before installing. The expected
   certificate SHA-256 is `f748df9d40a642ae78011a61ad94908e91589ca7c108a3d669ffa476d675e909`.
2. Install via `adb install -r OpenDeviceMask-v1.2.2-release-signed.apk`.
3. Enable module in framework manager, set scope to a disposable target app, select the
   same target in the Apps tab, save, force-stop, relaunch target, and compare values
   with the app's self-test panel.
4. Check logcat tags `OpenDeviceMask`/`Xposed` for hook group counts and any warnings.
   Treat zero registered hook groups as a failure to spoof; one or more groups only
   confirms partial registration, not complete field coverage.
5. Test widget randomize and verify an explicit broadcast to the internal action from a
   different package does nothing.
6. Test export/import, then uninstall/reinstall and confirm no backup restore occurs.

## Results log

Record the Android version/API, device model, framework name/version/API, target app
package, APK SHA-256, signer certificate fingerprint, and the result of each check.
Do not mark a check passed without recording the observed result.
