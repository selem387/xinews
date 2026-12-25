#!/usr/bin/env bash
# Arma la carpeta que se publica en https://intiviso.com/mxnews
# uso: armar.sh <carpeta de salida>
set -euo pipefail
aqui=$(cd "$(dirname "$0")" && pwd); sale=$1
apk=$(ls "$aqui"/../entrega/MX-News-*.apk | sort -V | tail -1)
version=$(basename "$apk" .apk); version=${version#MX-News-}
peso=$(awk -v b="$(stat -c %s "$apk")" 'BEGIN{printf "%.1f", b/1000000}')
mkdir -p "$sale"
cp "$aqui"/{Dockerfile,nginx.conf} "$sale"/
cp "$apk" "$sale/MX-News.apk"
sed "s/@VERSION@/$version/; s/@PESO@/$peso/" "$aqui/index.html" > "$sale/index.html"
printf '%s %s\n' "$version" "$(sha256sum "$apk" | cut -d' ' -f1)" > "$sale/version.txt"
