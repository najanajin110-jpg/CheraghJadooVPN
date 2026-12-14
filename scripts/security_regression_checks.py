#!/usr/bin/env python3
"""Fast source-level regression checks for NovaShield security-critical invariants."""
from pathlib import Path

root = Path(__file__).resolve().parents[1]
scanner = (root / "app/src/main/java/com/novashield/guardian2090/ThreatScanner.java").read_text()
intel = (root / "app/src/main/java/com/novashield/guardian2090/ThreatIntel.java").read_text()
manifest = (root / "app/src/main/AndroidManifest.xml").read_text()
gradle = (root / "app/build.gradle").read_text()
workflow = (root / ".github/workflows/android.yml").read_text()
main = (root / "app/src/main/java/com/novashield/guardian2090/MainActivity.java").read_text()

checks = {
    "scanner deduplicates findings before scoring": "if (list.contains(finding) || list.size() >= MAX_FINDINGS) return 0;" in scanner,
    "boot receiver permission check is present": 'has(info, "android.permission.RECEIVE_BOOT_COMPLETED")) {' in scanner,
    "direct threat lookup validates exact returned SHA-256": "sha256.equalsIgnoreCase(returnedHash)" in intel,
    "persistent malware hash cache is bounded": "while (merged.size() > 50000)" in intel and "while (known.size() > 50000)" in intel,
    "cleartext network traffic is disabled": 'android:usesCleartextTraffic="false"' in manifest,
    "release version is 2.9.0": "versionName '2.9.0'" in gradle and "versionCode 24" in gradle,
    "release signing is mandatory": "if (!hasReleaseSigning)" in gradle and "signingConfigs.debug" not in gradle,
    "workflow rejects missing signing secrets": "Required release-signing secret" in workflow,
    "workflow verifies APK certificate": "apksigner" in workflow and "Signer #1 certificate SHA-256 digest:" in workflow,
    "installed scan includes service and receiver metadata": "PackageManager.GET_SERVICES | PackageManager.GET_RECEIVERS" in main,
    "installed scan iterates split APKs": "splitSourceDirs" in main,
    "DEX budget exhaustion marks scan incomplete": "scannedBytes >= MAX_DEX_BYTES" in scanner,
}
for name, passed in checks.items():
    print(("PASS" if passed else "FAIL") + ": " + name)
if not all(checks.values()):
    raise SystemExit(1)
