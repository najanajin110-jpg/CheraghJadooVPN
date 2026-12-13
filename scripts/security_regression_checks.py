#!/usr/bin/env python3
"""Fast source-level regression checks for NovaShield security-critical invariants."""
from pathlib import Path

root = Path(__file__).resolve().parents[1]
scanner = (root / "app/src/main/java/com/novashield/guardian2090/ThreatScanner.java").read_text()
intel = (root / "app/src/main/java/com/novashield/guardian2090/ThreatIntel.java").read_text()
manifest = (root / "app/src/main/AndroidManifest.xml").read_text()
gradle = (root / "app/build.gradle").read_text()

checks = {
    "scanner deduplicates findings before scoring": "if (list.contains(finding) || list.size() >= MAX_FINDINGS) return 0;" in scanner,
    "boot receiver permission check is not duplicated": 'has(info, "android.permission.RECEIVE_BOOT_COMPLETED")) {' in scanner,
    "direct threat lookup validates exact returned SHA-256": "sha256.equalsIgnoreCase(returnedHash)" in intel,
    "persistent malware hash cache is bounded": "while (merged.size() > 50000)" in intel and "while (known.size() > 50000)" in intel,
    "cleartext network traffic is disabled": 'android:usesCleartextTraffic="false"' in manifest,
    "release version is 2.8.0": "versionName '2.8.1'" in gradle,
    "installed scan includes service and receiver metadata": "PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS" in (root / "app/src/main/java/com/novashield/guardian2090/MainActivity.java").read_text(),
    "installed scan iterates split APKs": "splitSourceDirs" in (root / "app/src/main/java/com/novashield/guardian2090/MainActivity.java").read_text(),
    "DEX budget exhaustion marks scan incomplete": "scannedBytes >= MAX_DEX_BYTES" in scanner,
}
for name, passed in checks.items():
    print(("PASS" if passed else "FAIL") + ": " + name)
if not all(checks.values()):
    raise SystemExit(1)
