#!/bin/sh
set -eu
here=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
root=$(CDPATH= cd -- "$here/../.." && pwd)
out=$(mktemp -d)
trap 'rm -rf -- "$out"' EXIT
cp "$here/DriveStore.fixture" "$out/DriveStore.java"
if command -v javac >/dev/null 2>&1; then
  javac -encoding UTF-8 -d "$out" "$root/app/src/main/java/pt/rotadiaria/app/TripExport.java" "$out/DriveStore.java" "$here/TripExportTest.java"
else
  java -m jdk.compiler/com.sun.tools.javac.Main -encoding UTF-8 -d "$out" "$root/app/src/main/java/pt/rotadiaria/app/TripExport.java" "$out/DriveStore.java" "$here/TripExportTest.java"
fi
java -cp "$out" pt.rotadiaria.app.TripExportTest
