#!/usr/bin/env bash
# Stellt sicher, dass das in backend/pom.xml gepinnte Vertragspaket vollstaendig
# als vendored Artefakt im Repo liegt. Die CI und jeder frische Klon haben keinen
# Zugang zum privaten Quell-Repo von sdlc-contracts.
set -euo pipefail

pom="${1:-backend/pom.xml}"
repo_dir="${2:-backend/libs/maven-repo}"
remedy="Neu einspielen mit: .\\scripts\\vendor-contracts.ps1 -Version <version>"

version=$(grep -A1 '<artifactId>sdlc-contracts</artifactId>' "$pom" \
  | sed -n 's:.*<version>\([^<]*\)</version>.*:\1:p' | head -1)

if [[ -z "$version" ]]; then
  echo "Keine Version von de.sdlc:sdlc-contracts in $pom gefunden." >&2
  exit 1
fi

base="$repo_dir/de/sdlc/sdlc-contracts/$version"
jar="$base/sdlc-contracts-$version.jar"
jar_pom="$base/sdlc-contracts-$version.pom"

for file in "$jar" "$jar_pom" "$jar.sha1" "$jar_pom.sha1"; do
  if [[ ! -f "$file" ]]; then
    echo "Fehlt: $file (gepinnte Version $version). $remedy" >&2
    exit 1
  fi
done

for file in "$jar" "$jar_pom"; do
  if ! printf '%s  %s\n' "$(cat "$file.sha1")" "$file" | sha1sum --check --status -; then
    echo "SHA1-Abweichung: $file. $remedy" >&2
    exit 1
  fi
done

if ! grep -q "<version>$version</version>" "$jar_pom"; then
  echo "Das vendored Pom deklariert nicht Version $version: $jar_pom. $remedy" >&2
  exit 1
fi

# Die Vertragstests lesen die Schemata aus dem Klassenpfad des Jars.
# Die Zip-Eintragsnamen stehen im Datei-Klartext, darum funktioniert die Pruefung
# auch ohne unzip (z. B. lokale Git-Bash ohne unzip).
schemas_missing=0
if command -v unzip >/dev/null 2>&1; then
  unzip -l "$jar" | grep -q 'sdlc-contracts/schemas/' || schemas_missing=1
else
  grep -a -q 'sdlc-contracts/schemas/' "$jar" || schemas_missing=1
fi
if [[ "$schemas_missing" -ne 0 ]]; then
  echo "Im vendored Jar fehlen die Schemata: $jar. $remedy" >&2
  exit 1
fi

echo "Vendored Vertragspaket de.sdlc:sdlc-contracts:$version ist vollstaendig."
