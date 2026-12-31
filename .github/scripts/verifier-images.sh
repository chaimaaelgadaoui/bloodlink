#!/usr/bin/env bash
# Verifie les images d'une release avant tout deploiement [SCRUM-262 (N-10), EX-21, risque CE-9].
# Usage : bash .github/scripts/verifier-images.sh <vX.Y.Z> [deploy/gitops/<env>/release.yaml]
# Variables : COSIGN_PUB (cle publique lue sur main), GITHUB_REPOSITORY (proprietaire/depot), GH_TOKEN.
# Controles, pour chaque image :
#   1. digests.txt de la release <vX.Y.Z> : les 11 services de base, plus les services optionnels s'ils sont
#      presents (backup, a partir de la release qui l'ajoute), une ligne par service, images ghcr.io du depot.
#      Les anciennes releases (11 images) restent donc promouvables pour un retour arriere ;
#   2. si release.yaml est donne : il contient EXACTEMENT ces digests (un digest change a la main est refuse) ;
#   3. cosign verify : signature valide avec cosign.pub ;
#   4. cosign verify-attestation : SBOM CycloneDX et provenance signes ; la provenance prouve que l'image
#      a ete construite par release.yml depuis le tag <vX.Y.Z> de ce depot.
# Une seule erreur arrete tout (code 1) : rien n'est deploye.
set -euo pipefail

TAG="${1:?usage : verifier-images.sh <vX.Y.Z> [release.yaml]}"
RELEASE_YAML="${2:-}"
: "${COSIGN_PUB:?COSIGN_PUB manquant (cle publique cosign lue sur main)}"
: "${GITHUB_REPOSITORY:?GITHUB_REPOSITORY manquant}"

# Services obligatoires dans toute release
SERVICES="api-gateway auth-service center-service config-server donor-service eureka-server frontend loyalty-service matching-service notification-service request-service"
# Services acceptes en plus, s'ils sont presents (image de sauvegarde, PR #211)
OPTIONNELS="backup"
PROPRIETAIRE="${GITHUB_REPOSITORY%%/*}"
PROPRIETAIRE="${PROPRIETAIRE,,}"
SOURCE_ATTENDUE="git+https://github.com/${GITHUB_REPOSITORY}@refs/tags/${TAG}"

erreur() { echo "::error::$*" >&2; exit 1; }

[[ "$TAG" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || erreur "Tag invalide : $TAG (attendu vX.Y.Z)"
[[ -s "$COSIGN_PUB" ]] || erreur "Cle publique introuvable : $COSIGN_PUB"

TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

# ---- 1. digests.txt de la release ----
gh release download "$TAG" --repo "$GITHUB_REPOSITORY" --pattern digests.txt --dir "$TMP" \
  || erreur "Release $TAG ou son digests.txt introuvable"
sort "$TMP/digests.txt" > "$TMP/attendus.txt"
# Aucun service inconnu, aucun doublon
connus=" $SERVICES $OPTIONNELS "
while read -r service _; do
  [[ "$connus" == *" $service "* ]] || erreur "$TAG : service inconnu dans digests.txt : $service"
done < "$TMP/attendus.txt"
[[ -z "$(cut -d' ' -f1 "$TMP/attendus.txt" | uniq -d)" ]] || erreur "$TAG : service en double dans digests.txt"

presents="$SERVICES"
for service in $OPTIONNELS; do
  if grep -qE "^${service} " "$TMP/attendus.txt"; then presents="$presents $service"; fi
done
NB="$(wc -w <<< "$presents")"
[[ "$(wc -l < "$TMP/attendus.txt")" -eq "$NB" ]] || erreur "digests.txt de $TAG : $NB lignes attendues"

for service in $presents; do
  ligne="$(grep -E "^${service} " "$TMP/attendus.txt" || true)"
  [[ "$(printf '%s\n' "$ligne" | grep -c .)" -eq 1 ]] || erreur "$TAG : une ligne attendue pour $service"
  [[ "$ligne" =~ ^${service}\ ghcr\.io/${PROPRIETAIRE}/bloodlink-${service}@sha256:[0-9a-f]{64}$ ]] \
    || erreur "$TAG : ligne invalide pour $service : $ligne"
done
cut -d' ' -f2 "$TMP/attendus.txt" > "$TMP/refs.txt"

# ---- 2. release.yaml de l'environnement = exactement ces digests ----
if [[ -n "$RELEASE_YAML" ]]; then
  [[ -s "$RELEASE_YAML" ]] || erreur "Fichier introuvable : $RELEASE_YAML"
  yq -r '.spec.postRenderers[0].kustomize.images[] | .name + "@" + .digest' "$RELEASE_YAML" | sort > "$TMP/gitops.txt"
  if ! diff -u "$TMP/refs.txt" "$TMP/gitops.txt"; then
    erreur "$RELEASE_YAML ne contient pas exactement les $NB digests de la release $TAG"
  fi
  echo "OK : $RELEASE_YAML = les $NB digests de $TAG"
fi

# ---- 3 et 4. Signature, SBOM et provenance ----
while read -r ref; do
  cosign verify --key "$COSIGN_PUB" --private-infrastructure "$ref" < /dev/null > /dev/null \
    || erreur "Signature invalide ou absente : $ref"
  cosign verify-attestation --key "$COSIGN_PUB" --private-infrastructure --type cyclonedx "$ref" < /dev/null > /dev/null \
    || erreur "SBOM non signe : $ref"
  cosign verify-attestation --key "$COSIGN_PUB" --private-infrastructure --type slsaprovenance "$ref" < /dev/null > "$TMP/provenance.json" \
    || erreur "Provenance non signee : $ref"
  # Au moins une provenance signee doit venir de release.yml, a partir du tag demande
  jq -r '.payload' "$TMP/provenance.json" | while read -r charge; do
    printf '%s' "$charge" | base64 -d | jq -r '[.predicate.invocation.configSource.uri, .predicate.invocation.configSource.entryPoint] | join(" ")'
  done > "$TMP/origines.txt"
  grep -qxF "${SOURCE_ATTENDUE} .github/workflows/release.yml" "$TMP/origines.txt" \
    || erreur "Provenance inattendue pour $ref (attendu : $SOURCE_ATTENDUE, release.yml)"
  echo "OK : $ref (signature, SBOM, provenance $TAG)"
done < "$TMP/refs.txt"

echo "Les $NB images de $TAG sont signees, attestees et construites par release.yml depuis $TAG."
