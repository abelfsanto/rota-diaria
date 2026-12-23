#!/usr/bin/env bash
# Official Android SDK packages; use subject to the Android SDK License Agreement.
# https://developer.android.com/studio/terms
set -euo pipefail
dest="${1:?Indica uma nova pasta para o SDK Android 35.}"
mkdir -p "$dest"
dest=$(cd "$dest" && pwd)
if [[ -d "$dest/build-tools/35.0.0" || -d "$dest/platforms/android-35" ]]; then echo "O destino já contém este SDK. Nada alterado." >&2; exit 1; fi
d=$(mktemp -d); trap 'rm -rf -- "$d"' EXIT
cd "$d"
dl=https://dl.google.com/android/repository
curl -fLSs --retry 2 "$dl/build-tools_r35_linux.zip" -o build-tools.zip
curl -fLSs --retry 2 "$dl/platform-35_r02.zip" -o platform.zip
sha256sum -c <<'HASHES'
bd3a4966912eb8b30ed0d00b0cda6b6543b949d5ffe00bea54c04c81e1561d88  build-tools.zip
0988cacad01b38a18a47bac14a0695f246bc76c1b06c0eeb8eb0dc825ab0c8e0  platform.zip
HASHES
mkdir -p "$dest/build-tools" "$dest/platforms"
unzip -q build-tools.zip -d build-unpacked; mv build-unpacked/android-15 "$dest/build-tools/35.0.0"
unzip -q platform.zip -d "$dest/platforms"
printf 'SDK pronto: %s\n' "$dest"
