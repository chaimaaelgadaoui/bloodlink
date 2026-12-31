#!/usr/bin/env bash
# Installe Helm sur la VM K3s [SCRUM-107 / SCRUM-261].
# A lancer SUR la VM, en root (ex. : az vm run-command invoke ... --scripts @deploy/helm/preparer-vm.sh).
# Idempotent. Ne cree aucun secret, aucun namespace et ne lance aucun "helm install" :
# le deploiement (secrets, namespaces staging et demo) est fait par Chaimaa.
set -euo pipefail
HELM_VERSION="v3.17.3"

echo "== K3s"
systemctl is-active k3s
k3s kubectl get nodes --no-headers | awk '{print $1, $2, $5}'

echo "== Helm"
if command -v helm >/dev/null 2>&1; then
  echo "deja installe"
else
  cd "$(mktemp -d)"
  curl --proto '=https' --tlsv1.2 -fsSL -4 -o helm.tgz "https://get.helm.sh/helm-${HELM_VERSION}-linux-amd64.tar.gz"
  curl --proto '=https' --tlsv1.2 -fsSL -4 -o helm.sha256 "https://get.helm.sh/helm-${HELM_VERSION}-linux-amd64.tar.gz.sha256sum"
  # le fichier officiel contient "<somme>  helm-...tar.gz" : on rejoue la somme sous le nom local
  echo "$(cut -d' ' -f1 helm.sha256)  helm.tgz" | sha256sum -c -
  tar -xzf helm.tgz
  install -m 0755 linux-amd64/helm /usr/local/bin/helm
fi
helm version --short
echo "Pret : Chaimaa peut lancer le helm install (KUBECONFIG=/etc/rancher/k3s/k3s.yaml)."
