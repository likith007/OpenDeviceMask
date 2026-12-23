# Device testing

This checklist tracks manual runtime verification of OpenDeviceMask. Automated CI confirms that the project builds and its automated tests pass; it does not prove that hooks work inside another app.

<sub>Current status: **NOT TESTED** on a physical device.</sub>

## Test environment

Record these details before testing:

| Detail | Value |
|---|---|
| Device and model | |
| Android version / API | |
| Framework and version | |
| Framework API path | Modern 101 / Legacy 82 |
| OpenDeviceMask version | |
| APK SHA-256 | |
| Target app package | |

## Checklist

Mark an item **PASS** only after observing the result on the device. Use **FAIL** or **NOT TESTED** otherwise.

| Test | Status |
|---|---|
| Install and launch the APK | NOT TESTED |
| Navigate the main tabs and change theme | NOT TESTED |
| Save a profile and reopen the app to confirm persistence | NOT TESTED |
| Enable the module and configure framework scope | NOT TESTED |
| Modern API 101: framework service/provider connects and configuration reaches the module | NOT TESTED |
| Legacy API 82: entrypoint loads and configuration is readable through XSharedPreferences | NOT TESTED |
| Target app receives selected Build/device values | NOT TESTED |
| Target app receives selected network/carrier values where supported | NOT TESTED |
| Widget randomization works; external apps cannot invoke its internal receiver | NOT TESTED |
| Quick Settings tile and floating shortcut work | NOT TESTED |
| JSON export and valid import work | NOT TESTED |
| Invalid JSON import is rejected without changing the saved profile | NOT TESTED |
| Optional root force-stop action works | NOT TESTED |

## Smoke-test procedure

1. Install the signed APK and note its SHA-256 and signing-certificate fingerprint.
2. Enable OpenDeviceMask in the framework manager.
3. Add a disposable test app to the framework scope and select the same package in OpenDeviceMask.
4. Configure a small set of recognizable test values and save.
5. Force-stop the target app, launch it again, and inspect the values from inside that app.
6. Review the OpenDeviceMask and Xposed logs for registration failures.
7. Repeat separately for modern API 101 and legacy API 82 where supported.
8. Test export/import and the widget only after basic configuration delivery works.

## Interpreting results

- **Zero hook groups registered:** treat the apply attempt as unsuccessful.
- **One or more groups registered:** this confirms only partial registration; it does not prove every configured field is covered.
- **No visible change in the target app:** check framework scope, process restart, configuration delivery and per-package logs before concluding that a particular hook is unsupported.

Do not describe a framework path or Android version as supported based only on successful APK installation. Record the test result and environment first.
