#!/usr/bin/env bash
# Declenche volontairement les 3 regles BloodLink [SCRUM-269].
# Usage : ./test-alerts.sh [deployment] [namespace]   defaut : frontend staging
set -euo pipefail
DEP="${1:-frontend}"
NS="${2:-staging}"
TOKEN=/var/run/secrets/kubernetes.io/serviceaccount/token

echo "1/3 shell dans le conteneur"
kubectl exec -n "$NS" "deploy/$DEP" -- sh -c 'true'

# Les pods BloodLink n'ont pas de jeton de compte de service (automountServiceAccountToken: false)
# et tournent sans root : la tentative de lecture de /etc/shadow echoue, mais c'est elle que Falco doit voir.
echo "2/3 tentative de lecture d'un fichier sensible"
kubectl exec -n "$NS" "deploy/$DEP" -- cat /etc/shadow "$TOKEN" >/dev/null 2>&1 || true

echo "3/3 connexion sortante vers Internet"
kubectl exec -n "$NS" "deploy/$DEP" -- wget -T 3 -qO /dev/null https://example.com || true

echo "Grafana > Explore > Loki : {namespace=\"falco\"} |= \"BloodLink\""
