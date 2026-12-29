#!/usr/bin/env bash
# Teste l'isolation reseau [SCRUM-261] : un pod "intrus" (sans aucune autorisation) ne doit joindre
# AUCUN composant. Le test reussit quand TOUS les appels sont refuses (delai depasse).
# Usage : deploy/helm/tester-isolation.sh <namespace>
# Prerequis : application deployee avec networkPolicy.enabled=true sur un cluster qui applique les
# NetworkPolicy (K3s : oui).
set -u
NS="${1:?usage : $0 <namespace>}"
POD="intrus-test"

cleanup() { kubectl delete pod "$POD" -n "$NS" --ignore-not-found --now >/dev/null 2>&1; }
trap cleanup EXIT

# Pod aux couleurs "pod de l'application" mais sans etiquette de service connue : aucune regle ne le vise
kubectl run "$POD" -n "$NS" --image=curlimages/curl:8.10.1 --restart=Never \
  --labels="app.kubernetes.io/name=intrus" \
  --overrides='{"spec":{"securityContext":{"runAsNonRoot":true,"runAsUser":10001,"seccompProfile":{"type":"RuntimeDefault"}},"containers":[{"name":"intrus-test","image":"curlimages/curl:8.10.1","command":["sleep","300"],"securityContext":{"allowPrivilegeEscalation":false,"capabilities":{"drop":["ALL"]}}}]}}' \
  >/dev/null
kubectl wait --for=condition=Ready "pod/$POD" -n "$NS" --timeout=120s >/dev/null || { echo "Pod de test non pret"; exit 2; }

CIBLES=(
  "api-gateway:8080/actuator/health"
  "auth-service:8087/actuator/health"
  "donor-service:8081/actuator/health"
  "donor-service:8081/internal/donors/by-user/1/contact"
  "request-service:8082/actuator/health"
  "matching-service:8083/actuator/health"
  "center-service:8084/actuator/health"
  "notification-service:8085/actuator/health"
  "loyalty-service:8086/actuator/health"
  "config-server:8888/actuator/health"
  "eureka-server:8761/eureka/apps"
  "kafka:29092"
  "postgres:5432"
  "redis:6379"
)

echec=0
for cible in "${CIBLES[@]}"; do
  # --connect-timeout 4 : un flux refuse n'est jamais repondu (delai depasse)
  if kubectl exec "$POD" -n "$NS" -- curl -s -o /dev/null --connect-timeout 4 "http://$cible" 2>/dev/null; then  # NOSONAR : test interne au cluster, le but est justement de sonder en clair
    echo "FAILLE  : $cible est joignable par l'intrus"; echec=1
  else
    code=$?
    # 28 = delai depasse (flux bloque) ; 52/56 = connexion ouverte puis fermee (protocole non HTTP) = joignable
    if [[ "$code" -eq 28 || "$code" -eq 7 ]]; then echo "refuse  : $cible"; else echo "FAILLE  : $cible a repondu (code curl $code)"; echec=1; fi
  fi
done

[[ "$echec" -eq 0 ]] && echo "OK : l'intrus n'atteint aucun composant." || echo "ECHEC : au moins un flux reste ouvert."
exit "$echec"
