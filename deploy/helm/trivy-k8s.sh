#!/usr/bin/env bash
# Analyse Trivy du cluster K3s (configuration, RBAC, secrets, vulnerabilites des images) [SCRUM-261].
# Lecture seule : rien n'est cree, modifie ou supprime dans le cluster (le collecteur de noeud, qui cree un Job,
# est desactive). Trivy est telecharge en version FIGEE (la meme que la CI) et son empreinte SHA256 est verifiee.
# Usage (sur la VM) :  sudo bash deploy/helm/trivy-k8s.sh [namespace]      (par defaut : staging)
# Resultats : ~/trivy/config-<namespace>.txt et ~/trivy/vuln-<namespace>.txt (aucun secret n'y est ecrit en clair).
set -euo pipefail

NS="${1:-staging}"
VERSION="0.77.0"
DOSSIER="${TRIVY_DIR:-$HOME/trivy}"
KUBECONFIG_K3S="${KUBECONFIG:-/etc/rancher/k3s/k3s.yaml}"

mkdir -p "$DOSSIER"
cd "$DOSSIER"

if [[ ! -x "$DOSSIER/trivy" ]] || ! "$DOSSIER/trivy" --version | grep -q "Version: $VERSION"; then
  ARCHIVE="trivy_${VERSION}_Linux-64bit.tar.gz"
  BASE="https://github.com/aquasecurity/trivy/releases/download/v${VERSION}"
  curl --proto '=https' --tlsv1.2 -fsSL -o "$ARCHIVE" "$BASE/$ARCHIVE"
  curl --proto '=https' --tlsv1.2 -fsSL -o "trivy_${VERSION}_checksums.txt" "$BASE/trivy_${VERSION}_checksums.txt"
  # Verification de l'empreinte SHA256 publiee par l'editeur : arret immediat si elle ne correspond pas
  grep " $ARCHIVE\$" "trivy_${VERSION}_checksums.txt" | sha256sum -c -
  tar -xzf "$ARCHIVE" trivy
  rm -f "$ARCHIVE"
fi

TRIVY="$DOSSIER/trivy"
export TRIVY_CACHE_DIR="$DOSSIER/cache"

echo "== 1/2 Configuration, RBAC et secrets (namespace $NS) =="
"$TRIVY" k8s --kubeconfig "$KUBECONFIG_K3S" --include-namespaces "$NS" --disable-node-collector \
  --scanners misconfig,rbac,secret --report summary --timeout 15m | tee "config-$NS.txt"

echo "== 2/2 Vulnerabilites des images (namespace $NS) : peut durer une dizaine de minutes =="
"$TRIVY" k8s --kubeconfig "$KUBECONFIG_K3S" --include-namespaces "$NS" --disable-node-collector \
  --scanners vuln --severity CRITICAL,HIGH --report summary --timeout 30m | tee "vuln-$NS.txt"

echo "Termine. Regle : aucune vulnerabilite CRITICAL sur nos images (voir docs/gestion-vulnerabilites.md)."
