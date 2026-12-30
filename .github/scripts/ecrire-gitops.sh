#!/usr/bin/env bash
# Ecrit l'etat voulu d'un environnement pour Flux [SCRUM-262 (N-10)].
#   deploy/gitops/<env>/source.yaml  : le chart Helm fige au tag de la release
#   deploy/gitops/<env>/release.yaml : la release Helm "bloodlink" et les 11 images par DIGEST
# Usage : bash .github/scripts/ecrire-gitops.sh <staging|demo> <vX.Y.Z> <digests.txt>
# Le fichier digests.txt vient de la release GitHub (release.yml) : "<service> <image>@sha256:<empreinte>".
# Ce script n'ecrit que des fichiers : il ne verifie rien (voir verifier-images.sh) et ne contient aucun secret.
set -euo pipefail

ENV_CIBLE="${1:?usage : ecrire-gitops.sh <staging|demo> <vX.Y.Z> <digests.txt>}"
TAG="${2:?tag manquant}"
DIGESTS="${3:?fichier digests.txt manquant}"

case "$ENV_CIBLE" in
  staging|demo) ;;
  *) echo "Environnement inconnu : $ENV_CIBLE (staging ou demo)" >&2; exit 1 ;;
esac
[[ "$TAG" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Tag invalide : $TAG (attendu vX.Y.Z)" >&2; exit 1; }
[[ -s "$DIGESTS" ]] || { echo "Fichier vide ou absent : $DIGESTS" >&2; exit 1; }

DOSSIER="deploy/gitops/${ENV_CIBLE}"
mkdir -p "$DOSSIER"

cat > "${DOSSIER}/source.yaml" <<EOF
# Source du chart Helm de ${ENV_CIBLE^^}, figee au tag de la release [SCRUM-262]
# Fichier ecrit par .github/scripts/ecrire-gitops.sh : ne pas le modifier a la main.
# Une modification du chart sur main ne part jamais seule : il faut une PR de promotion approuvee.
apiVersion: source.toolkit.fluxcd.io/v1
kind: GitRepository
metadata:
  name: bloodlink-chart
  namespace: ${ENV_CIBLE}
spec:
  interval: 5m
  url: https://github.com/chaimaaelgadaoui/bloodlink
  ref:
    tag: ${TAG}
  # Seul le chart est telecharge
  ignore: |
    /*
    !/deploy/helm/bloodlink/
EOF

{
  cat <<EOF
# Release Helm "bloodlink" de ${ENV_CIBLE^^} appliquee par Flux [SCRUM-262]
# Fichier ecrit par .github/scripts/ecrire-gitops.sh : ne pas le modifier a la main.
# Version : ${TAG}. Les 11 images sont designees par leur DIGEST (digests.txt de la release),
# verifiees par cosign sur chaque PR (gitops-verify.yml) avant la fusion.
# Aucun secret ici : le chart utilise le Secret bloodlink-secrets deja cree sur la VM.
apiVersion: helm.toolkit.fluxcd.io/v2
kind: HelmRelease
metadata:
  name: bloodlink
  namespace: ${ENV_CIBLE}
spec:
  # Meme nom que la release installee a la main (SCRUM-107) : Flux la reprend
  releaseName: bloodlink
  interval: 10m
  timeout: 20m
  # Compte limite au namespace ${ENV_CIBLE} (RBAC minimal, risque CE-10)
  serviceAccountName: flux-deployer
  chart:
    spec:
      chart: ./deploy/helm/bloodlink
      reconcileStrategy: Revision
      sourceRef:
        kind: GitRepository
        name: bloodlink-chart
      valuesFiles:
        - ./deploy/helm/bloodlink/values.yaml
        - ./deploy/helm/bloodlink/values-${ENV_CIBLE}.yaml
  # Nom d'hote (contient l'IP de la VM) : ConfigMap creee sur la VM, jamais commitee
  valuesFrom:
    - kind: ConfigMap
      name: bloodlink-hote
      valuesKey: ingress-host
      targetPath: ingress.host
  install:
    remediation:
      retries: 1
  # Echec d'une mise a jour : retour automatique a la version precedente
  upgrade:
    remediation:
      retries: 1
      strategy: rollback
  # Une modification faite a la main dans le cluster est annulee (pause : "suspend", pas "kubectl scale")
  driftDetection:
    mode: enabled
  postRenderers:
    - kustomize:
        images:
EOF
  while read -r service ref; do
    [[ -n "${service}" ]] || continue
    printf '          - name: %s\n            digest: %s\n' "${ref%@*}" "${ref#*@}"
  done < <(sort "$DIGESTS")
} > "${DOSSIER}/release.yaml"

echo "Ecrit : ${DOSSIER}/source.yaml et ${DOSSIER}/release.yaml (${TAG})"
