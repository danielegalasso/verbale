#!/bin/sh
# Pubblica una release: i telefoni con Verbale la propongono da soli alla prima apertura.
# Prima alza versionCode e versionName in AndroidManifest.xml e fai il commit.
# Uso: ./release.sh "Cosa cambia"      (serve gh, già collegato al tuo account)
set -eu
cd "$(dirname "$0")"
NOTES=${1:?"Uso: ./release.sh \"Cosa cambia\""}
KEY=13e590daada207f64b2307b79fa8d58351d3d905bb27bb98aff40136e0dd7c84
[ -f debug.keystore ] || { echo "Manca debug.keystore: senza quella chiave i telefoni rifiutano l'aggiornamento."; exit 1; }
[ -z "$(git status --porcelain)" ] || { echo "Ci sono modifiche senza commit."; exit 1; }
VERSION=$(sed -n 's/.*versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
./build.sh
apksigner verify --print-certs build/verbale.apk 2>/dev/null | grep -q "$KEY" \
  || { echo "L'APK è firmato con una chiave diversa: non lo pubblico."; exit 1; }
git push origin HEAD
gh release create "v$VERSION" build/verbale.apk --repo danielegalasso/verbale \
  --target "$(git rev-parse HEAD)" --title "Verbale $VERSION" --notes "$NOTES"
