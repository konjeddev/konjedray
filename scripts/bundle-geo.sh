#!/usr/bin/env bash
# Package the latest verified databases as APK assets. No network access on the phone.
set -euo pipefail
root=$(cd "$(dirname "$0")/.." && pwd)
assets="$root/app/src/main/assets/xray"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cd "$tmp"
url=https://github.com/Loyalsoldier/v2ray-rules-dat/releases/latest/download
for file in geosite.dat geoip.dat; do
    curl -fsSL --retry 3 "$url/$file" -o "$file"
    curl -fsSL --retry 3 "$url/$file.sha256sum" -o "$file.sha256sum"
    printf '%s  %s\n' "$(cut -c1-64 "$file.sha256sum")" "$file" | sha256sum --check
done
sha256sum geosite.dat geoip.dat > manifest.txt
mkdir -p "$assets"
cp geosite.dat geoip.dat manifest.txt "$assets/"
