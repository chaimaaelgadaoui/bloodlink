#!/usr/bin/env bash
# Installe Prometheus et Grafana dans le namespace "monitoring" [SCRUM-264].
# A lancer sur la VM, depuis la racine du depot :  sudo bash deploy/monitoring/installer-monitoring.sh
# Mesure la memoire de la VM avant et apres (critere du ticket). Aucun mot de passe n'est affiche.
set -euo pipefail

VERSION_PROMETHEUS="31.3.4"   # a reverifier : helm search repo prometheus-community/prometheus
VERSION_GRAFANA="10.5.15"     # a reverifier : helm search repo grafana/grafana
export KUBECONFIG=/etc/rancher/k3s/k3s.yaml
KUBECTL="k3s kubectl"
DOSSIER="$(dirname "$0")"

echo "== Avant installation"; free -m | head -2; $KUBECTL describe node | grep -E "^  (cpu|memory) "

$KUBECTL get namespace monitoring >/dev/null 2>&1 || $KUBECTL create namespace monitoring
# Les pods de node-exporter lisent le systeme de la VM : profil "privileged" necessaire pour ce seul namespace
$KUBECTL label namespace monitoring --overwrite \
  pod-security.kubernetes.io/enforce=privileged pod-security.kubernetes.io/warn=baseline >/dev/null

if ! $KUBECTL -n monitoring get secret grafana-admin >/dev/null 2>&1; then
  umask 077
  $KUBECTL -n monitoring create secret generic grafana-admin \
    --from-literal=admin-user=admin --from-literal=admin-password="$(openssl rand -hex 24)" >/dev/null
  echo "Secret grafana-admin cree (le mot de passe n'est pas affiche)."
fi

helm repo add prometheus-community https://prometheus-community.github.io/helm-charts >/dev/null
helm repo add grafana https://grafana.github.io/helm-charts >/dev/null
helm repo update >/dev/null

helm upgrade --install prometheus prometheus-community/prometheus --version "$VERSION_PROMETHEUS" \
  -n monitoring -f "$DOSSIER/values-prometheus.yaml" --wait --timeout 10m
helm upgrade --install grafana grafana/grafana --version "$VERSION_GRAFANA" \
  -n monitoring -f "$DOSSIER/values-grafana.yaml" --wait --timeout 10m

# Tableau de bord « BloodLink - sante et securite » (charge automatiquement par Grafana)
$KUBECTL apply -f "$DOSSIER/tableau-bord-bloodlink.yaml"
# Regles de detection reliees au registre des risques [SCRUM-270]
$KUBECTL apply -f "$DOSSIER/alertes-securite.yaml"

echo "== Apres installation"; free -m | head -2; $KUBECTL describe node | grep -E "^  (cpu|memory) "
$KUBECTL -n monitoring get pods
echo "Acces a Grafana (depuis votre PC, via SSH) :"
echo "  ssh -L 3000:localhost:3000 bloodlink@<IP>  puis, sur la VM : sudo k3s kubectl -n monitoring port-forward svc/grafana 3000:80"
