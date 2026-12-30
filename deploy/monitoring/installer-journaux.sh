#!/usr/bin/env bash
# Installe Loki et Grafana Alloy dans le namespace monitoring, a cote de Prometheus et Grafana [SCRUM-265].
# A lancer sur la VM, depuis la racine du depot, APRES installer-monitoring.sh (SCRUM-264) :
#   sudo bash deploy/monitoring/installer-journaux.sh
# Puis relancer installer-monitoring.sh : Grafana recoit la source de donnees Loki (values-grafana.yaml).
set -euo pipefail

VERSION_LOKI="${VERSION_LOKI:-7.8.0}"    # verifiee le 30/12/2026 : helm search repo grafana/loki
VERSION_ALLOY="${VERSION_ALLOY:-1.17.0}" # verifiee le 30/12/2026 : helm search repo grafana/alloy
export KUBECONFIG=/etc/rancher/k3s/k3s.yaml
KUBECTL="k3s kubectl"
DOSSIER="$(dirname "$0")"

helm repo add grafana https://grafana.github.io/helm-charts >/dev/null 2>&1 || true
helm repo update >/dev/null
if [[ -z "$VERSION_LOKI" || -z "$VERSION_ALLOY" ]]; then
  echo "Versions disponibles (a epingler) :"
  helm search repo grafana/loki --versions | sed -n 1,3p
  helm search repo grafana/alloy --versions | sed -n 1,3p
  echo "Relancer avec : sudo VERSION_LOKI=<x.y.z> VERSION_ALLOY=<x.y.z> bash $0"
  exit 1
fi

$KUBECTL get namespace monitoring >/dev/null 2>&1 || { echo "Namespace monitoring absent : lancer d'abord installer-monitoring.sh"; exit 1; }
echo "== Avant installation"; free -m | head -2; $KUBECTL describe node | grep -E "^  (cpu|memory) "

helm upgrade --install loki grafana/loki --version "$VERSION_LOKI" \
  -n monitoring -f "$DOSSIER/loki.yaml" --wait --timeout 10m
helm upgrade --install alloy grafana/alloy --version "$VERSION_ALLOY" \
  -n monitoring -f "$DOSSIER/alloy.yaml" --wait --timeout 10m

echo "== Apres installation"; free -m | head -2; $KUBECTL describe node | grep -E "^  (cpu|memory) "
$KUBECTL -n monitoring get pods
echo "Verification : les journaux arrivent dans Loki"
$KUBECTL -n monitoring logs deploy/alloy --tail=20 | grep -i -E "error|loki" || true
