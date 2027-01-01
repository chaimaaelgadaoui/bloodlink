#!/usr/bin/env bash
# Cree le Secret "bloodlink-sauvegarde" utilise par le CronJob de sauvegarde [SCRUM-266].
# Les deux valeurs sont saisies au clavier et ne sont JAMAIS affichees ni ecrites dans un fichier du depot.
#   - cle PUBLIQUE age (commence par "age1") : la cle privee ne doit jamais etre sur le cluster ;
#   - URL du conteneur avec jeton SAS en ECRITURE SEULE (permissions "cw", duree limitee).
# Usage (sur la VM) :  sudo bash deploy/helm/creer-secret-sauvegarde.sh staging   (ou : demo)
set -euo pipefail

NS="${1:?usage : sudo bash creer-secret-sauvegarde.sh staging|demo}"
KUBECTL="k3s kubectl"

if $KUBECTL -n "$NS" get secret bloodlink-sauvegarde >/dev/null 2>&1; then
  echo "Le Secret bloodlink-sauvegarde existe deja dans $NS : rien n'est modifie."
  echo "(Pour renouveler le jeton : kubectl -n $NS delete secret bloodlink-sauvegarde, puis relancer ce script.)"
  exit 1
fi

read -r -p "Cle publique age (age1...) : " CLE_PUBLIQUE
case "$CLE_PUBLIQUE" in age1*) ;; *) echo "Ce n'est pas une cle publique age (elle commence par age1)."; exit 1 ;; esac

read -rs -p "URL du conteneur avec jeton SAS (non affichee) : " SAS_URL; echo
case "$SAS_URL" in https://*.blob.core.windows.net/*\?*) ;; *) echo "URL invalide (https://<compte>.blob.core.windows.net/<conteneur>?<jeton>)."; exit 1 ;; esac
# Permissions du jeton (parametre sp) : exactement "cw" = creer et ecrire, rien d'autre
PERMISSIONS="$(printf '%s' "$SAS_URL" | sed -n 's/.*[?&]sp=\([a-z]*\).*/\1/p')"
if [[ "$PERMISSIONS" != "cw" ]]; then
  echo "Le jeton doit avoir exactement les permissions cw (creer, ecrire) : ni lecture, ni suppression, ni liste."
  exit 1
fi
# Signature (parametre sig) : exactement UNE fois. Un jeton colle plusieurs fois donne une signature invalide (erreur 403 a l'envoi)
NB_SIG="$( { printf '%s' "$SAS_URL" | grep -o '[?&]sig=' || true; } | wc -l)"
if [[ "$NB_SIG" -ne 1 ]]; then
  echo "Le jeton doit contenir le parametre sig exactement une fois (il en contient $NB_SIG) : il a probablement ete colle plusieurs fois."
  exit 1
fi

$KUBECTL -n "$NS" create secret generic bloodlink-sauvegarde \
  --from-literal=age-cle-publique="$CLE_PUBLIQUE" \
  --from-literal=sas-conteneur-url="$SAS_URL" >/dev/null
unset SAS_URL CLE_PUBLIQUE
echo "Secret bloodlink-sauvegarde cree dans $NS."
