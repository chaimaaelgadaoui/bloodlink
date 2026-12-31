#!/usr/bin/env bash
# Installe Flux sur la VM K3s et le branche sur UN environnement [SCRUM-262 (N-10)].
# A lancer SUR la VM, en root, depuis la racine d'un clone de main a jour :
#   sudo bash deploy/gitops/installer-flux.sh staging    (d'abord)
#   sudo bash deploy/gitops/installer-flux.sh demo bloodlink-demo.<region>.cloudapp.azure.com   (apres une promotion validee sur staging)
# Le 2e argument (nom d'hote) est conseille : sans lui, le nom est repris de l'Ingress actuel, qui peut etre
# ancien (31/12 : demo reprenait l'adresse nip.io d'avant le HTTPS, d'ou un 404 sur le bon nom).
# Pendant la session SSH temporaire ouverte par Sara (variable Terraform, limitee a une IP), puis refermee.
# Idempotent. N'affiche aucun secret et n'en cree aucun.
# Etapes :
#   1. controles : K3s, namespace, Secret bloodlink-secrets, release Helm "bloodlink" deja installee,
#      etat voulu deploy/gitops/<env>/ present sur main ;
#   2. ConfigMap bloodlink-hote = nom d'hote donne en 2e argument, sinon celui de l'Ingress actuel
#      (l'IP et le nom de la VM ne sont jamais commites) ;
#   3. composants Flux v2.10.2 generes par la CLI verifiee, sommes SHA-256 controlees, durcis (deploy/gitops/flux) ;
#   4. compte flux-deployer et branchement de l'environnement sur main (deploy/gitops/acces/<env>.yaml) ;
#   5. etat : sources, Kustomization et HelmRelease de l'environnement.
set -euo pipefail

# Versions epinglees (mettre a jour les 3 valeurs ensemble, dans une PR relue)
FLUX_VERSION="2.10.2"
FLUX_CLI_SHA256="bb8d4e122bbd22224ecbbd519e0ef65d74e2468410f4293ad56926d1db769544"    # flux_2.10.2_linux_amd64.tar.gz
FLUX_EXPORT_SHA256="0bade84e59ef4a0cdc81e125bc16d27dbafb9a6128250c5e26c86ab686df37dd" # flux install --export (3 controleurs)
COMPOSANTS="source-controller,kustomize-controller,helm-controller"

NS="${1:?usage : sudo bash deploy/gitops/installer-flux.sh staging|demo [nom-d-hote]}"
HOTE="${2:-}"
case "$NS" in staging|demo) ;; *) echo "Environnement inconnu : $NS (staging ou demo)"; exit 1 ;; esac
if [[ -n "$HOTE" && ! "$HOTE" =~ ^[a-z0-9]([a-z0-9.-]*[a-z0-9])?$ ]]; then echo "Nom d'hote invalide : $HOTE"; exit 1; fi

KUBECTL="k3s kubectl"
export KUBECONFIG=/etc/rancher/k3s/k3s.yaml
[[ "$(id -u)" -eq 0 ]] || { echo "A lancer avec sudo"; exit 1; }
[[ -f deploy/gitops/flux/kustomization.yaml ]] || { echo "A lancer depuis la racine du depot (clone de main)"; exit 1; }

echo "== 1. Controles ($NS)"
systemctl is-active --quiet k3s || { echo "K3s n'est pas actif"; exit 1; }
command -v helm >/dev/null || { echo "Helm absent : lancer d'abord deploy/helm/preparer-vm.sh"; exit 1; }
$KUBECTL get namespace "$NS" >/dev/null 2>&1 || { echo "Namespace $NS absent"; exit 1; }
$KUBECTL -n "$NS" get secret bloodlink-secrets >/dev/null 2>&1 || { echo "Secret bloodlink-secrets absent dans $NS"; exit 1; }
helm status bloodlink -n "$NS" >/dev/null 2>&1 || { echo "Release Helm bloodlink absente dans $NS"; exit 1; }
[[ -f "deploy/gitops/${NS}/release.yaml" ]] || {
  echo "deploy/gitops/${NS}/ absent de main : pour demo, promouvoir d'abord la version validee sur staging"; exit 1; }
echo "$NS : namespace, Secret, release bloodlink et etat voulu presents"
if [[ "$NS" = "demo" ]]; then
  echo "Attention : une fois branchee, Flux remet demo en marche si elle est arretee par kubectl scale."
  echo "Pour la garder arretee : suspendre la HelmRelease (voir docs/kubernetes.md, section pause)."
fi

echo "== 2. Nom d'hote (ConfigMap bloodlink-hote)"
if [[ -n "$HOTE" ]]; then
  $KUBECTL -n "$NS" create configmap bloodlink-hote --from-literal=ingress-host="$HOTE" --dry-run=client -o yaml \
    | $KUBECTL apply -f - >/dev/null
  echo "$NS : bloodlink-hote = $HOTE (donne en argument)"
elif $KUBECTL -n "$NS" get configmap bloodlink-hote >/dev/null 2>&1; then
  echo "$NS : bloodlink-hote existe deja : $($KUBECTL -n "$NS" get configmap bloodlink-hote -o jsonpath='{.data.ingress-host}')"
else
  hote="$($KUBECTL -n "$NS" get ingress -o jsonpath='{.items[0].spec.rules[0].host}')"
  [[ -n "$hote" ]] || { echo "$NS : aucun Ingress avec un nom d'hote : donner le nom en 2e argument"; exit 1; }
  $KUBECTL -n "$NS" create configmap bloodlink-hote --from-literal=ingress-host="$hote" >/dev/null
  echo "$NS : bloodlink-hote = $hote (repris de l'Ingress actuel : VERIFIER que c'est le bon nom)"
fi

echo "== 3. Composants Flux v${FLUX_VERSION} (durcis)"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
curl --proto '=https' --tlsv1.2 -fsSL -4 -o "$TMP/flux.tgz" \
  "https://github.com/fluxcd/flux2/releases/download/v${FLUX_VERSION}/flux_${FLUX_VERSION}_linux_amd64.tar.gz"
echo "${FLUX_CLI_SHA256}  $TMP/flux.tgz" | sha256sum -c -
tar -xzf "$TMP/flux.tgz" -C "$TMP" flux
"$TMP/flux" install --export --version="v${FLUX_VERSION}" --components="$COMPOSANTS" > "$TMP/gotk-components.yaml"
echo "${FLUX_EXPORT_SHA256}  $TMP/gotk-components.yaml" | sha256sum -c -
cp deploy/gitops/flux/kustomization.yaml "$TMP/kustomization.yaml"
$KUBECTL apply -k "$TMP"
for d in source-controller kustomize-controller helm-controller; do
  $KUBECTL -n flux-system rollout status "deployment/$d" --timeout=5m
done

echo "== 4. Branchement de $NS sur main"
$KUBECTL apply -f "deploy/gitops/acces/${NS}.yaml"

echo "== 5. Etat de $NS (la premiere synchronisation peut prendre quelques minutes)"
sleep 60
$KUBECTL -n "$NS" get gitrepositories,kustomizations,helmreleases
echo "Termine. Suivre : k3s kubectl -n $NS get helmreleases -w   (READY=True attendu)"
echo "Si la HelmRelease refuse de reprendre la release existante : NE RIEN desinstaller, prevenir l'equipe."
