#!/usr/bin/env bash
# Declenche volontairement les 3 regles BloodLink [SCRUM-269].
# Usage : ./test-alerts.sh <deployment> [namespace]   ex. ./test-alerts.sh donor-service bloodlink
set -euo pipefail
DEP="${1:?deployment requis}"
NS="${2:-bloodlink}"
TOKEN=/var/run/secrets/kubernetes.io/serviceaccount/token

echo "1/3 shell dans le conteneur"
kubectl exec -n "$NS" "deploy/$DEP" -- sh -c 'true'

# Les images BloodLink tournent sans root : /etc/shadow n'est pas lisible,
# on lit donc le jeton du compte de service (monte par defaut et lisible).
echo "2/3 lecture d'un fichier sensible"
kubectl exec -n "$NS" "deploy/$DEP" -- cat "$TOKEN" >/dev/null

echo "3/3 connexion sortante vers une IP publique"
kubectl exec -n "$NS" "deploy/$DEP" -- wget -T 3 -qO /dev/null http://1.1.1.1 || true

echo "Grafana > Explore > Loki : {source=\"syscall\"} |= \"BloodLink\""
