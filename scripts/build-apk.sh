#!/usr/bin/env bash
# Linux; requires Android SDK 35, build-tools 35.0.0, JDK 17+ and Python 3.
set -euo pipefail
export LC_ALL=C TZ=UTC
root=$(cd "$(dirname "$0")/.." && pwd)
src="${APP_SOURCE:-$root/app/src/main}"
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:?Define ANDROID_HOME ou ANDROID_SDK_ROOT.}}"
bt="$sdk/build-tools/35.0.0"
lib="$sdk/platforms/android-35/android.jar"
out="${OUT_DIR:-$root/build}"
keydir="${ROTA_SIGN_DIR:-${XDG_STATE_HOME:-$HOME/.local/state}/rota-diaria/private-signing}"
mkdir -p "$out" "$keydir"
chmod 700 "$keydir"
work=$(mktemp -d)
trap 'rm -rf -- "$work"' EXIT
mkdir -p "$work/gen" "$work/classes" "$work/dex"
# Do not silently replace a partially missing signing identity.
if [[ ! -e "$keydir/identity.p12" && ! -e "$keydir/pass" ]]; then
 (umask 077; python3 -c 'import secrets; print(secrets.token_urlsafe(32))' > "$keydir/pass"
 keytool -genkeypair -storetype PKCS12 -keystore "$keydir/identity.p12" -storepass:file "$keydir/pass" -keypass:file "$keydir/pass" -alias rota -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Rota Diaria private test build" >/dev/null)
fi
test -s "$keydir/pass" && test -s "$keydir/identity.p12" || { echo "Identidade de assinatura incompleta." >&2; exit 1; }
res=()
if [[ -d "$src/res" ]] && [[ -n "$(find "$src/res" -type f -print -quit)" ]]; then
 "$bt/aapt2" compile --dir "$src/res" -o "$work/res.zip"
 res+=("$work/res.zip")
fi
assets=(); [[ ! -d "$src/assets" ]] || assets=(-A "$src/assets")
"$bt/aapt2" link -I "$lib" --java "$work/gen" --manifest "$src/AndroidManifest.xml" "${assets[@]}" "${res[@]}" -o "$work/resources.apk"
mapfile -d '' -t files < <(find "$src/java" "$work/gen" -name '*.java' -print0 | sort -z)
if command -v javac >/dev/null; then javac_cmd=(javac); else javac_cmd=(java -m jdk.compiler/com.sun.tools.javac.Main); fi
"${javac_cmd[@]}" -encoding UTF-8 -source 8 -target 8 -Xlint:-options -g:none -bootclasspath "$bt/core-lambda-stubs.jar:$lib" -d "$work/classes" "${files[@]}"
python3 - "$work" <<'PY'
import os,sys,zipfile
from pathlib import Path
w=Path(sys.argv[1])
with zipfile.ZipFile(w/'classes.jar','w') as z:
 for p in sorted((w/'classes').rglob('*.class')):
  z.writestr(zipfile.ZipInfo(p.relative_to(w/'classes').as_posix()),p.read_bytes())
PY
"$bt/d8" --release --min-api 26 --lib "$lib" --output "$work/dex" "$work/classes.jar"
python3 - "$work" <<'PY'
import sys,zipfile
from pathlib import Path
w=Path(sys.argv[1])
with zipfile.ZipFile(w/'resources.apk') as zi, zipfile.ZipFile(w/'combined.apk','w') as zo:
 for f in sorted(zi.infolist(),key=lambda x:x.filename):
  meta=zipfile.ZipInfo(f.filename)
  zo.writestr(meta,zi.read(f),compress_type=f.compress_type)
 for dex in sorted((w/'dex').glob('classes*.dex')):
  zo.writestr(zipfile.ZipInfo(dex.name),dex.read_bytes())
PY
apk="$out/Rota-Diaria.apk"
"$bt/zipalign" -f -P 16 4 "$work/combined.apk" "$work/aligned.apk"
"$bt/apksigner" sign --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --v4-signing-enabled false --ks "$keydir/identity.p12" --ks-key-alias rota --ks-pass file:"$keydir/pass" --out "$apk" "$work/aligned.apk"
"$bt/apksigner" verify --verbose --print-certs "$apk"
"$bt/zipalign" -c -P 16 4 "$apk"
"$bt/aapt" dump badging "$apk" | grep -E "^(package|sdkVersion|targetSdkVersion|uses-permission|application-label:|launchable-activity|native-code)"
(cd "$out"; sha256sum Rota-Diaria.apk)
