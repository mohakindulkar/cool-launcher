#!/usr/bin/env bash
# Builds the signed release and stages it as the in-app update:
#   dist/CoolLauncher.apk  - the APK phones download
#   dist/version.json      - what the updater reads (versionCode decides "newer")
# Usage: scripts/publish.sh "Short summary" "Change one" "Change two" ...
# Then commit dist/ and push: every phone on an older version sees the update.
set -euo pipefail
cd "$(dirname "$0")/.."
[ -f signing/keystore.properties ] || { echo "signing/keystore.properties missing: updates must be signed with the release key." >&2; exit 1; }
./gradlew -q assembleRelease
apk=app/build/outputs/apk/release/app-release.apk
code=$(grep -m1 'versionCode =' app/build.gradle.kts | grep -o '[0-9]\+')
name=$(grep -m1 'versionName =' app/build.gradle.kts | sed 's/.*"\(.*\)".*/\1/')
cp "$apk" dist/CoolLauncher.apk
python3 - "$code" "$name" "$(stat -c %s dist/CoolLauncher.apk)" "$@" <<'PY'
import json, sys
code, name, size, *rest = sys.argv[1:]
notes, changes = (rest[0], rest[1:]) if rest else ("", [])
json.dump({"versionCode": int(code), "versionName": name, "sizeBytes": int(size), "notes": notes, "changes": changes},
          open("dist/version.json", "w"), indent=2, ensure_ascii=False)
PY
echo "Staged $name ($code): commit dist/ and push."
