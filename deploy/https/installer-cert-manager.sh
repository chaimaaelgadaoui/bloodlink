#!/usr/bin/env bash
# Installe cert-manager sur la VM K3s et cree les deux emetteurs Let's Encrypt [SCRUM-261].
# A lancer UNE fois, sur la VM :  sudo bash deploy/https/installer-cert-manager.sh <e-mail-de-contact>
# - L'e-mail sert uniquement a Let's Encrypt (alertes d'expiration) ; il n'est pas ecrit dans le depot.
# - Aucun secret n'est cree ni affiche : la cle du compte ACME est generee par cert-manager.
set -euo pipefail

EMAIL="${1:?usage : sudo bash installer-cert-manager.sh <e-mail-de-contact>}"
VERSION_CHART="v1.21.0"   # a verifier sur https://cert-manager.io/docs/installation/helm/ avant l'installation
export KUBECONFIG=/etc/rancher/k3s/k3s.yaml
KUBECTL="k3s kubectl"

if ! command -v helm >/dev/null 2>&1; then
  echo "Helm est absent : lancer d'abord deploy/helm/preparer-vm.sh"; exit 1
fi

# Le namespace cert-manager n'a aucune NetworkPolicy : il peut joindre Let's Encrypt (Internet) et l'API Kubernetes.
helm upgrade --install cert-manager oci://quay.io/jetstack/charts/cert-manager \
  --version "$VERSION_CHART" --namespace cert-manager --create-namespace \
  --set crds.enabled=true \
  --wait --timeout 5m

# Deux emetteurs : "staging" pour essayer (certificat non reconnu, sans limite), "prod" pour le vrai certificat.
for NOM in staging prod; do
  if [ "$NOM" = "prod" ]; then SERVEUR="https://acme-v02.api.letsencrypt.org/directory"; else SERVEUR="https://acme-staging-v02.api.letsencrypt.org/directory"; fi
  $KUBECTL apply -f - <<YAML
apiVersion: cert-manager.io/v1
kind: ClusterIssuer
metadata:
  name: letsencrypt-$NOM
spec:
  acme:
    server: $SERVEUR
    email: $EMAIL
    privateKeySecretRef:
      name: letsencrypt-$NOM-compte
    solvers:
      - http01:
          ingress:
            ingressClassName: traefik
YAML
done

$KUBECTL get clusterissuer
