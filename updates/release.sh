#!/usr/bin/env bash
# Publishes a new version of Verse Saver: phones with 2.17 or later see "Update available" on the
# start screen the next time they open it.
#
#   updates/release.sh 2.18 "Darker night style; faster search"
#
# 1. Sets versionName to the version given and adds 1 to versionCode (app/build.gradle.kts).
# 2. Builds the release APK and checks it's signed with Verse Saver's key (an update signed with
#    any other key can't install over the app, and would be refused anyway).
# 3. Splits it into pieces in updates/public/app/ (Cloudflare serves files up to 25 MB) and writes
#    latest.json (version, pieces, size, SHA-256, notes), removing the previous version's pieces.
# 4. Deploys the versesaver-updates Worker and downloads the live copy to check it.
# 5. Copies the APK to VerseSaver-<version>-release.apk in the project, for installing by hand.
set -euo pipefail

VERSION="${1:-}"
NOTES="${2:-}"
if [[ ! "$VERSION" =~ ^[0-9]+\.[0-9]+(\.[0-9]+)?$ ]]; then
  echo "Usage: updates/release.sh <version, e.g. 2.18> [\"what's new\"]" >&2
  exit 1
fi

HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(dirname "$HERE")"
GRADLE_FILE="$ROOT/app/build.gradle.kts"
OUT="$HERE/public/app"
API="https://versesaver-updates.rameninmytrombone.workers.dev"
# SHA-256 of the certificate in ~/.android/keys/pc-debug.keystore (Verse Saver's key).
CERT="383aeb6909ea96ea39ebb689803d85898ae7daae2bbc8d134253640fa35afc2a"
PART_BYTES=20000000

export JAVA_HOME="${JAVA_HOME:-$HOME/.jdks/jbr-21.0.11}"
SDK="${ANDROID_HOME:-$(cygpath -u "$LOCALAPPDATA")/Android/Sdk}"
BUILD_TOOLS="$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)"

newer() { [[ "$1" != "$2" && "$(printf '%s\n%s\n' "$1" "$2" | sort -V | tail -1)" == "$1" ]]; }
current_name="$(sed -n 's/^ *versionName = "\(.*\)"/\1/p' "$GRADLE_FILE")"
current_code="$(sed -n 's/^ *versionCode = \([0-9]*\).*/\1/p' "$GRADLE_FILE")"
published="$(sed -n 's/.*"versionName": *"\([^"]*\)".*/\1/p' "$OUT/latest.json" 2>/dev/null || true)"
published_code="$(sed -n 's/.*"versionCode": *\([0-9]*\).*/\1/p' "$OUT/latest.json" 2>/dev/null || true)"
if [[ -n "$published" ]] && ! newer "$VERSION" "$published"; then
  echo "Verse Saver $published is already published; give a newer version than that." >&2
  exit 1
fi
if [[ "$VERSION" == "$current_name" ]]; then
  code="$current_code" # already bumped in build.gradle.kts, not published yet
elif newer "$VERSION" "$current_name"; then
  code=$((current_code + 1))
else
  echo "The app is already at $current_name; give a newer version than that." >&2
  exit 1
fi
if [[ -n "$published_code" ]] && ((code <= published_code)); then code=$((published_code + 1)); fi

echo "== Verse Saver $VERSION (versionCode $code)"
sed -i "s/^\( *versionCode = \)[0-9]*/\1$code/; s/^\( *versionName = \)\".*\"/\1\"$VERSION\"/" "$GRADLE_FILE"

echo "== Building"
(cd "$ROOT" && ./gradlew -q :app:assembleRelease)
APK="$ROOT/app/build/outputs/apk/release/app-release.apk"

echo "== Checking the signature and version"
"$BUILD_TOOLS/apksigner.bat" verify --print-certs "$APK" | grep -qi "SHA-256 digest: $CERT" || {
  echo "The APK isn't signed with Verse Saver's key; phones couldn't install it as an update." >&2
  exit 1
}
badging="$("$BUILD_TOOLS/aapt2.exe" dump badging "$APK" | head -1)"
[[ "$badging" == *"versionCode='$code'"* && "$badging" == *"versionName='$VERSION'"* ]] || {
  echo "The built APK has the wrong version: $badging" >&2
  exit 1
}

echo "== Publishing"
mkdir -p "$OUT"
rm -f "$OUT"/*.part*
NAME="VerseSaver-$VERSION.apk"
(cd "$OUT" && split -b "$PART_BYTES" -d -a 2 "$APK" "$NAME.part")
SHA="$(sha256sum "$APK" | cut -d' ' -f1)"
SIZE="$(stat -c %s "$APK")"
PARTS="$(cd "$OUT" && ls "$NAME".part* | sort | tr '\n' ' ')"
node -e '
  const [code, name, sha, size, notes, file, ...parts] = process.argv.slice(1);
  // The leading slash is added here: Git Bash turns an argument like /app/x into a Windows path.
  const out = { versionCode: +code, versionName: name, parts: parts.map(p => "/app/" + p), sha256: sha, size: +size, notes, releasedAt: Date.now() };
  require("fs").writeFileSync(file, JSON.stringify(out, null, 2) + "\n");
' "$code" "$VERSION" "$SHA" "$SIZE" "$NOTES" "$OUT/latest.json" $PARTS
(cd "$HERE" && npx --yes wrangler@4.160.1 deploy)

echo "== Checking the live server"
live="$(curl -fsS "$API/app/latest.json?check=$(date +%s)")"
[[ "$live" == *"\"versionCode\": $code"* ]] || { echo "The server still says: $live" >&2; exit 1; }
# Download the pieces the way phones do and check the joined file.
live_sha="$(for p in $PARTS; do curl -fsS "$API/app/$p"; done | sha256sum | cut -d' ' -f1)"
[[ "$live_sha" == "$SHA" ]] || { echo "The live APK doesn't match." >&2; exit 1; }

cp "$APK" "$ROOT/VerseSaver-$VERSION-release.apk"
echo "== Done: Verse Saver $VERSION is live. Phones with 2.17 or later see it the next time it opens."
