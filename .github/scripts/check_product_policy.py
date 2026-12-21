#!/usr/bin/env python3
"""Narrow automated guardrail; human review remains required."""
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

root = Path(__file__).resolve().parents[2]
android = "{http://schemas.android.com/apk/res/android}"
errors = []
for path in (root / "app/src").rglob("AndroidManifest.xml"):
    manifest = ET.parse(path).getroot()
    for permission in manifest.findall("uses-permission"):
        if permission.get(android + "name") == "android.permission.INTERNET":
            errors.append(f"{path.relative_to(root)}: INTERNET permission")

patterns = [r"com\.android\.billingclient", r"com\.revenuecat", r"com\.google\.android\.gms:play-services-ads", r"com\.google\.firebase:firebase-analytics"]
for path in list(root.rglob("*.gradle.kts")) + [root / "gradle/libs.versions.toml"]:
    if any(part in {"build", ".gradle"} for part in path.parts):
        continue
    text = path.read_text(encoding="utf-8")
    for pattern in patterns:
        if re.search(pattern, text, re.IGNORECASE):
            errors.append(f"{path.relative_to(root)}: prohibited dependency {pattern}")

# Only quoted user-facing literals, not identifiers such as Project or Progress.
ui_pattern = re.compile(r'"(?:PRO|VIP|Upgrade|Remove Watermark|Watch Ad to Unlock)"', re.IGNORECASE)
for path in (root / "app/src/main").rglob("*"):
    if path.is_file() and path.suffix in {".kt", ".xml"}:
        if ui_pattern.search(path.read_text(encoding="utf-8")):
            errors.append(f"{path.relative_to(root)}: prohibited UI literal")

if errors:
    print("Product policy check failed:\n" + "\n".join(errors), file=sys.stderr)
    sys.exit(1)
print("Product policy check passed (limited automated rules).")
