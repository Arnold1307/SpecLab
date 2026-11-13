#!/usr/bin/env bash
set -euo pipefail

migration_dir="${1:-backend/src/main/resources/db/migration}"
declare -A seen=()

for file in "$migration_dir"/V*__*.sql; do
  [[ -f "$file" ]] || continue
  filename="${file##*/}"
  version="${filename#V}"
  version="${version%%__*}"
  if [[ ! "$version" =~ ^[0-9]+([._][0-9]+)*$ ]]; then
    echo "Invalid Flyway version in migration filename: $file" >&2
    exit 1
  fi
  version="${version//_/.}"
  IFS='.' read -r -a parts <<< "$version"
  normalized=()
  for part in "${parts[@]}"; do
    while [[ ${#part} -gt 1 && "$part" == 0* ]]; do
      part="${part#0}"
    done
    normalized+=("$part")
  done
  while ((${#normalized[@]} > 1)); do
    last_index=$((${#normalized[@]} - 1))
    [[ "${normalized[$last_index]}" == "0" ]] || break
    unset "normalized[$last_index]"
  done
  canonical_version=$(IFS=.; printf '%s' "${normalized[*]}")
  if [[ -n "${seen[$canonical_version]:-}" ]]; then
    echo "Duplicate Flyway version $canonical_version: ${seen[$canonical_version]} and $file" >&2
    exit 1
  fi
  seen["$canonical_version"]="$file"
done