#!/usr/bin/env bash
# Verifie qu'une image est signee par notre cle (cosign.pub) et porte ses 2 attestations.
# Usage : scripts/verify-image.sh <image>@sha256:<digest>
# Code de sortie non nul si l'image est non signee, modifiee, ou designee par un tag.
set -euo pipefail
ref="${1:?usage: $0 <image>@sha256:<digest>}"
key="${COSIGN_PUBLIC_KEY:-$(dirname "$0")/../cosign.pub}"
case "$ref" in
  *@sha256:*) ;;
  *) echo "REFUSE : l'image doit etre designee par son digest (@sha256:...)" >&2; exit 2 ;;
esac
extra=(${COSIGN_EXTRA_ARGS:-})
cosign verify --key "$key" --private-infrastructure "${extra[@]}" "$ref" > /dev/null
for t in cyclonedx slsaprovenance; do
  cosign verify-attestation --key "$key" --private-infrastructure --type "$t" "${extra[@]}" "$ref" > /dev/null
done
echo "OK : $ref signee, SBOM et provenance verifies"
