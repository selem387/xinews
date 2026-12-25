#!/usr/bin/env bash
# Prueba la descarga como la vería un teléfono.
# uso: probar.sh <https://sitio> <apk firmado que debe bajar>
set -uo pipefail
base=$1; apk=$2; mal=0; t=$(mktemp -d)
ok(){ if [ "$2" = "$3" ]; then echo "bien  $1"; else echo "MAL   $1: esperaba [$2], llegó [$3]"; mal=1; fi; }
pide(){ curl -sS --max-time 60 -A 'Mozilla/5.0 (Linux; Android 14; Pixel 7) Chrome/130 Mobile' "$@"; }
cab(){ grep -i "^$1:" "$t/cab" | tail -1 | cut -d' ' -f2- | tr -d '\r'; }
for r in /mxnews /mxnews/; do
  ok "abre $r" 200 "$(pide -o "$t/pag" -w '%{http_code}' "$base$r")"
  ok "$r es la página de la app" 1 "$(grep -c '<h1>MX News para Android</h1>' "$t/pag")"
done
ok "sin marcas por llenar" 0 "$(grep -c '@[A-Z]*@' "$t/pag")"
liga=$(grep -o 'href="/[^"]*\.apk"' "$t/pag" | cut -d'"' -f2)
ok "el botón baja el archivo" 200 "$(pide -D "$t/cab" -o "$t/apk" -w '%{http_code}' "$base$liga")"
ok "tipo de archivo de Android" application/vnd.android.package-archive "$(cab content-type)"
ok "se guarda como archivo" 'attachment; filename="MX-News.apk"' "$(cab content-disposition)"
ok "pregunta por versión nueva" no-cache "$(cab cache-control)"
ok "mismo archivo firmado" "$(sha256sum "$apk" | cut -d' ' -f1)" "$(sha256sum "$t/apk" | cut -d' ' -f1)"
ok "descarga por partes" 206 "$(pide -o /dev/null -r 0-99 -w '%{http_code}' "$base$liga")"
rm -rf "$t"; exit $mal
