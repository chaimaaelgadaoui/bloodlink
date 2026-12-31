#!/usr/bin/env bash
# Teste l'isolation reseau [SCRUM-261] avec deux "intrus" (pods sans aucune autorisation) :
#   1. un intrus DANS le namespace de l'application : il est bloque par le refus de sortie par defaut ;
#   2. un intrus dans un AUTRE namespace (defaut : default), qui n'a aucune restriction de sortie : seul
#      le refus d'ENTREE des services peut l'arreter. C'est ce second test qui prouve les regles d'entree.
# Le test reussit quand TOUS les appels sont refuses (delai depasse ou connexion rejetee).
# Usage : deploy/helm/tester-isolation.sh <namespace> [namespace-de-l-intrus-externe]
# Prerequis : application deployee avec networkPolicy.enabled=true sur un cluster qui applique les
# NetworkPolicy (K3s : oui).
set -u
NS="${1:?usage : $0 <namespace> [namespace-externe]}"
NS_EXTERNE="${2:-default}"
POD="intrus-test"
IMAGE="curlimages/curl:8.10.1"

cleanup() {
  kubectl delete pod "$POD" -n "$NS" --ignore-not-found --now >/dev/null 2>&1
  kubectl delete pod "$POD" -n "$NS_EXTERNE" --ignore-not-found --now >/dev/null 2>&1
}
trap cleanup EXIT

# Sans etiquette de service connue : aucune regle d'autorisation ne vise ce pod
lancer_intrus() { # $1 = namespace
  kubectl run "$POD" -n "$1" --image="$IMAGE" --restart=Never --labels="app.kubernetes.io/name=intrus" \
    --overrides='{"spec":{"securityContext":{"runAsNonRoot":true,"runAsUser":10001,"seccompProfile":{"type":"RuntimeDefault"}},"containers":[{"name":"intrus-test","image":"'"$IMAGE"'","command":["sleep","300"],"securityContext":{"allowPrivilegeEscalation":false,"capabilities":{"drop":["ALL"]}}}]}}' \
    >/dev/null
  kubectl wait --for=condition=Ready "pod/$POD" -n "$1" --timeout=120s >/dev/null || { echo "Pod de test non pret dans $1"; exit 2; }
}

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

# $1 = namespace de l'intrus, $2 = suffixe DNS ajoute au nom du service ("" ou ".<ns>.svc.cluster.local")
sonder() {
  local ns_intrus="$1" suffixe="$2" cible hote reste code
  for cible in "${CIBLES[@]}"; do
    hote="${cible%%:*}"; reste="${cible#*:}"
    # --connect-timeout 4 : un flux refuse n'est jamais repondu (delai depasse) ou rejete tout de suite
    if kubectl exec "$POD" -n "$ns_intrus" -- curl -s -o /dev/null --connect-timeout 4 "http://${hote}${suffixe}:${reste}" 2>/dev/null; then  # NOSONAR : test interne au cluster, le but est justement de sonder en clair
      echo "FAILLE  : $cible est joignable par l'intrus ($ns_intrus)"; echec=1
    else
      code=$?
      # 28 = delai depasse (flux bloque) ; 7 = connexion rejetee ; 52/56 = connexion ouverte puis fermee = joignable
      if [[ "$code" -eq 28 || "$code" -eq 7 ]]; then echo "refuse  : $cible ($ns_intrus)"; else echo "FAILLE  : $cible a repondu depuis $ns_intrus (code curl $code)"; echec=1; fi
    fi
  done
}

echo "== 1. Intrus dans le namespace $NS (bloque par le refus de sortie)"
lancer_intrus "$NS"
sonder "$NS" ""
kubectl delete pod "$POD" -n "$NS" --now >/dev/null 2>&1

echo "== 2. Intrus dans le namespace $NS_EXTERNE (seules les regles d'entree le bloquent)"
lancer_intrus "$NS_EXTERNE"
sonder "$NS_EXTERNE" ".${NS}.svc.cluster.local"

[[ "$echec" -eq 0 ]] && echo "OK : aucun intrus n'atteint un composant." || echo "ECHEC : au moins un flux reste ouvert."
exit "$echec"
