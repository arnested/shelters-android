#!/usr/bin/env bash
# Puts the website together in a folder. The pictures are the same as on Google Play.
set -euo pipefail

here=$(cd "$(dirname "$0")" && pwd)
output=${1:?"Usage: build.sh <folder for the website>"}
pictures=$here/../play-store

mkdir -p "$output/en" "$output/images"
cp "$here/index.html" "$here/style.css" "$output/"
cp "$here/en/index.html" "$output/en/"
cp "$pictures/icon.svg" "$pictures/feature-graphic.png" "$output/images/"
# The text covers these stars on a wide screen.
sed -E '/<circle cx="(50|90|190|300|402)"/d' "$pictures/feature-graphic.svg" >"$output/images/feature-graphic.svg"
for name in phone-1-map phone-3-shelter phone-4-dark landscape-1-map; do
  cp "$pictures/screenshots/$name.png" "$output/images/"
done
