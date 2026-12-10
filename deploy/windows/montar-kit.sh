#!/usr/bin/env bash
# Builds the Windows kit zip: installer, scripts, the app jar and the instructions.
# Usage: deploy/windows/montar-kit.sh   (from the repository root; needs Java 25)
set -euo pipefail
repo="$(cd "$(dirname "$0")/../.." && pwd)"
out="$repo/target/kit"
# Kit name: release tag when building a tagged commit, otherwise date and commit.
version="$(cd "$repo" && git describe --tags --exact-match 2>/dev/null || echo "$(date +%Y%m%d)-$(git rev-parse --short HEAD)")"

(cd "$repo" && ./mvnw -B -q --no-transfer-progress -DskipTests package)
rm -rf "$out" && mkdir -p "$out/vestigium-kit/app" "$out/vestigium-kit/scripts"
cp "$repo"/target/vestigium-*.jar "$out/vestigium-kit/app/vestigium.jar"

# Windows PowerShell 5.1 and Notepad need CRLF; scripts and text also get a UTF-8 BOM.
to_windows() { printf '\xEF\xBB\xBF' > "$2"; sed 's/$/\r/' "$1" >> "$2"; }
src="$repo/deploy/windows"
to_windows "$src/instalar.ps1" "$out/vestigium-kit/instalar.ps1"
to_windows "$src/LEIA-ME.txt" "$out/vestigium-kit/LEIA-ME.txt"
sed 's/$/\r/' "$src/Instalar.bat" > "$out/vestigium-kit/Instalar.bat"
for f in "$src"/scripts/*.ps1; do to_windows "$f" "$out/vestigium-kit/scripts/$(basename "$f")"; done

(cd "$out" && zip -qr "vestigium-kit-$version.zip" vestigium-kit)
echo "$out/vestigium-kit-$version.zip"
