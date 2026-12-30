#!/usr/bin/env bash
# Falla si alguna librería nativa de 64 bits (arm64-v8a / x86_64) dentro de un .aab o .apk
# no está alineada a 16 KB (requisito de Google Play para apps que apuntan a Android 15+).
# Uso: scripts/check_16kb_alignment.sh ruta/al/app.aab
set -euo pipefail
PKG="${1:?Uso: $0 <archivo .aab o .apk>}"
WORK="$(mktemp -d)"
trap 'rm -rf "${WORK}"' EXIT
unzip -q -o "${PKG}" -d "${WORK}" 'base/lib/*' 'lib/*' 2>/dev/null || true
checked=0
failed=0
while IFS= read -r so; do
  abi="$(basename "$(dirname "${so}")")"
  case "${abi}" in arm64-v8a|x86_64) ;; *) continue ;; esac
  checked=$((checked + 1))
  min_align=""
  while IFS= read -r align; do
    value=$((align))
    if [ -z "${min_align}" ] || [ "${value}" -lt "${min_align}" ]; then min_align="${value}"; fi
  done < <(readelf -lW "${so}" | awk '$1 == "LOAD" { print $NF }')
  name="${abi}/$(basename "${so}")"
  if [ -z "${min_align}" ] || [ "${min_align}" -lt 16384 ]; then
    echo "UNALIGNED  ${name} (align=${min_align:-?})"
    failed=$((failed + 1))
  else
    echo "ALIGNED    ${name} (align=${min_align})"
  fi
done < <(find "${WORK}" -name '*.so' | sort)
echo "Librerías revisadas: ${checked}; sin alinear a 16 KB: ${failed}"
if [ "${checked}" -eq 0 ]; then
  echo "::warning::No se encontraron librerías nativas de 64 bits en ${PKG}"
fi
[ "${failed}" -eq 0 ]
