#!/usr/bin/env bash
# Costruisce l'APK firmato e prepara (o pubblica) la release su GitHub.
# Uso: scripts/pubblica-release.sh [--pubblica] "Novità uno" "Novità due" ...
# Senza --pubblica prepara solo i file in build/release/ e non tocca GitHub.
set -euo pipefail
cd "$(dirname "$0")/.."
export JAVA_HOME="${JAVA_HOME:-/Applications/Android Studio.app/Contents/jbr/Contents/Home}"

PUBBLICA=0
if [[ "${1:-}" == "--pubblica" ]]; then PUBBLICA=1; shift; fi

[[ -f "$HOME/.lumo-signing/keystore.properties" ]] || { echo "Manca ~/.lumo-signing/keystore.properties: l'APK non sarebbe firmato."; exit 1; }

CODE=$(grep -E '^\s*versionCode\s*=' app/build.gradle.kts | head -1 | grep -Eo '[0-9]+')
NAME=$(grep -E '^\s*versionName\s*=' app/build.gradle.kts | head -1 | sed -E 's/.*"([^"]+)".*/\1/')
TAG="v$NAME"

./gradlew --quiet assembleRelease
APK=app/build/outputs/apk/release/app-release.apk
OUT=build/release; rm -rf "$OUT"; mkdir -p "$OUT"
cp "$APK" "$OUT/Lumo-$NAME.apk"
SHA=$(shasum -a 256 "$OUT/Lumo-$NAME.apk" | cut -d' ' -f1)
SIZE=$(stat -f%z "$OUT/Lumo-$NAME.apk")

python3 - "$CODE" "$NAME" "$TAG" "$SHA" "$SIZE" "$OUT/versione.json" "$@" <<'PY'
import json, sys, time
code, name, tag, sha, size, out, *notes = sys.argv[1:]
json.dump({
    "versionCode": int(code), "versionName": name,
    "url": f"https://github.com/kilotto/LumoTV/releases/download/{tag}/Lumo-{name}.apk",
    "sha256": sha, "size": int(size), "notes": notes,
    "published": int(time.time()),
}, open(out, "w"), ensure_ascii=False, indent=2)
PY

echo "Versione $NAME (codice $CODE), $SIZE byte, SHA-256 $SHA"
if [[ $PUBBLICA -eq 0 ]]; then echo "File pronti in $OUT/. Aggiungi --pubblica per caricarli su GitHub."; exit 0; fi

gh release create "$TAG" "$OUT/Lumo-$NAME.apk" "$OUT/versione.json" \
  --repo kilotto/LumoTV --title "Lumo $NAME" --notes "Lumo $NAME. Sorgente (GPL-3.0): https://github.com/kilotto/LumoTV"
echo "Pubblicata: https://github.com/kilotto/LumoTV/releases/tag/$TAG"
