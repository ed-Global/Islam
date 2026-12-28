#!/usr/bin/env bash
# Runs on GitHub Actions only: removes AI Studio traces before the build.
set -euo pipefail
NEW_ID="com.krsan.azkari"
if [[ ! "$NEW_ID" =~ ^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$ ]]; then echo "Set a valid lowercase NEW_ID first"; exit 1; fi
sed -i -E "s/applicationId *= *\"[^\"]*\"/applicationId = \"$NEW_ID\"/" app/build.gradle.kts
{ grep -rlIE 'com\.example\b' app/src app/build.gradle.kts app/proguard-rules.pro || true; } |
  xargs -r sed -i -E "s/com\.example\b/$NEW_ID/g"
# image_1798226153568.jpg -> image.jpg
find app/src -path '*/res/*' -type f | { grep -E '_[0-9]{13}\.[a-z0-9]+$' || true; } |
while read -r f; do
  dir=$(dirname "$f"); file=$(basename "$f"); old=${file%.*}; new=${old%_*}
  if compgen -G "$dir/$new.*" >/dev/null; then continue; fi
  mv "$f" "$dir/$new.${file##*.}"
  { grep -rlIw "$old" app/src || true; } | xargs -r sed -i "s/\b$old\b/$new/g"
done
