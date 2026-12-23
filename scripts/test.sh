#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"
python3 tests/test_storage_sqlite.py
bash tests/export/run.sh
out="$(mktemp -d)"
trap 'rm -rf -- "$out"' EXIT
if command -v javac >/dev/null 2>&1; then
  compiler=(javac)
else
  compiler=(java -m jdk.compiler/com.sun.tools.javac.Main)
fi
"${compiler[@]}" -encoding UTF-8 -d "$out" app/src/main/java/pt/rotadiaria/app/GpsFilter.java tests/gps/GpsFilterTest.java
java -cp "$out" pt.rotadiaria.app.GpsFilterTest
