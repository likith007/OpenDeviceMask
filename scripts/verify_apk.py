#!/usr/bin/env python3
"""Verify OpenDeviceMask APK identity, layout, Xposed metadata, and optional signature."""

import argparse
import glob
import hashlib
import os
import re
import shutil
import subprocess
import sys
import zipfile

EXPECTED_PACKAGE = "io.github.likith007.opendevicemask"
LEGACY_ENTRY = "io.github.likith007.opendevicemask.xposed.LegacyMain"
MODERN_ENTRY = "io.github.likith007.opendevicemask.xposed.ModuleMain"
WIDGET_RECEIVER = "io.github.likith007.opendevicemask.ui.tools.WidgetRandomizeReceiver"


def fail(message):
    print(f"verify_apk: FAIL: {message}", file=sys.stderr)
    sys.exit(1)


def find_tool(explicit, name):
    if explicit:
        if not os.path.isfile(explicit) or not os.access(explicit, os.X_OK):
            fail(f"{name} not executable: {explicit}")
        return explicit
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if sdk:
        matches = glob.glob(os.path.join(sdk, "build-tools", "*", name))
        if matches:
            def version_key(path):
                ver = os.path.basename(os.path.dirname(path))
                return [int(p) if p.isdigit() else 0 for p in ver.split(".")]
            return sorted(matches, key=version_key)[-1]
    found = shutil.which(name)
    if found:
        return found
    return None


def run(cmd):
    return subprocess.run(cmd, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("apk")
    parser.add_argument("--package", default=EXPECTED_PACKAGE)
    parser.add_argument("--version-code", type=int, required=True)
    parser.add_argument("--version-name", required=True)
    parser.add_argument("--require-cert", help="Expected signer certificate SHA-256 fingerprint")
    parser.add_argument("--allow-unsigned", action="store_true",
                        help="Skip signature verification (CI unsigned release artifact)")
    parser.add_argument("--aapt2")
    parser.add_argument("--apksigner")
    parser.add_argument("--zipalign")
    args = parser.parse_args()

    if not os.path.isfile(args.apk):
        fail(f"APK not found: {args.apk}")

    with open(args.apk, "rb") as handle:
        apk_bytes = handle.read()
    print(f"APK: {args.apk}")
    print(f"Size: {len(apk_bytes)} bytes")
    print(f"SHA-256: {hashlib.sha256(apk_bytes).hexdigest()}")

    # --- ZIP structure -----------------------------------------------------
    try:
        with zipfile.ZipFile(args.apk) as apk:
            bad = apk.testzip()
            if bad:
                fail(f"Corrupt ZIP entry: {bad}")
            names = set(apk.namelist())
            required = [
                "resources.arsc",
                "assets/xposed_init",
                "META-INF/xposed/java_init.list",
                "META-INF/xposed/module.prop",
                "META-INF/xposed/scope.list",
            ]
            for entry in required:
                if entry not in names:
                    fail(f"Missing APK entry: {entry}")
            if apk.getinfo("resources.arsc").compress_type != zipfile.ZIP_STORED:
                fail("resources.arsc must be STORED (uncompressed) for Android 11+ installs")

            def read(entry):
                return apk.read(entry).decode("utf-8").strip()

            legacy = read("assets/xposed_init")
            modern = read("META-INF/xposed/java_init.list")
            if legacy != LEGACY_ENTRY:
                fail(f"assets/xposed_init is {legacy!r}, expected {LEGACY_ENTRY!r}")
            if modern != MODERN_ENTRY:
                fail(f"java_init.list is {modern!r}, expected {MODERN_ENTRY!r}")
            prop = read("META-INF/xposed/module.prop")
            for expected in ("minApiVersion=101", "targetApiVersion=101", "exceptionMode=protective"):
                if expected not in prop.splitlines():
                    fail(f"module.prop missing {expected}")

            dex_descriptors = [
                "L" + LEGACY_ENTRY.replace(".", "/") + ";",
                "L" + MODERN_ENTRY.replace(".", "/") + ";",
                "L" + WIDGET_RECEIVER.replace(".", "/") + ";",
            ]
            dex_blobs = b"".join(apk.read(name) for name in sorted(names) if re.fullmatch(r"classes\d*\.dex", name))
            for descriptor in dex_descriptors:
                if descriptor.encode() not in dex_blobs:
                    fail(f"Missing class in DEX: {descriptor}")
    except zipfile.BadZipFile as exc:
        fail(f"Not a valid APK/ZIP: {exc}")

    # --- Android manifest / badging ---------------------------------------
    aapt2 = find_tool(args.aapt2, "aapt2")
    if not aapt2:
        fail("aapt2 was not found (pass --aapt2 or set ANDROID_HOME)")
    badging = run([aapt2, "dump", "badging", args.apk])
    if badging.returncode != 0:
        fail(f"aapt2 dump badging failed:\n{badging.stdout}")
    first = badging.stdout.splitlines()[0] if badging.stdout else ""
    match = re.search(
        r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", first
    )
    if not match:
        fail(f"Could not parse aapt2 badging first line: {first!r}")
    pkg, code, name = match.group(1), int(match.group(2)), match.group(3)
    if pkg != args.package:
        fail(f"Package is {pkg}, expected {args.package}")
    if code != args.version_code:
        fail(f"versionCode is {code}, expected {args.version_code}")
    if name != args.version_name:
        fail(f"versionName is {name}, expected {args.version_name}")
    if "android.permission.INTERNET" in badging.stdout:
        fail("APK unexpectedly requests INTERNET permission")

    xmltree = run([aapt2, "dump", "xmltree", args.apk, "--file", "AndroidManifest.xml"])
    if xmltree.returncode != 0:
        fail(f"aapt2 dump xmltree failed:\n{xmltree.stdout}")
    tree = xmltree.stdout
    if "io.github.libxposed.service.XposedProvider" not in tree:
        fail("Merged manifest is missing libxposed XposedProvider")
    if f"{args.package}.XposedService" not in tree:
        fail("Merged manifest is missing XposedService provider authority")
    lines = tree.splitlines()
    receiver_idx = next((i for i, line in enumerate(lines) if WIDGET_RECEIVER in line), None)
    if receiver_idx is None:
        fail("Merged manifest is missing WidgetRandomizeReceiver")
    receiver_block = "\n".join(lines[receiver_idx:receiver_idx + 4])
    if "exported" not in receiver_block or "false" not in receiver_block:
        fail("WidgetRandomizeReceiver is not declared exported=false")

    # --- zipalign ----------------------------------------------------------
    zipalign = find_tool(args.zipalign, "zipalign")
    if zipalign:
        aligned = run([zipalign, "-c", "4", args.apk])
        if aligned.returncode != 0:
            fail(f"zipalign verification failed:\n{aligned.stdout}")

    # --- signature ---------------------------------------------------------
    if args.require_cert:
        apksigner = find_tool(args.apksigner, "apksigner")
        if not apksigner:
            fail("apksigner was not found (pass --apksigner or set ANDROID_HOME)")
        verified = run([apksigner, "verify", "--verbose", "--print-certs", args.apk])
        if verified.returncode != 0:
            fail(f"APK signature verification failed:\n{verified.stdout}")
        digests = re.findall(r"(?:Signer #\d+|V2 Signer): certificate SHA-256 digest: ([0-9a-fA-F:]+)", verified.stdout)
        if not digests:
            fail("apksigner did not report a signer certificate digest")
        expected = args.require_cert.replace(":", "").lower()
        actual = [d.replace(":", "").lower() for d in digests]
        if len(actual) != 1:
            fail(f"Expected exactly one signer, found {len(actual)}")
        if actual[0] != expected:
            fail(f"Signer certificate mismatch: got {actual[0]}, expected {expected}")
        if "Verified using v2 scheme (APK Signature Scheme v2): true" not in verified.stdout:
            fail("APK is not verified with APK Signature Scheme v2")
        print(f"Signer certificate SHA-256: {actual[0]}")
    elif args.allow_unsigned:
        print("Signature: not checked (unsigned CI artifact allowed)")
    else:
        fail("Provide --require-cert SHA256 (official release) or --allow-unsigned (CI)")

    print("verify_apk: OK")


if __name__ == "__main__":
    main()
